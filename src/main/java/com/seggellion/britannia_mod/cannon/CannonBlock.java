package com.seggellion.britannia_mod.cannon;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.*;

public final class CannonBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty PART=IntegerProperty.create("part",0,CannonGeometry.CELLS-1);
    public CannonBlock(){super(Properties.of().strength(-1,3600000).noOcclusion().dynamicShape().noLootTable().pushReaction(PushReaction.BLOCK));registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(PART,0));}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING,PART);}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return s.getValue(PART)==0?new CannonBlockEntity(p,s):new CannonMemberBlockEntity(p,s);}
    @Override protected RenderShape getRenderShape(BlockState s){return s.getValue(PART)==0?RenderShape.ENTITYBLOCK_ANIMATED:RenderShape.INVISIBLE;}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){
        if(l instanceof ServerLevel server&&!com.seggellion.britannia_mod.appliance.ApplianceService.available(server,p))return CannonCollision.shape(s.getValue(FACING),s.getValue(PART));
        var aim=l.getBlockEntity(p) instanceof CannonMemberBlockEntity be?be.aim():CannonAim.NEUTRAL;
        return CannonPoseCollision.shape(s.getValue(FACING),s.getValue(PART),aim);
    }
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return getShape(s,l,p,c);}
    @Override protected void tick(BlockState s,ServerLevel l,BlockPos p,RandomSource r){CannonService.validateAt(l,p);}
    @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moved){
        if(!s.equals(next)&&l instanceof ServerLevel server)CannonService.damageAt(server,p);
        super.onRemove(s,l,p,next,moved);
    }
}
