package com.seggellion.britannia_mod.appliance;

import com.mojang.logging.LogUtils;
import com.seggellion.britannia_mod.structure.HouseBuildRights;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.StructureRegionManager;
import com.seggellion.britannia_mod.util.HouseUtil;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import org.slf4j.Logger;
import static com.seggellion.britannia_mod.appliance.ApplianceStructures.*;

/** Server-owned plan / tentative write / outer veto / commit boundary. */
public final class ApplianceService {
    private static final Logger LOG=LogUtils.getLogger();
    private static final ThreadLocal<Integer> MUTATING=ThreadLocal.withInitial(()->0);
    private static final Set<String> CLAIMS=new HashSet<>();
    private static final Map<ServerLevel,long[]> BUDGETS=new WeakHashMap<>();
    private static final int STAGE_FLAGS=Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    private static final int VISUAL_FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private ApplianceService() {}
    public static boolean mutating(){return MUTATING.get()>0;}
    /** These inert BEs have no analog output. Level.removeBlockEntity probes unloaded comparator
     * neighbors even with known-shape flags. Chunk removal preserves the native BE lifecycle. */
    public static boolean removeInertEntity(net.minecraft.world.level.Level level,BlockPos pos,BlockState old,BlockState next) {
        if(!(level instanceof ServerLevel server) || old.is(next.getBlock()) || !old.hasBlockEntity())return false;
        var chunk=server.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);if(chunk==null)return false;
        chunk.removeBlockEntity(pos);return true;
    }

    static <T> T mutation(Supplier<T> work){MUTATING.set(MUTATING.get()+1);try{return work.get();}finally{MUTATING.set(MUTATING.get()-1);}}
    public static void tell(ServerPlayer p,String text){
        p.displayClientMessage(Component.literal(text),true);
        if(System.getProperty("neoforge.enabledGameTestNamespaces","").contains("britannia_appliances"))LOG.info("[appliance-test-feedback] {}",text);
    }

    /** Packet target is merely a hint. Re-read hand, current ray, reach, support and facing. */
    public static boolean requestPlacement(ServerPlayer player,BlockPos support){
        if(player.isSpectator()||!(player.getMainHandItem().getItem() instanceof ApplianceDeedItem deed))return false;
        HitResult hit=player.pick(player.blockInteractionRange(),1,false);
        if(!(hit instanceof BlockHitResult block)||!block.getBlockPos().equals(support)||block.getDirection()!=Direction.UP
                ||!player.canInteractWithBlock(support,0))return false;
        return place(player,support,player.getDirection().getOpposite(),deed.variant);
    }

    /** Shared by request handler and registered-world fixtures; no client-supplied variant/count. */
    public static boolean place(ServerPlayer player,BlockPos support,Direction facing,ApplianceVariant variant){
        ServerLevel level=player.serverLevel();ItemStack held=player.getMainHandItem();
        if(mutating()||player.isSpectator()||held.isEmpty()||!(held.getItem() instanceof ApplianceDeedItem deed)||deed.variant!=variant||!facing.getAxis().isHorizontal()||!player.canInteractWithBlock(support,.5))return false;
        if(level.dimension()!=Level.OVERWORLD||!level.dimensionType().hasSkyLight()||level.dimensionType().hasCeiling()){tell(player,"This chimney needs the open Overworld sky.");return false;}
        BlockPos root=support.above();StructureRecord house=HouseUtil.enclosingStructure(level,root);
        if(!ApplianceAuthorization.isAdmin(player)&&(house==null||!player.getUUID().equals(house.getOwnerUuid()))){tell(player,"Place this inside a house you currently own.");return false;}
        ApplianceStructures data=ApplianceStructures.get(level);if(data.quarantined()){tell(player,"The appliance journal contains recovery data.");return false;}
        Installation e=ApplianceExpandedPlan.plan(level,player,root,facing,variant,house);if(e==null)return false;
        Set<BlockPos> footprint=envelope(e);
        for(Installation other:data.all())if(envelope(other).stream().anyMatch(footprint::contains)){tell(player,"This overlaps another installation or its retained wall contact.");return false;}
        List<String> keys=footprint.stream().map(p->level.dimension().location()+":"+p.asLong()).sorted().toList();
        if(keys.stream().anyMatch(CLAIMS::contains)){tell(player,"Another installation transaction is using this space.");return false;}
        CLAIMS.addAll(keys);try{return mutation(()->applyPlacement(level,player,held,e,data,house));}finally{CLAIMS.removeAll(keys);}
    }
    /** Kept only as a documented geometry2 fixture seam; production deeds always place geometry3. */
    static boolean placeLegacy(ServerPlayer player,BlockPos support,Direction facing,ApplianceVariant variant){
        ServerLevel level=player.serverLevel();ItemStack held=player.getMainHandItem();
        if(mutating()||player.isSpectator()||held.isEmpty()||!(held.getItem() instanceof ApplianceDeedItem deed)
                ||deed.variant!=variant||!facing.getAxis().isHorizontal()||!player.canInteractWithBlock(support,.5))return false;
        if(level.dimension()!=Level.OVERWORLD||!level.dimensionType().hasSkyLight()||level.dimensionType().hasCeiling()){tell(player,"This chimney needs the open Overworld sky.");return false;}
        BlockPos root=support.above();StructureRecord house=HouseUtil.enclosingStructure(level,root);
        if(!ApplianceAuthorization.isAdmin(player)&&(house==null||!player.getUUID().equals(house.getOwnerUuid()))){tell(player,"Place this inside a house you currently own. House authority must be available.");return false;}
        ApplianceStructures data=ApplianceStructures.get(level);
        if(data.quarantined()){tell(player,"The appliance journal contains recovery data; placement is suspended until it is reconciled.");return false;}
        LinkedHashMap<BlockPos,Cell> cells=new LinkedHashMap<>();
        for(BlockPos local:ApplianceGeometry.cells(variant.kind())){
            BlockPos pos=ApplianceGeometry.world(root,facing,local);
            if(!available(level,pos)||!allowed(level,player,pos,house,true)||data.at(pos)!=null
                    ||!level.getBlockState(pos).isAir()||!level.getFluidState(pos).isEmpty()||level.getBlockEntity(pos)!=null){tell(player,"The appliance body needs clear, authorized space at "+pos.toShortString());return false;}
            if(local.getY()==0){BlockPos under=pos.below();if(!available(level,under)||!level.getBlockState(under).isFaceSturdy(level,under,Direction.UP)){tell(player,"The entire hearth needs a sturdy floor.");return false;}}
            BlockState state=(local.equals(BlockPos.ZERO)?ApplianceRegistry.ROOTS.get(variant).get():ApplianceRegistry.PARTS.get(variant).get()).defaultBlockState()
                    .setValue(AppliancePartBlock.PART,ApplianceGeometry.index(variant.kind(),local)).setValue(AppliancePartBlock.FACING,facing);
            if(!level.isUnobstructed(state,pos,net.minecraft.world.phys.shapes.CollisionContext.of(player))){tell(player,"An entity obstructs the appliance.");return false;}
            cells.put(pos,new Cell(level.getBlockState(pos),new CompoundTag(),state));
        }
        if(variant.kind()==ApplianceKind.OVEN){
            for(BlockPos q:List.of(ApplianceGeometry.cavity(root,facing),ApplianceGeometry.access(root,facing)))
                if(!available(level,q)||!level.getBlockState(q).isAir()||level.getBlockEntity(q)!=null||data.at(q)!=null||!allowed(level,player,q,house,true)){tell(player,"The oven chamber and its entrance must start empty.");return false;}
        }
        BlockPos shaft=ApplianceGeometry.world(root,facing,new BlockPos(0,variant.kind().height(),1));
        ChimneyPlanner.Result route=ChimneyPlanner.plan(shaft.getY(),level.getMaxBuildHeight(),y->{
            BlockPos q=new BlockPos(shaft.getX(),y,shaft.getZ());
            if(!available(level,q))return ChimneyPlanner.CellType.UNLOADED;
            BlockState state=level.getBlockState(q);
            if(state.isAir()&&level.getFluidState(q).isEmpty())return ChimneyPlanner.CellType.AIR;
            return ApplianceRoofAdapter.supports(state,level.getBlockEntity(q))?ChimneyPlanner.CellType.SUPPORTED:ChimneyPlanner.CellType.BLOCKED;
        });
        if(!route.success()){tell(player,"No chimney route: "+route.failure().name().toLowerCase(Locale.ROOT)+" at Y="+route.failureY());return false;}
        BlockPos terminal=new BlockPos(shaft.getX(),route.capY(),shaft.getZ());
        for(int y:route.shaftY()){
            BlockPos pos=new BlockPos(shaft.getX(),y,shaft.getZ());BlockState original=level.getBlockState(pos);
            if(data.at(pos)!=null||!allowed(level,player,pos,house)||(!original.isAir()&&!HouseBuildRights.evaluateBreak(level,pos,player,ApplianceAuthorization.isAdmin(player)).permitted())){tell(player,"The chimney route is protected at "+pos.toShortString());return false;}
            ApplianceChimneyBlock.Section section=y==route.capY()?ApplianceChimneyBlock.Section.CAP
                    :route.highestObstructionY().isPresent()&&y==route.highestObstructionY().getAsInt()
                    ?(ApplianceRoofAdapter.isSlope(original)?ApplianceChimneyBlock.Section.SLOPE:ApplianceChimneyBlock.Section.FLAT):ApplianceChimneyBlock.Section.SHAFT;
            Direction roofFacing=section==ApplianceChimneyBlock.Section.SLOPE?ApplianceRoofAdapter.roofFacing(original):facing;
            BlockState placed=ApplianceRegistry.CHIMNEYS.get(variant.material()).get().defaultBlockState().setValue(ApplianceChimneyBlock.SECTION,section).setValue(ApplianceChimneyBlock.FACING,roofFacing);
            if(!level.isUnobstructed(placed,pos,net.minecraft.world.phys.shapes.CollisionContext.of(player))){tell(player,"An entity obstructs the chimney.");return false;}
            cells.put(pos,new Cell(original,ApplianceRoofAdapter.capture(level.getBlockEntity(pos)),placed));
        }
        Installation entry=new Installation(UUID.randomUUID(),player.getUUID(),house==null?null:house.getHouseUuid(),variant,root,facing,terminal,cells,Status.PREPARING);
        entry.planningColumnReads=route.inspectedPositions();
        Set<BlockPos> envelope=envelope(entry);
        for(BlockPos p:envelope){
            if(!available(level,p)||!allowed(level,player,p,house)){tell(player,"The complete chimney collar/cap envelope must be loaded and authorized.");return false;}
            if(!cells.containsKey(p)&&!level.getBlockState(p).isAir()&&!ApplianceRoofAdapter.supports(level.getBlockState(p),level.getBlockEntity(p))){tell(player,"A block obstructs the collar/cap overhang at "+p.toShortString());return false;}
        }
        for(Installation existing:data.all())if(envelope(existing).stream().anyMatch(envelope::contains)){tell(player,"This overlaps another installation or its collar.");return false;}
        List<String> keys=envelope.stream().map(p->level.dimension().location()+":"+p.asLong()).sorted().toList();
        if(keys.stream().anyMatch(CLAIMS::contains)){tell(player,"Another installation transaction is using this space.");return false;}
        CLAIMS.addAll(keys);
        try{return mutation(()->applyPlacement(level,player,held,entry,data,house));}
        finally{CLAIMS.removeAll(keys);}
    }

    private static boolean applyPlacement(ServerLevel level,ServerPlayer player,ItemStack held,Installation e,ApplianceStructures data,StructureRecord house){
        ItemStack sourceStack=held.copy();
        List<BlockSnapshot> snapshots=new ArrayList<>();
        for(var row:e.cells.entrySet()){
            BlockPos p=row.getKey();Cell c=row.getValue();
            if(!available(level,p)||!allowed(level,player,p,house,bodyCells(e).contains(p))||!level.getBlockState(p).equals(c.original())
                    ||!ApplianceRoofAdapter.capture(level.getBlockEntity(p)).equals(c.roofData()))return false;
            snapshots.add(BlockSnapshot.create(level.dimension(),level,p,Block.UPDATE_ALL));
        }
        if(!contactsMatch(level,e)||!authorizedEnvelope(level,player,e))return false;
        if(!data.add(e))return false;
        List<BlockPos> positions=new ArrayList<>(e.cells.keySet());
        Set<BlockPos> attempted=new HashSet<>();
        AppliancePlacementTransaction.Result result=AppliancePlacementTransaction.execute(positions.size(),positions.indexOf(e.root),new AppliancePlacementTransaction.Boundary(){
            public boolean stage(int index){
                BlockPos p=positions.get(index);attempted.add(p);
                return available(level,p)&&set(level,p,e.cells.get(p).placed(),STAGE_FLAGS)&&initializeFragment(level,e,p);
            }
            public boolean initializeRoot(){
                if(!(level.getBlockEntity(e.root) instanceof ApplianceBlockEntity root)||root.installationId!=null)return false;
                root.installationId=e.id;root.geometryVersion=e.geometryVersion;root.geometryPiece=e.geometryVersion>=3?e.cells.get(e.root).fragment().getList("Pieces",net.minecraft.nbt.Tag.TAG_STRING).getString(0):null;root.setChanged();
                return e.id.equals(root.installationId);
            }
            public boolean verifyAll(){
                return matchesAll(level,e)&&authorizedEnvelope(level,player,e)&&player.getMainHandItem()==held
                        &&held.getCount()==sourceStack.getCount()&&ItemStack.isSameItemSameComponents(held,sourceStack);
            }
            public boolean vetoed(){
                // This C2S service is outside Item.useOn. Exactly one aggregate event, after staging.
                return AppliancePlacementAuthorization.around(level,player,e,()->EventHooks.onMultiBlockPlace(player,snapshots,Direction.UP));
            }
            public boolean notifyNeighbors(){
                for(BlockPos p:positions)level.updateNeighborsAt(p,level.getBlockState(p).getBlock());
                return true;
            }
            public boolean rollback(){return rollbackPlacement(level,e,positions,attempted);}
        });
        if(result.success()){
            ApplianceBlockEntity root=controller(level,e);
            e.status=Status.COMMITTED;e.dirty=false;e.lastValidation=level.getGameTime();data.setDirty();
            if(!player.hasInfiniteMaterials())held.shrink(1);
            ApplianceRecovery.get(level).recordPlacement(level,e,!player.hasInfiniteMaterials());
            for(var row:e.cells.entrySet())level.sendBlockUpdated(row.getKey(),row.getValue().original(),level.getBlockState(row.getKey()),Block.UPDATE_ALL);
            root.synchronize();
            level.playSound(null,e.root,SoundEvents.STONE_PLACE,SoundSource.BLOCKS,1,1);
            tell(player,"Installed "+e.variant.id().replace('_',' ')+" with an exterior chimney.");return true;
        }
        if(result.rollbackComplete())data.remove(e);else{e.status=Status.DAMAGED;data.setDirty();}
        tell(player,result.rollbackComplete()?"Placement refused safely at "+result.failureStage().name().toLowerCase(Locale.ROOT)
                :"Placement interrupted; unrelated changes preserved. Recovery entry "+e.id+" retained.");
        LOG.warn("Appliance placement {} rolled back={} phase={} cell={} cause={} recoveryCause={}",e.id,result.rollbackComplete(),
                result.failureStage(),result.failedCell(),result.failureException(),result.rollbackException());
        return false;
    }

    private static boolean rollbackPlacement(ServerLevel level,Installation e,List<BlockPos> positions,Set<BlockPos> attempted){
        boolean restored=true;
        List<BlockPos> reverse=new ArrayList<>(positions);Collections.reverse(reverse);
        for(BlockPos p:reverse){
            if(!attempted.contains(p))continue;
            Cell c=e.cells.get(p);
            if(!available(level,p)){restored=false;continue;}
            try{
                BlockState now=level.getBlockState(p);
                if(now.equals(c.original())&&ApplianceRoofAdapter.capture(level.getBlockEntity(p)).equals(c.roofData()))continue;
                // A just-written root can lack its BE/identity if creation failed. Its exact pending
                // state is still ours, but never replace a different state or another controller UUID.
                var entity=level.getBlockEntity(p);
                boolean uninitializedRoot=p.equals(e.root)&&now.equals(c.placed())
                        &&(entity==null||entity instanceof ApplianceBlockEntity root&&root.installationId==null);
                if(now.equals(c.placed())&&c.placed().getBlock() instanceof ApplianceFragmentBlock&&(entity==null||entity instanceof ApplianceFragmentBlockEntity f&&f.installationId==null))uninitializedRoot=true;
                if(matches(level,p,c,e)||uninitializedRoot)restored&=ApplianceRoofAdapter.restore(level,p,c.original(),c.roofData());
                else restored=false;
            }catch(RuntimeException recoveryFailure){
                restored=false;LOG.error("Appliance rollback {} could not restore {}: {}",e.id,p,recoveryFailure.toString());
            }
        }
        return restored;
    }

    public static boolean available(ServerLevel level,BlockPos p){
        // hasChunkAt only checks the holder's ticket level; a usable FULL chunk may still be absent.
        return level.isInWorldBounds(p)&&level.getWorldBorder().isWithinBounds(p)
                &&level.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null;
    }
    static boolean allowed(ServerLevel level,ServerPlayer player,BlockPos p,StructureRecord own){
        return allowed(level,player,p,own,false);
    }
    static boolean allowed(ServerLevel level,ServerPlayer player,BlockPos p,StructureRecord own,boolean body){
        return available(level,p)&&level.mayInteract(player,p)
                &&ApplianceAuthorization.geography(player.getUUID(),ApplianceAuthorization.isAdmin(player),level.dimension(),p,
                own,StructureRegionManager.getStructuresInChunk(level.dimension(),p.getX()>>4,p.getZ()>>4),body);
    }
    static Set<BlockPos> bodyCells(Installation e){
        Set<BlockPos> body=new HashSet<>();
        if(e.geometryVersion>=3)for(var p:ApplianceCorrectedGeometry.body(e.variant.kind(),e.geometryVersion))
            body.add(ApplianceGeometry.world(e.root,e.facing,p.offset()));
        else for(BlockPos p:ApplianceGeometry.cells(e.variant.kind()))body.add(ApplianceGeometry.world(e.root,e.facing,p));
        return body;
    }
    /** Fresh geography for the complete physical footprint, including retained and cavity cells. */
    public static boolean authorizedEnvelope(ServerLevel level,ServerPlayer player,Installation e){
        if(!sameAuthority(level,player,e))return false;
        StructureRecord house=HouseUtil.enclosingStructure(level,e.root);
        Set<BlockPos> body=bodyCells(e);
        for(BlockPos p:envelope(e))if(!allowed(level,player,p,house,body.contains(p)))return false;
        if(e.variant.kind()==ApplianceKind.OVEN)for(BlockPos p:List.of(ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion),ApplianceCorrectedGeometry.access(e.root,e.facing,e.geometryVersion))){
            if(!allowed(level,player,p,house,true))return false;
            if(e.status==Status.PREPARING&&(!level.getBlockState(p).isAir()||level.getBlockEntity(p)!=null))return false;
        }
        return true;
    }
    public static boolean canOperate(ServerLevel level,ServerPlayer player,Installation e){
        if(e==null||player.isSpectator()||e.status!=Status.COMMITTED||!available(level,e.root)
                ||ApplianceStructures.get(level).quarantined()||ApplianceStructures.get(level).byId(e.id)!=e)return false;
        ApplianceBlockEntity root=controller(level,e);
        return root!=null&&!root.invalidFuel&&e.id.equals(root.installationId)&&sameAuthority(level,player,e);
    }
    private static boolean sameAuthority(ServerLevel level,ServerPlayer player,Installation e){
        return player.serverLevel()==level && !player.isSpectator()
                && (ApplianceAuthorization.isAdmin(player) || ApplianceAuthorization.sameAuthority(level,player,e.creator,e.house,e.root));
    }
    static Set<BlockPos> envelope(Installation e){
        if(e.geometryVersion>=3)return ApplianceStructures.allPositions(e);
        Set<BlockPos> positions=new LinkedHashSet<>(e.cells.keySet());
        e.cells.forEach((p,c)->{if(c.placed().hasProperty(ApplianceChimneyBlock.SECTION)&&c.placed().getValue(ApplianceChimneyBlock.SECTION)!=ApplianceChimneyBlock.Section.SHAFT)
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++){
                positions.add(p.offset(dx,0,dz));
                if(c.placed().getValue(ApplianceChimneyBlock.SECTION)!=ApplianceChimneyBlock.Section.CAP){positions.add(p.offset(dx,1,dz));positions.add(p.offset(dx,-1,dz));}
            }});
        return positions;
    }
    private static boolean set(ServerLevel l,BlockPos p,BlockState s,int flags){return l.setBlock(p,s,flags)||l.getBlockState(p).equals(s);}
    public static boolean matches(ServerLevel level,BlockPos p,Cell c,Installation e){
        return matchesState(level,p,c,e,level.getBlockState(p));
    }
    private static boolean matchesState(ServerLevel level,BlockPos p,Cell c,Installation e,BlockState now){
        BlockState expected=c.placed();
        if(now.getBlock()!=expected.getBlock())return false;
        if(now.hasProperty(AppliancePartBlock.PART)&&(!now.getValue(AppliancePartBlock.PART).equals(expected.getValue(AppliancePartBlock.PART))||now.getValue(AppliancePartBlock.FACING)!=expected.getValue(AppliancePartBlock.FACING)))return false;
        if(now.hasProperty(ApplianceChimneyBlock.SECTION)&&(now.getValue(ApplianceChimneyBlock.SECTION)!=expected.getValue(ApplianceChimneyBlock.SECTION)||now.getValue(ApplianceChimneyBlock.FACING)!=expected.getValue(ApplianceChimneyBlock.FACING)))return false;
        if(now.getBlock() instanceof ApplianceFragmentBlock){
            if(now.getValue(ApplianceFragmentBlock.TERMINAL)!=expected.getValue(ApplianceFragmentBlock.TERMINAL)||!(level.getBlockEntity(p) instanceof ApplianceFragmentBlockEntity f)||!e.id.equals(f.installationId)||!f.descriptor().equals(c.fragment()))return false;
            BlockState underlay=fragmentUnderlay(e,p,c);if(!f.renderData().underlay().equals(underlay)||!f.renderData().roofData().equals(underlay.isAir()?new CompoundTag():c.roofData()))return false;
        }
        return !p.equals(e.root)||(level.getBlockEntity(p) instanceof ApplianceBlockEntity root&&e.id.equals(root.installationId));
    }
    public static boolean matchesAll(ServerLevel level,Installation e){for(var row:e.cells.entrySet())if(!available(level,row.getKey())||!matches(level,row.getKey(),row.getValue(),e))return false;return contactsMatch(level,e);}
    private static boolean contactsMatch(ServerLevel level,Installation e){for(var row:e.retained.entrySet()){BlockPos p=row.getKey();Cell c=row.getValue();if(!available(level,p)||!level.getBlockState(p).equals(c.original())||!ApplianceRoofAdapter.capture(level.getBlockEntity(p)).equals(c.roofData()))return false;}return true;}
    private static BlockState fragmentUnderlay(Installation e,BlockPos p,Cell c){return p.getX()==e.terminal.getX()&&p.getZ()==e.terminal.getZ()?net.minecraft.world.level.block.Blocks.AIR.defaultBlockState():c.original();}
    private static boolean initializeFragment(ServerLevel l,Installation e,BlockPos p){Cell c=e.cells.get(p);if(!(c.placed().getBlock() instanceof ApplianceFragmentBlock))return true;if(!(l.getBlockEntity(p) instanceof ApplianceFragmentBlockEntity f)||f.installationId!=null)return false;BlockState underlay=fragmentUnderlay(e,p,c);f.initialize(e.id,c.fragment(),underlay,underlay.isAir()?new CompoundTag():c.roofData());return true;}
    public static ApplianceBlockEntity controller(ServerLevel level,Installation e){
        return available(level,e.root)&&level.getBlockEntity(e.root) instanceof ApplianceBlockEntity a?a:null;
    }
    public static boolean smoking(BlockState s){return s.hasProperty(ApplianceFragmentBlock.TERMINAL)?s.getValue(ApplianceFragmentBlock.TERMINAL)&&s.getValue(ApplianceFragmentBlock.LEVEL)>0:s.hasProperty(ApplianceChimneyBlock.SMOKING)&&s.getValue(ApplianceChimneyBlock.SMOKING)&&s.getValue(ApplianceChimneyBlock.LEVEL)>0;}
    public record Validation(boolean valid,String reason,BlockPos position) {
        public String feedback() { return reason+(position==null?"":" at "+position.toShortString())+"; fuel is preserved."; }
    }
    public static boolean validateWithBudget(ServerLevel level,Installation e){return validateDetailed(level,e).valid();}
    /** Physical safety is independent of the transient house cache. Each control checks current authority separately. */
    public static Validation validateDetailed(ServerLevel level,Installation e){
        long[] budget=BUDGETS.computeIfAbsent(level,l->new long[]{-1,0});long now=level.getGameTime();
        if(budget[0]!=now){budget[0]=now;budget[1]=0;}
        int cost=e.cells.size()+(level.getMaxBuildHeight()-e.terminal.getY())*(e.geometryVersion>=3?9:1)+envelope(e).size();
        if(cost>(e.geometryVersion>=3?8192:1024)||budget[1]+cost>65536){e.dirty=true;e.lastValidationReads=0;return new Validation(false,"Validation budget is pending; try again shortly",null);}
        budget[1]+=cost;
        int reads=0;
        String reason="The installation journal requires administrator inspection";BlockPos failure=e.root;
        boolean valid=!ApplianceStructures.get(level).quarantined()&&e.status==Status.COMMITTED&&e.terminal.getY()+10<level.getMaxBuildHeight();
        if(valid)for(var row:e.cells.entrySet()){
            failure=row.getKey();
            if(!available(level,row.getKey())){reason="A structural chunk is unloaded; return when the whole installation is loaded";valid=false;break;}
            reads++;if(!matchesState(level,row.getKey(),row.getValue(),e,level.getBlockState(row.getKey()))){reason="A structural member or saved identity differs; preserve the world and ask an administrator to inspect it";valid=false;break;}
        }
        if(valid)sky:for(BlockPos column:ApplianceStructures.skyPositions(e))for(int y=e.terminal.getY()+1;y<level.getMaxBuildHeight();y++){
            BlockPos p=new BlockPos(column.getX(),y,column.getZ());failure=p;if(!available(level,p)){reason="A flue chunk is unloaded; retry when nearby chunks are loaded";valid=false;break sky;}
            reads++;BlockState state=level.getBlockState(p);if(!state.isAir()||!state.getFluidState().isEmpty()){reason="The flue is obstructed; clear the chimney's sky column";valid=false;break sky;}
        }
        if(valid&&e.geometryVersion>=3)for(var row:e.retained.entrySet()){
            failure=row.getKey();reads++;
            if(!available(level,failure)){reason="A retained construction chunk is unloaded; retry when loaded";valid=false;break;}
            if(!level.getBlockState(failure).equals(row.getValue().original())||!ApplianceRoofAdapter.capture(level.getBlockEntity(failure)).equals(row.getValue().roofData())){reason="Retained construction changed; ask an administrator to inspect it";valid=false;break;}
        }
        if(valid&&e.geometryVersion==2)for(BlockPos p:envelope(e))if(!e.cells.containsKey(p)){
            failure=p;if(!available(level,p)){reason="A chimney envelope chunk is unloaded; retry when loaded";valid=false;break;}
            reads++;BlockState state=level.getBlockState(p);if(!state.isAir()&&!ApplianceRoofAdapter.supports(state,level.getBlockEntity(p))){reason="The legacy chimney envelope is obstructed";valid=false;break;}
        }
        e.dirty=!valid;e.lastValidation=now;e.lastValidationReads=reads;
        return new Validation(valid,valid?"Ready":reason,valid?null:failure);
    }
    public static void refresh(ServerLevel level,Installation e,boolean burning){
        mutation(()->{ApplianceBlockEntity root=controller(level,e);
            boolean wood=root!=null&&root.fuel.hasWood();ApplianceVisual visual=burning?ApplianceVisual.LIT:wood?ApplianceVisual.LOADED:ApplianceVisual.EMPTY;
            int fire=burning&&root!=null?root.fireLevel():0;
            e.cells.forEach((p,c)->{if(available(level,p)){BlockState s=level.getBlockState(p);if(matchesState(level,p,c,e,s)){BlockState n=s;if(s.hasProperty(AppliancePartBlock.VISUAL))n=s.setValue(AppliancePartBlock.VISUAL,visual);if(s.hasProperty(ApplianceRootBlock.FIRE_LEVEL))n=n.setValue(ApplianceRootBlock.FIRE_LEVEL,fire);if(s.hasProperty(ApplianceChimneyBlock.SMOKING))n=n.setValue(ApplianceChimneyBlock.SMOKING,burning&&p.equals(e.terminal));if(s.hasProperty(ApplianceChimneyBlock.LEVEL))n=n.setValue(ApplianceChimneyBlock.LEVEL,p.equals(e.terminal)?fire:0);if(s.hasProperty(ApplianceFragmentBlock.LEVEL))n=n.setValue(ApplianceFragmentBlock.LEVEL,p.equals(e.terminal)?fire:0);if(n!=s)level.setBlock(p,n,VISUAL_FLAGS);}}});
            Cell terminalCell=e.cells.get(e.terminal);
            if(terminalCell!=null&&available(level,e.terminal)&&matches(level,e.terminal,terminalCell,e)&&level.getBlockEntity(e.terminal) instanceof ApplianceFragmentBlockEntity f)f.synchronizeFuel(root,e.variant.kind(),burning);
            if(burning&&available(level,e.terminal))level.scheduleTick(e.terminal,level.getBlockState(e.terminal).getBlock(),100);
            com.seggellion.britannia_mod.baking.BakingOvenService.wake(level,e);
            return null;});
    }
    public static void damage(ServerLevel level,BlockPos pos){
        if(mutating())return;Installation e=ApplianceStructures.get(level).at(pos);if(e==null)return;
        // onRemove runs before the replacement is installed. Inspect next tick, never tear down
        // from this callback or confuse our own restoration with fresh external damage.
        ApplianceRecovery.get(level).capture(level,e);
        ApplianceRecovery.schedule(level,e.id);
        e.dirty=true;
        ApplianceBlockEntity root=controller(level,e);if(root!=null&&e.id.equals(root.installationId)){root.fuel.extinguish();root.synchronize();}
        refresh(level,e,false);
    }
    public static void dirtyNear(ServerLevel level,BlockPos changed){
        if(mutating())return;
        for(Installation e:ApplianceStructures.get(level).affected(changed)){
            boolean column=ApplianceStructures.skyPositions(e).stream().anyMatch(p->p.getX()==changed.getX()&&p.getZ()==changed.getZ())
                    &&changed.getY()>=e.root.getY()+e.variant.kind().height();
            if(column||envelope(e).contains(changed)){e.dirty=true;ApplianceBlockEntity root=controller(level,e);if(root!=null){root.fuel.extinguish();root.synchronize();}refresh(level,e,false);}
        }
    }

    /** Read-only eligibility shared by prompting and execution; never pauses fire or enters recovery. */
    public static Optional<String> redeedRefusal(ServerLevel level,ServerPlayer player,Installation e){
        if(e==null || player.isSpectator() || player.serverLevel()!=level || ApplianceStructures.get(level).byId(e.id)!=e || ApplianceStructures.get(level).quarantined())return Optional.of("No usable installation journal is available.");
        if(ApplianceAuthorization.isAdmin(player))return e.status==Status.PREPARING?Optional.of("Placement is still pending."):Optional.empty();
        if(!canOperate(level,player,e))return Optional.of("Only the house owner or an authorized administrator may re-deed this.");
        if(envelope(e).stream().anyMatch(p->!available(level,p)))return Optional.of("Load every part and restoration contact before re-deeding.");
        if(!matchesAll(level,e))return Optional.of("Installation changed; recovery is required before re-deeding.");
        if(e.variant.kind()==ApplianceKind.OVEN)for(BlockPos p:List.of(ApplianceCorrectedGeometry.cavity(e.root,e.facing,e.geometryVersion),ApplianceCorrectedGeometry.access(e.root,e.facing,e.geometryVersion)))
            if(!available(level,p)||!level.getBlockState(p).isAir()||level.getBlockEntity(p)!=null)return Optional.of("Remove the blocks from the oven chamber and entrance first.");
        if(!authorizedEnvelope(level,player,e))return Optional.of("Restoration cannot currently be authorized.");
        for(Cell c:e.cells.values())if(!ApplianceRoofAdapter.validPayload(c.original(),c.roofData()))return Optional.of("Restoration data requires recovery.");
        return Optional.empty();
    }
    public static boolean redeedConfirmed(ServerLevel level,ServerPlayer player,Installation e,BlockPos member,ItemStack expectedTool){
        return redeed(level,player,e,()->available(level,member)&&ApplianceStructures.get(level).at(member)==e
                &&player.canInteractWithBlock(member,0)&&player.getMainHandItem().getItem() instanceof net.minecraft.world.item.AxeItem
                &&ItemStack.isSameItemSameComponents(player.getMainHandItem(),expectedTool));
    }
    public static boolean redeed(ServerLevel level,ServerPlayer player,Installation e){
        return redeed(level,player,e,()->true);
    }
    private static boolean redeed(ServerLevel level,ServerPlayer player,Installation e,java.util.function.BooleanSupplier targetValid){
        if(mutating())return false;
        // Admin recovery deliberately does not depend on an intact root, flue, or loaded envelope.
        if(ApplianceAuthorization.isAdmin(player) && targetValid.getAsBoolean() && redeedRefusal(level,player,e).isEmpty()) {
            return ApplianceRecovery.get(level).begin(level,e,player);
        }
        return mutation(()->{
            var refusal=redeedRefusal(level,player,e);
            if(!targetValid.getAsBoolean()||refusal.isPresent()){
                tell(player,refusal.orElse("Target or axe changed. Request a new confirmation."));return false;
            }
            ApplianceBlockEntity root=controller(level,e);
            ApplianceFuel.Snapshot fuel=root.fuel.snapshot();int charcoal=root.charcoal.pending();ApplianceStructures data=ApplianceStructures.get(level);
            e.status=Status.REMOVING;data.setDirty();root.fuel.extinguish();refresh(level,e,false);
            List<BlockPos> reverse=new ArrayList<>(e.cells.keySet());reverse.remove(e.root);Collections.reverse(reverse);reverse.add(e.root);
            List<BlockPos> restored=new ArrayList<>();
            try{
                for(BlockPos p:reverse){Cell c=e.cells.get(p);restored.add(p);if(!matches(level,p,c,e)||!ApplianceRoofAdapter.restore(level,p,c.original(),c.roofData()))throw new IllegalStateException("restoration interrupted at "+p);}
                for(var row:e.cells.entrySet())if(!level.getBlockState(row.getKey()).equals(row.getValue().original())||!ApplianceRoofAdapter.capture(level.getBlockEntity(row.getKey())).equals(row.getValue().roofData()))throw new IllegalStateException("final restoration mismatch");
                if(!sameAuthority(level,player,e))throw new IllegalStateException("house ownership changed during restoration");
                if(!player.hasInfiniteMaterials()){
                    List<ItemStack> payout=new ArrayList<>();payout.add(new ItemStack(ApplianceRegistry.DEEDS.get(e.variant).get()));
                    int whole=fuel.queuedTinder()+fuel.pendingTinder();
                    if(whole>0)payout.add(new ItemStack(ApplianceRegistry.TINDER.get(),whole));
                    if(charcoal>0)payout.add(new ItemStack(net.minecraft.world.item.Items.CHARCOAL,charcoal));
                    if(!giveBatch(player,payout))throw new IllegalStateException("deed/kindling delivery refused");
                }else if((fuel.pendingTinder()>0||charcoal>0)&&!giveBatch(player,java.util.stream.Stream.of(
                        new ItemStack(ApplianceRegistry.TINDER.get(),fuel.pendingTinder()),new ItemStack(net.minecraft.world.item.Items.CHARCOAL,charcoal)).filter(s->!s.isEmpty()).toList())){
                    throw new IllegalStateException("persisted migration claim delivery refused");
                }
                data.remove(e);ApplianceRecovery.get(level).forget(e.id);
                tell(player,"Appliance re-deeded; saved construction restored.");return true;
            }catch(RuntimeException ex){
                boolean rolled=true;
                for(BlockPos p:restored){
                    try{
                        Cell c=e.cells.get(p);if(!available(level,p)){rolled=false;continue;}
                        if(matches(level,p,c,e))continue;
                        if(level.getBlockState(p).equals(c.original())&&ApplianceRoofAdapter.capture(level.getBlockEntity(p)).equals(c.roofData()))
                            rolled&=set(level,p,c.placed(),Block.UPDATE_CLIENTS|STAGE_FLAGS)&&initializeFragment(level,e,p);
                        else rolled=false;
                    }catch(RuntimeException recoveryFailure){rolled=false;LOG.error("Appliance teardown rollback {} could not recover {}: {}",e.id,p,recoveryFailure.toString());}
                }
                ApplianceBlockEntity controller=controller(level,e);
                if(controller!=null&&(controller.installationId==null||e.id.equals(controller.installationId))){
                    controller.installationId=e.id;controller.geometryVersion=e.geometryVersion;controller.fuel=ApplianceFuel.restore(fuel);controller.charcoal=new ApplianceCharcoal(charcoal);controller.fuel.extinguish();controller.synchronize();
                }else rolled=false;
                rolled&=matchesAll(level,e);
                e.status=rolled?Status.COMMITTED:Status.DAMAGED;e.dirty=true;data.setDirty();refresh(level,e,false);
                tell(player,"Teardown incomplete; no deed or fuel paid. Recovery entry "+e.id+" retained.");LOG.error("Appliance teardown {} failed: {}",e.id,ex.toString());return false;
            }
        });
    }
    public static boolean give(ServerPlayer player,ItemStack stack){return giveBatch(player,List.of(stack));}
    public static boolean claimCharcoal(ServerLevel level,ServerPlayer player,Installation entry,ApplianceBlockEntity root){
        if(mutating()||root.invalidFuel||!canOperate(level,player,entry)||!entry.id.equals(root.installationId))return false;
        int count=root.charcoal.pending();
        boolean paid=mutation(()->root.charcoal.claim(n->giveBatch(player,List.of(new ItemStack(net.minecraft.world.item.Items.CHARCOAL,n)))));
        root.synchronize();
        tell(player,paid?"Collected "+count+" charcoal.":"Make room for the charcoal; it remains saved in this appliance.");
        return paid;
    }
    public static boolean claimPending(ServerLevel level,ServerPlayer player,Installation entry,ApplianceBlockEntity root){
        if(mutating()||root.invalidFuel||!canOperate(level,player,entry)||!entry.id.equals(root.installationId))return false;
        int count=root.fuel.pendingTinder();
        if(count==0)return false;
        boolean paid=mutation(()->root.fuel.claimPending(n->giveBatch(player,List.of(new ItemStack(ApplianceRegistry.TINDER.get(),n)))));
        root.setChanged();root.synchronize();
        tell(player,paid?"Claimed "+count+" excess legacy kindling; active fuel unchanged.":"Kindling claim delivery blocked; the pending claim is preserved.");
        return paid;
    }
    /** Deliver the whole payout, or none. A denied item-entity spawn cannot lose a deed/queue. */
    private static boolean giveBatch(ServerPlayer player,List<ItemStack> stacks){
        var inventory=player.getInventory();
        List<ItemStack> simulated=new ArrayList<>();for(int slot=0;slot<36;slot++)simulated.add(inventory.getItem(slot).copy());
        boolean fits=true;
        for(ItemStack source:stacks){
            int left=source.getCount();
            for(ItemStack slot:simulated)if(!slot.isEmpty()&&ItemStack.isSameItemSameComponents(slot,source)){
                int moved=Math.min(left,Math.max(0,Math.min(inventory.getMaxStackSize(),slot.getMaxStackSize())-slot.getCount()));slot.grow(moved);left-=moved;
            }
            for(int slot=0;slot<simulated.size()&&left>0;slot++)if(simulated.get(slot).isEmpty()){
                int moved=Math.min(left,Math.min(inventory.getMaxStackSize(),source.getMaxStackSize()));simulated.set(slot,source.copyWithCount(moved));left-=moved;
            }
            fits&=left==0;
        }
        if(fits){
            List<ItemStack> before=new ArrayList<>();for(int slot=0;slot<inventory.getContainerSize();slot++)before.add(inventory.getItem(slot).copy());
            for(ItemStack source:stacks){ItemStack copy=source.copy();inventory.add(copy);if(!copy.isEmpty()){
                // Inventory.add has no external event boundary; restore its own partial additions.
                for(int slot=0;slot<before.size();slot++)inventory.setItem(slot,before.get(slot));return false;
            }}
        }else{
            List<ItemEntity> staged=new ArrayList<>();
            try{
                for(ItemStack source:stacks){
                    ItemEntity drop=new ItemEntity(player.serverLevel(),player.getX(),player.getY()+.3,player.getZ(),source.copy());
                    drop.setTarget(player.getUUID());drop.setDefaultPickUpDelay();staged.add(drop);
                    if(!player.serverLevel().addFreshEntity(drop)||!drop.isAlive()){
                        staged.forEach(ItemEntity::discard);return false;
                    }
                }
            }catch(RuntimeException ex){staged.forEach(ItemEntity::discard);throw ex;}
        }
        player.containerMenu.broadcastChanges();return true;
    }
    /** Fail closed on a missing journal: only extinguish geometrically identified fragments, never remove/refund. */
    public static void orphanVisuals(ServerLevel level,BlockPos root,BlockState rootState,boolean wood){
        if(!(rootState.getBlock() instanceof ApplianceRootBlock block))return;
        Direction facing=rootState.getValue(AppliancePartBlock.FACING);
        mutation(()->{
            for(BlockPos local:ApplianceGeometry.cells(block.variant.kind())){
                BlockPos p=ApplianceGeometry.world(root,facing,local);if(!available(level,p))continue;
                BlockState state=level.getBlockState(p);
                if(state.getBlock() instanceof AppliancePartBlock part&&part.variant==block.variant
                        &&state.getValue(AppliancePartBlock.FACING)==facing&&state.getValue(AppliancePartBlock.PART)==ApplianceGeometry.index(block.variant.kind(),local))
                {
                    BlockState off=state.setValue(AppliancePartBlock.VISUAL,wood?ApplianceVisual.LOADED:ApplianceVisual.EMPTY);
                    if(off.hasProperty(ApplianceRootBlock.FIRE_LEVEL))off=off.setValue(ApplianceRootBlock.FIRE_LEVEL,0);
                    level.setBlock(p,off,VISUAL_FLAGS);
                }
            }
            return null;
        });
    }
}
