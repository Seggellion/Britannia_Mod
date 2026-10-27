package com.seggellion.britannia_mod.appliance;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.*;
import com.seggellion.britannia_mod.structure.StructureRecord;
import com.seggellion.britannia_mod.structure.HouseBuildRights;
import static com.seggellion.britannia_mod.appliance.ApplianceStructures.*;

/** Bounded nine-column geometry3 preflight. No writes, chunk loading, or client authority. */
final class ApplianceExpandedPlan {
    record LayoutCell(String piece,boolean body,boolean center){}
    static LinkedHashMap<BlockPos,LayoutCell> layout(BlockPos root,Direction facing,ApplianceKind kind,int terminalY,int profileY,Direction profileSlope){
        return layout(root,facing,kind,terminalY,profileY,profileSlope,ApplianceCorrectedGeometry.VERSION);
    }
    static LinkedHashMap<BlockPos,LayoutCell> layout(BlockPos root,Direction facing,ApplianceKind kind,int terminalY,int profileY,Direction profileSlope,int version){
        LinkedHashMap<BlockPos,LayoutCell> out=new LinkedHashMap<>();
        Set<BlockPos> body=new HashSet<>();for(var p:ApplianceCorrectedGeometry.body(kind,version))body.add(p.offset());
        boolean low=profileY==root.getY()+4;
        for(var p:low?ApplianceCorrectedGeometry.lowRoof(kind,profileSlope,version):ApplianceCorrectedGeometry.body(kind,version))out.put(ApplianceGeometry.world(root,facing,p.offset()),new LayoutCell(p.piece(),body.contains(p.offset()),p.offset().getX()==0&&p.offset().getZ()==1&&p.offset().getY()>=3));
        BlockPos shaft=ApplianceGeometry.world(root,facing,new BlockPos(0,4,1));
        for(int y=shaft.getY();y<=terminalY;y++)for(var p:ApplianceCorrectedGeometry.shaft(y==terminalY,version)){
            BlockPos q=ApplianceGeometry.world(new BlockPos(shaft.getX(),y,shaft.getZ()),facing,p.offset());
            if(low&&y<=root.getY()+5)continue;
            if(out.put(q,new LayoutCell(p.piece(),false,p.offset().getX()==0&&p.offset().getZ()==0))!=null)throw new IllegalArgumentException("Body/shaft overlap");
        }
        if(profileY!=Integer.MIN_VALUE&&!low)for(var p:ApplianceCorrectedGeometry.profile(profileSlope,version)){
            BlockPos q=ApplianceGeometry.world(new BlockPos(shaft.getX(),profileY,shaft.getZ()),facing,p.offset());
            if(out.containsKey(q)&&out.get(q).body())throw new IllegalArgumentException("Roof transition needs clearance above hood");
            if(q.getY()>=terminalY||q.getY()<shaft.getY())throw new IllegalArgumentException("Roof transition reaches body/outlet");
            out.put(q,new LayoutCell(p.piece(),false,p.offset().getX()==0&&p.offset().getZ()==0));
        }return out;
    }
    static Installation plan(ServerLevel l,ServerPlayer player,BlockPos root,Direction facing,ApplianceVariant variant,StructureRecord house){
        var data=ApplianceStructures.get(l);BlockPos shaft=ApplianceGeometry.world(root,facing,new BlockPos(0,4,1));
        int highest=shaft.getY()-1,reads=0,profileY=Integer.MIN_VALUE,centralProfileY=Integer.MIN_VALUE;Direction slope=null,centralSlope=null;
        int levels=l.getMaxBuildHeight()-shaft.getY();if(levels<=0||levels>512)return fail(player,"Chimney sky scan exceeds the bounded route.");
        for(int y=shaft.getY();y<l.getMaxBuildHeight();y++)for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            BlockPos q=ApplianceGeometry.world(new BlockPos(shaft.getX(),y,shaft.getZ()),facing,new BlockPos(x,0,z));
            if(!ApplianceService.available(l,q))return fail(player,"Load the complete chimney and surrounding sky columns.");
            BlockState s=l.getBlockState(q);reads++;
            if(s.isAir()&&s.getFluidState().isEmpty())continue;
            if(!supports(s,l,q)||!ApplianceService.allowed(l,player,q,house)||!HouseBuildRights.evaluateBreak(l,q,player,ApplianceAuthorization.isAdmin(player)).permitted()||data.at(q)!=null)return fail(player,"Unsupported or protected chimney neighbor at "+q.toShortString());
            highest=Math.max(highest,y);
            if(x==0&&z==0&&!wall(s)){centralProfileY=y;centralSlope=ApplianceRoofAdapter.isSlope(s)?localFacing(facing,ApplianceRoofAdapter.roofFacing(s)):null;}
            if(ApplianceRoofAdapter.isSlope(s)){
                Direction world=ApplianceRoofAdapter.roofFacing(s);Direction local=localFacing(facing,world);
                int plane=y-(x*local.getStepX()+z*local.getStepZ());
                if(plane>profileY){profileY=plane;slope=local;}
            }else if(x==0&&z==0&&!wall(s)&&y>profileY){profileY=y;slope=null;}
        }
        // The primary penetration follows the actual central roof, rather than a differently
        // oriented neighboring eave's extrapolated plane. All nine columns still set clearance.
        if(centralProfileY!=Integer.MIN_VALUE){profileY=centralProfileY;slope=centralSlope;}
        int cap=highest<shaft.getY()?shaft.getY()+1:highest+2;
        if(cap-shaft.getY()+1>64||cap+10>=l.getMaxBuildHeight())return fail(player,"Chimney exceeds height or ten-clear-air limits.");
        LinkedHashMap<BlockPos,LayoutCell> layout;
        try{layout=layout(root,facing,variant.kind(),cap,profileY,slope);}catch(IllegalArgumentException ex){return fail(player,ex.getMessage());}
        if(layout.size()>1024)return fail(player,"Expanded footprint exceeds its bounded cell count.");
        LinkedHashMap<BlockPos,Cell> cells=new LinkedHashMap<>(),retained=new LinkedHashMap<>();
        for(var row:layout.entrySet()){
            BlockPos p=row.getKey();LayoutCell def=row.getValue();
            if(!ApplianceService.available(l,p)||!ApplianceService.allowed(l,player,p,house,def.body())||data.at(p)!=null)return fail(player,"Expanded footprint is unloaded, protected or occupied.");
            BlockState original=l.getBlockState(p);
            if(!original.isAir()&&(def.body()&&!bodyContact(root,facing,variant.kind(),profileY,p,original)||!supports(original,l,p)||!HouseBuildRights.evaluateBreak(l,p,player,ApplianceAuthorization.isAdmin(player)).permitted()))return fail(player,"Clear authorized body/hearth space is required at "+p.toShortString());
            if(def.body()&&p.getY()==root.getY()){
                BlockPos under=p.below();if(!ApplianceService.available(l,under)||!l.getBlockState(under).isFaceSturdy(l,under,Direction.UP))return fail(player,"The entire projected hearth needs a sturdy floor.");
            }
            CompoundTag roof=ApplianceRoofAdapter.capture(l.getBlockEntity(p));
            CompoundTag fragment=ApplianceFragmentBlockEntity.descriptor(def.piece(),facing);
            if((!def.body()||bodyContact(root,facing,variant.kind(),profileY,p,original))&&!def.center()&&wall(original)&&Block.isShapeFullBlock(original.getCollisionShape(l,p))){retained.put(p,new Cell(original,roof,original,fragment));continue;}
            BlockState placed=p.equals(root)?ApplianceRegistry.ROOTS.get(variant).get().defaultBlockState().setValue(AppliancePartBlock.FACING,facing).setValue(AppliancePartBlock.PART,1):fragmentBlock(root,facing,variant,p,ApplianceCorrectedGeometry.VERSION).defaultBlockState().setValue(ApplianceFragmentBlock.TERMINAL,p.getX()==shaft.getX()&&p.getZ()==shaft.getZ()&&p.getY()==cap);
            VoxelShape shape=ApplianceCorrectedGeometry.shape(List.of(def.piece()),facing);
            if(!def.center()&&!original.isAir())shape=Shapes.or(shape,original.getCollisionShape(l,p));
            if(!l.isUnobstructed(null,shape.move(p.getX(),p.getY(),p.getZ())))return fail(player,"An entity obstructs the expanded appliance.");
            cells.put(p,new Cell(original,roof,placed,fragment));
        }
        if(variant.kind()==ApplianceKind.OVEN)for(BlockPos p:List.of(ApplianceCorrectedGeometry.cavity(root,facing,ApplianceCorrectedGeometry.VERSION),ApplianceCorrectedGeometry.access(root,facing,ApplianceCorrectedGeometry.VERSION)))
            if(!ApplianceService.available(l,p)||!l.getBlockState(p).isAir()||l.getBlockEntity(p)!=null||data.at(p)!=null||!ApplianceService.allowed(l,player,p,house,true))return fail(player,"The oven chamber and entrance must start empty.");
        Installation e=new Installation(UUID.randomUUID(),player.getUUID(),house==null?null:house.getHouseUuid(),variant,root,facing,new BlockPos(shaft.getX(),cap,shaft.getZ()),cells,Status.PREPARING,ApplianceCorrectedGeometry.VERSION,retained,profileY,slope);e.planningColumnReads=reads;return e;
    }
    private static Direction localFacing(Direction facing,Direction world){for(Direction d:Direction.Plane.HORIZONTAL){BlockPos q=ApplianceGeometry.world(BlockPos.ZERO,facing,new BlockPos(d.getStepX(),0,d.getStepZ()));if(q.getX()==world.getStepX()&&q.getZ()==world.getStepZ())return d;}throw new IllegalArgumentException();}
    static boolean bodyContact(BlockPos root,Direction facing,ApplianceKind kind,int profileY,BlockPos p,BlockState original){
        BlockPos delta=p.subtract(root);int z=delta.getX()*facing.getOpposite().getStepX()+delta.getZ()*facing.getOpposite().getStepZ();
        if(kind==ApplianceKind.FIREPLACE&&p.getY()>=root.getY()+2&&p.getY()<root.getY()+4&&z==2&&ApplianceRoofAdapter.supportedState(original))return true;
        return profileY==root.getY()+4&&p.getY()==root.getY()+3&&ApplianceRoofAdapter.isSlope(original);
    }
    static ApplianceFragmentBlock fragmentBlock(BlockPos root,Direction facing,ApplianceVariant variant,BlockPos pos,int version){return (variant.kind()==ApplianceKind.OVEN&&pos.equals(ApplianceCorrectedGeometry.bakingSupport(root,facing,version))?ApplianceRegistry.BAKING_FLOORS:ApplianceRegistry.FRAGMENTS).get(variant.material()).get();}
    static boolean wall(BlockState s){String id=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString();return Set.of("minecraft:stone","minecraft:cobblestone","minecraft:stone_bricks","minecraft:sandstone","minecraft:smooth_sandstone","britannia_mod:cobblestone_wall","britannia_mod:stone_wall","britannia_mod:dark_stone_wall","britannia_mod:sandstone_wall","britannia_mod:brick_wall").contains(id);}
    static boolean supports(BlockState s,ServerLevel l,BlockPos p){return ApplianceRoofAdapter.supports(s,l.getBlockEntity(p))||wall(s)&&s.getFluidState().isEmpty()&&!s.hasBlockEntity()&&l.getBlockEntity(p)==null&&!s.is(com.seggellion.britannia_mod.util.ModTags.Blocks.HOUSE_FOUNDATION);}
    private static Installation fail(ServerPlayer p,String why){ApplianceService.tell(p,why);return null;}
}
