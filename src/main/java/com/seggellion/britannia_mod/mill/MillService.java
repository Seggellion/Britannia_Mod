package com.seggellion.britannia_mod.mill;

import com.seggellion.britannia_mod.appliance.ApplianceAuthorization;
import com.seggellion.britannia_mod.appliance.AppliancePlacementTransaction;
import com.seggellion.britannia_mod.appliance.ApplianceService;
import com.seggellion.britannia_mod.appliance.ApplianceStructures;
import com.seggellion.britannia_mod.baking.BakingInventoryPlan;
import com.seggellion.britannia_mod.util.HouseUtil;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import static com.seggellion.britannia_mod.mill.MillStructures.*;

/** Server-thread transactions. A journal row is the sole owner of every machine-paid stack. */
public final class MillService {
    private static final ThreadLocal<Integer> MUTATING=ThreadLocal.withInitial(()->0);
    private static final Map<ServerLevel,Map<UUID,Long>> RECOVERY=new WeakHashMap<>();
    private static final int STAGE_FLAGS=Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    private MillService() {}
    private static <T> T mutation(Supplier<T> action) {
        MUTATING.set(MUTATING.get()+1);try {return action.get();} finally {MUTATING.set(MUTATING.get()-1);}
    }
    public static void tell(ServerPlayer player,String suffix,Object... arguments) {
        player.displayClientMessage(Component.translatable("mill.britannia_mod."+suffix,arguments),true);
    }
    public static boolean requestPlacement(ServerPlayer player,BlockPos support) {
        if(!(player.pick(player.blockInteractionRange(),1,false) instanceof BlockHitResult hit)
                || !hit.getBlockPos().equals(support) || hit.getDirection()!=Direction.UP) return false;
        return place(player,support,player.getDirection().getOpposite());
    }
    public static boolean place(ServerPlayer player,BlockPos support,Direction facing) {
        ServerLevel level=player.serverLevel();ItemStack held=player.getMainHandItem();
        if(MUTATING.get()>0 || player.isSpectator() || !held.is(MillRegistry.DEED.get())
                || held.getCount()!=1 || !facing.getAxis().isHorizontal() || !player.canInteractWithBlock(support,.5)) return false;
        var root=support.above();var house=HouseUtil.enclosingStructure(level,root);
        if(!ApplianceAuthorization.isAdmin(player) && (house==null || !player.getUUID().equals(house.getOwnerUuid()))) {
            tell(player,"owner");return false;
        }
        var data=MillStructures.get(level);
        if(data.quarantined()) {tell(player,"quarantined");return false;}
        var entry=new Installation(UUID.randomUUID(),player.getUUID(),house==null?null:house.getHouseUuid(),root,facing);
        var cells=MillGeometry.cells(root,facing);var snapshots=new ArrayList<BlockSnapshot>();
        for(int i=0;i<18;i++) {
            var pos=cells.get(i);
            if(!ApplianceAuthorization.bodyAllowed(level,player,pos,house) || data.at(pos)!=null
                    || ApplianceStructures.get(level).claims(pos) || !level.getBlockState(pos).isAir()
                    || !level.getFluidState(pos).isEmpty() || level.getBlockEntity(pos)!=null
                    || !level.isUnobstructed(state(entry,i),pos,CollisionContext.of(player))) {tell(player,"space",pos.toShortString());return false;}
            if(MillGeometry.local(i).getY()==0 && (!ApplianceService.available(level,pos.below())
                    || !level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP))) {tell(player,"floor");return false;}
            snapshots.add(BlockSnapshot.create(level.dimension(),level,pos,Block.UPDATE_ALL));
        }
        ItemStack expected=held.copy();
        return mutation(()->{
            if(!data.add(entry)) return false;
            entry.stagingHere=true;var attempted=new HashSet<BlockPos>();
            var result=AppliancePlacementTransaction.execute(18,0,new AppliancePlacementTransaction.Boundary() {
                public boolean stage(int index) {
                    var pos=cells.get(index);attempted.add(pos);
                    if(!ApplianceService.available(level,pos) || !level.getBlockState(pos).isAir()
                            || !level.setBlock(pos,state(entry,index),STAGE_FLAGS)) return false;
                    if(!(level.getBlockEntity(pos) instanceof MillMemberBlockEntity member)) return false;
                    member.initialize(entry.id,entry.root);return true;
                }
                public boolean initializeRoot() {return level.getBlockEntity(root) instanceof MillBlockEntity;}
                public boolean verifyAll() {return matchesAll(level,entry) && authorized(level,player,entry)
                        && player.getMainHandItem()==held && ItemStack.matches(held,expected);}
                public boolean vetoed() {return MillPlacementAuthorization.around(level,player,entry,
                        ()->EventHooks.onMultiBlockPlace(player,snapshots,Direction.UP));}
                public boolean notifyNeighbors() {for(var pos:cells) level.updateNeighborsAt(pos,MillRegistry.MILL.get());return true;}
                public boolean rollback() {
                    boolean complete=true;
                    for(int i=17;i>=0;i--) {
                        var pos=cells.get(i);if(!attempted.contains(pos)) continue;
                        if(!ApplianceService.available(level,pos)) {complete=false;continue;}
                        if(level.getBlockState(pos).isAir() && level.getBlockEntity(pos)==null) continue;
                        var be=level.getBlockEntity(pos);
                        boolean unstamped=level.getBlockState(pos).equals(state(entry,i))
                                && (be==null || be instanceof MillMemberBlockEntity m && m.installationId==null);
                        if(matches(level,entry,i) || unstamped) complete&=level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL);
                        else complete=false;
                    }
                    return complete;
                }
            });
            entry.stagingHere=false;
            if(!result.success()) {
                if(result.rollbackComplete()) data.remove(entry);
                else {entry.status=Status.DAMAGED;entry.cleanup.addAll(cells);data.setDirty();queue(level,entry.id,1);}
                tell(player,"placement_refused");return false;
            }
            entry.status=Status.COMMITTED;entry.paid=true;held.shrink(1);data.setDirty();
            for(var pos:cells) level.sendBlockUpdated(pos,Blocks.AIR.defaultBlockState(),level.getBlockState(pos),Block.UPDATE_ALL);
            synchronize(level,entry);
            level.playSound(null,root,SoundEvents.WOOD_PLACE,SoundSource.BLOCKS,1,1);
            tell(player,"installed");return true;
        });
    }
    private static BlockState state(Installation e,int part) {
        return MillRegistry.MILL.get().defaultBlockState().setValue(MillBlock.FACING,e.facing).setValue(MillBlock.PART,part);
    }
    static boolean matches(ServerLevel level,Installation e,int part) {
        var pos=MillGeometry.cell(e.root,e.facing,part);
        return ApplianceService.available(level,pos) && level.getBlockState(pos).equals(state(e,part))
                && level.getBlockEntity(pos) instanceof MillMemberBlockEntity member
                && e.id.equals(member.installationId) && e.root.equals(member.root);
    }
    public static boolean matchesAll(ServerLevel level,Installation e) {
        for(int i=0;i<18;i++) if(!matches(level,e,i)) return false;return true;
    }
    public static boolean authorized(ServerLevel level,ServerPlayer player,Installation e) {
        if(!ApplianceAuthorization.sameAuthority(level,player,e.creator,e.house,e.root)) return false;
        var own=HouseUtil.enclosingStructure(level,e.root);
        return MillGeometry.cells(e.root,e.facing).stream().allMatch(p->ApplianceAuthorization.bodyAllowed(level,player,p,own));
    }
    public static boolean canOperate(ServerLevel level,ServerPlayer player,Installation e,BlockPos member) {
        return e!=null && e.status==Status.COMMITTED && !MillStructures.get(level).quarantined()
                && MillStructures.get(level).byId(e.id)==e && player.canInteractWithBlock(member,0)
                && MillGeometry.cells(e.root,e.facing).contains(member) && authorized(level,player,e) && matchesAll(level,e);
    }
    public static InteractionResult interact(ServerPlayer player,BlockPos pos,Vec3 hit) {
        var level=player.serverLevel();var e=MillStructures.get(level).at(pos);
        if(!canOperate(level,player,e,pos)) {tell(player,"unavailable");return InteractionResult.FAIL;}
        if(e.invalidJob) {tell(player,"invalid_job");return InteractionResult.FAIL;}
        var held=player.getMainHandItem();
        if(held.getItem() instanceof AxeItem) {MillConfirmation.request(level,player,pos);return InteractionResult.CONSUME;}
        if(e.contents.busy() || MillHoldSessions.operating(level,e.id)) {tell(player,"busy");return InteractionResult.CONSUME;}
        if(!held.isEmpty()) {
            int n=e.contents.insert(held);
            if(n>0) {held.shrink(n);player.getInventory().setChanged();MillStructures.get(level).setDirty();synchronize(level,e);}
            else tell(player,"input");
        }
        // Empty-hand gestures use their own leased protocol, never a vanilla repeated-use packet.
        return InteractionResult.CONSUME;
    }
    private static BlockPos interactionMember(ServerPlayer player,Installation e) {
        if(e!=null && player.pick(player.blockInteractionRange(),1,false) instanceof BlockHitResult hit
                && MillStructures.get(player.serverLevel()).at(hit.getBlockPos())==e) return hit.getBlockPos();
        return e==null?BlockPos.ZERO:e.root;
    }
    public static void openView(ServerPlayer player,Installation e) {openView(player,e,interactionMember(player,e));}
    public static void openView(ServerPlayer player,Installation e,BlockPos member) {
        var level=player.serverLevel();
        if(!canOperate(level,player,e,member) || !player.getMainHandItem().isEmpty()) return;
        player.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inventory,p)->new MillMenu(id,inventory,e.root,e.id,member),
            Component.translatable("mill.britannia_mod.title")),buffer->{buffer.writeBlockPos(e.root);buffer.writeUUID(e.id);buffer.writeBlockPos(member);});
    }
    public static boolean selectMode(ServerPlayer player,Installation e,MillMode mode) {return selectMode(player,e,mode,interactionMember(player,e));}
    public static boolean selectMode(ServerPlayer player,Installation e,MillMode mode,BlockPos member) {
        var level=player.serverLevel();
        if(e==null || !canOperate(level,player,e,member) || e.invalidJob || e.contents.busy() || MillHoldSessions.operating(level,e.id)) return false;
        if(!e.contents.selectMode(mode)) return false;
        MillStructures.get(level).setDirty();synchronize(level,e);
        level.playSound(null,e.root,SoundEvents.LEVER_CLICK,SoundSource.BLOCKS,.4f,mode==MillMode.FINE?.6f:.5f);return true;
    }
    public static boolean returnInput(ServerPlayer player,Installation e) {return returnInput(player,e,interactionMember(player,e));}
    public static boolean returnInput(ServerPlayer player,Installation e,BlockPos member) {
        var level=player.serverLevel();
        if(e==null || !canOperate(level,player,e,member) || e.contents.busy() || MillHoldSessions.operating(level,e.id)) return false;
        var source=e.contents.firstInput();if(source.isEmpty()) return false;
        var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(player),player.getInventory().selected,
            player.getMainHandItem(),player.getOffhandItem(),List.of(source));
        if(plan.isEmpty() || !plan.get().apply(player,()->e.contents.claimFirstInput(source))) {tell(player,"inventory");return false;}
        MillStructures.get(level).setDirty();synchronize(level,e);return true;
    }
    /** Shared validated activation seam; the native interaction also verifies the physical crank ray. */
    public static boolean activate(ServerPlayer player,Installation e,BlockPos member) {
        var level=player.serverLevel();
        if(!player.getMainHandItem().isEmpty() || !canOperate(level,player,e,member) || e.invalidJob) return false;
        if(e.contents.busy()) {tell(player,"busy");return false;}
        if(!e.contents.output().isEmpty()) {tell(player,"collect_output");return false;}
        var paid=e.contents.previewBatch();
        if(paid.isEmpty()) {tell(player,"ten_inputs");return false;}
        var input=new MillRecipeInput(paid,e.contents.mode());
        var found=level.getRecipeManager().getRecipeFor(MillRecipes.TYPE.get(),input,level);
        if(found.isEmpty()) {tell(player,"no_recipe");return false;}
        var recipe=found.get();var result=recipe.value().assemble(input,level.registryAccess());
        if(e.epoch==Long.MAX_VALUE || result.isEmpty()
                || !e.contents.begin(recipe.id(),e.contents.mode(),paid,result,e.epoch+1)) return false;
        e.epoch++;MillStructures.get(level).setDirty();
        if(level.getBlockEntity(e.root) instanceof MillBlockEntity root) root.setWorkPaused(false);
        synchronize(level,e);
        tell(player,"started");return true;
    }
    private static void inspect(ServerPlayer player,Installation e) {
        tell(player,"inspect",Component.translatable("mill.britannia_mod.mode."+e.contents.mode().name().toLowerCase(Locale.ROOT)),
                e.contents.storedCount(),e.contents.output().isEmpty()?Component.translatable("mill.britannia_mod.empty"):e.contents.output().getHoverName());
    }
    public static Optional<String> redeedRefusal(ServerLevel level,ServerPlayer player,Installation e,BlockPos pos) {
        if(!canOperate(level,player,e,pos)) return Optional.of("unavailable");
        if(e.delivering || MillHoldSessions.operating(level,e.id)) return Optional.of("busy");
        if(!e.contents.empty()) return Optional.of("empty_before_redeed");return Optional.empty();
    }
    public static boolean redeed(ServerPlayer player,Installation e,BlockPos pos,ItemStack expectedTool,BlockState expectedState) {
        var level=player.serverLevel();
        if(MUTATING.get()>0 || !(player.getMainHandItem().getItem() instanceof AxeItem)
                || !ItemStack.matches(player.getMainHandItem(),expectedTool) || !level.getBlockState(pos).equals(expectedState)
                || redeedRefusal(level,player,e,pos).isPresent()) return false;
        var plan=BakingInventoryPlan.plan(BakingInventoryPlan.snapshot(player),player.getInventory().selected,
                player.getMainHandItem(),player.getOffhandItem(),List.of(new ItemStack(MillRegistry.DEED.get())));
        if(plan.isEmpty()) {tell(player,"inventory");return false;}
        boolean applied=plan.get().apply(player,()->{
            if(redeedRefusal(level,player,e,pos).isPresent()) return false;
            e.status=Status.REMOVING;e.paid=false;e.cleanup.addAll(MillGeometry.cells(e.root,e.facing));
            MillStructures.get(level).setDirty();return true;
        });
        if(applied) {recover(level,e);tell(player,"redeeded");}return applied;
    }
    public static void synchronize(ServerLevel level,Installation e) {
        if(ApplianceService.available(level,e.root) && level.getBlockEntity(e.root) instanceof MillBlockEntity root
                && e.id.equals(root.installationId)) root.synchronize();
    }
    public static void scheduledTick(ServerLevel level,BlockPos member) {
        if(!(level.getBlockEntity(member) instanceof MillMemberBlockEntity be) || be.installationId==null) return;
        var e=MillStructures.get(level).at(member);if(e==null || !e.id.equals(be.installationId) || e.stagingHere) return;
        if(e.status!=Status.COMMITTED) {recover(level,e);return;}
        boolean loaded=e.unloadingChunks.isEmpty();
        for(int i=0;i<18;i++) {
            var p=MillGeometry.cell(e.root,e.facing,i);
            if(!ApplianceService.available(level,p)) {loaded=false;continue;}
            if(ApplianceService.available(level,p) && !matches(level,e,i)) {removed(level,e.id);return;}
        }
        if(!loaded) {MillHoldSessions.cancelInstallation(level,e.id);return;}
        // Old disk jobs and unleased internal activations cannot progress autonomously.
        if(e.contents.busy() && !MillHoldSessions.operating(level,e.id)) {
            e.contents.cancelAttempt();MillStructures.get(level).setDirty();
            if(level.getBlockEntity(e.root) instanceof MillBlockEntity root) root.setWorkPaused(true);
            synchronize(level,e);
        }
        if(member.equals(e.root)) dispense(level,e);
        else if(!e.contents.output().isEmpty()) level.scheduleTick(e.root,MillRegistry.MILL.get(),1);
    }
    /** Claim before the cancellable spawn, so callbacks and teardown never also own the earned bag. */
    public static boolean dispense(ServerLevel level,Installation e) {
        var output=e.contents.output();
        if(e.delivering || e.status!=Status.COMMITTED || output.isEmpty() || !e.unloadingChunks.isEmpty() || !matchesAll(level,e)) return false;
        var outlet=MillGeometry.world(e.root,e.facing,new Vec3(1,.35,-.6));var pos=BlockPos.containing(outlet);
        if(!ApplianceService.available(level,pos)) return false;
        var drop=new ItemEntity(level,outlet.x,outlet.y,outlet.z,output.copy());drop.setDefaultPickUpDelay();
        if(!level.noCollision(drop,drop.getBoundingBox())) {level.scheduleTick(e.root,MillRegistry.MILL.get(),10);return false;}
        e.delivering=true;boolean spawned=false;
        if(!e.contents.claimOutput(output)) {e.delivering=false;return false;}
        MillStructures.get(level).setDirty();
        try {spawned=level.addFreshEntity(drop);}
        catch(RuntimeException failure){com.mojang.logging.LogUtils.getLogger().warn("Mill {} output spawn failed; retaining paid output",e.id,failure);}
        finally {
            if(!spawned) {
                if(e.status==Status.COMMITTED) {
                    if(!e.contents.restoreOutput(output)) throw new IllegalStateException("Mill pending output ownership changed during spawn");
                } else {e.owed.add(output.copy());queue(level,e.id,1);}
            }
            e.delivering=false;MillStructures.get(level).setDirty();synchronize(level,e);
        }
        if(!spawned && e.status==Status.COMMITTED) level.scheduleTick(e.root,MillRegistry.MILL.get(),10);
        return spawned;
    }
    public static void removed(ServerLevel level,UUID id) {
        if(MUTATING.get()>0) return;
        var e=MillStructures.get(level).byId(id);if(e==null || e.stagingHere) return;
        if(e.status==Status.COMMITTED) {
            MillHoldSessions.cancelInstallation(level,id);
            e.owed.addAll(e.contents.input());e.contents.job().ifPresent(job->e.owed.addAll(job.escrow()));
            var output=e.contents.output();if(!output.isEmpty()) e.owed.add(output);
            if(e.paid) e.owed.add(new ItemStack(MillRegistry.DEED.get()));
            e.contents=new MillContents();e.paid=false;e.status=Status.DAMAGED;
            e.cleanup.addAll(MillGeometry.cells(e.root,e.facing));MillStructures.get(level).setDirty();
        }
        // onRemove runs before the replacement write; defer cleanup so it cannot overwrite it.
        queue(level,id,1);
    }
    public static void removed(ServerLevel level,UUID id,BlockPos member) {
        var e=MillStructures.get(level).at(member);
        if(e!=null && e.id.equals(id)) removed(level,id);
    }
    static void queue(ServerLevel level,UUID id,int delay) {
        RECOVERY.computeIfAbsent(level,k->new HashMap<>()).merge(id,level.getGameTime()+delay,Math::min);
    }
    public static void recoverTick(ServerLevel level) {
        var queue=RECOVERY.get(level);if(queue==null) return;
        var due=queue.entrySet().stream().filter(e->e.getValue()<=level.getGameTime()).map(Map.Entry::getKey).toList();
        for(var id:due) {queue.remove(id);var e=MillStructures.get(level).byId(id);if(e!=null) recover(level,e);}
        if(queue.isEmpty()) RECOVERY.remove(level);
    }
    static void recover(ServerLevel level,Installation e) {
        if(e.stagingHere || e.status==Status.COMMITTED) return;
        // Unknown or internally inconsistent ownership never becomes a new payout or an empty fallback.
        if(e.paid || !e.contents.empty()) return;
        if(e.status==Status.PREPARING) {e.status=Status.DAMAGED;e.cleanup.addAll(MillGeometry.cells(e.root,e.facing));}
        mutation(()->{
            for(var pos:List.copyOf(e.cleanup)) {
                if(!ApplianceService.available(level,pos)) continue;
                int part=MillGeometry.cells(e.root,e.facing).indexOf(pos);
                if(matches(level,e,part)) {
                    if(!level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_ALL)) continue;
                }
                // A different state/UUID is somebody else's block; retain it and release this claim.
                e.cleanup.remove(pos);
            }
            if(ApplianceService.available(level,e.root)) {
                while(!e.owed.isEmpty()) {
                    var drop=new ItemEntity(level,e.root.getX()+.5,e.root.getY()+.25,e.root.getZ()+.5,e.owed.getFirst().copy());
                    drop.setDefaultPickUpDelay();drop.setTarget(e.creator);
                    if(!level.addFreshEntity(drop)) break;
                    e.owed.removeFirst();
                }
            }
            var data=MillStructures.get(level);data.setDirty();
            if(e.cleanup.isEmpty() && e.owed.isEmpty()) data.remove(e);
            else if(!e.owed.isEmpty() && ApplianceService.available(level,e.root)) queue(level,e.id,100);
            return true;
        });
    }
    public static void chunkLoaded(ServerLevel level,net.minecraft.world.level.ChunkPos chunk) {
        for(var e:MillStructures.get(level).inChunk(chunk)) {
            e.unloadingChunks.remove(chunk.toLong());
            if(e.status!=Status.COMMITTED) queue(level,e.id,1);
            else if(ApplianceService.available(level,e.root)) level.scheduleTick(e.root,MillRegistry.MILL.get(),1);
        }
    }
    public static void chunkUnloaded(ServerLevel level,net.minecraft.world.level.ChunkPos chunk) {
        for(var e:MillStructures.get(level).inChunk(chunk)) {
            if(MillGeometry.cells(e.root,e.facing).stream().noneMatch(p->net.minecraft.world.level.ChunkPos.asLong(p)==chunk.toLong())) continue;
            e.unloadingChunks.add(chunk.toLong());
            MillHoldSessions.cancelInstallation(level,e.id);
            if(e.contents.cancelAttempt()) {MillStructures.get(level).setDirty();synchronize(level,e);}
        }
    }
}
