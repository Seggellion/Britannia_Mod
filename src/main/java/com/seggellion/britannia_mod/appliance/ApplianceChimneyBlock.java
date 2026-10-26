package com.seggellion.britannia_mod.appliance;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class ApplianceChimneyBlock extends HorizontalDirectionalBlock {
    @Override protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec() { return com.mojang.serialization.MapCodec.unit(this); }
    public enum Section implements StringRepresentable {
        SHAFT, CAP, FLAT, SLOPE;
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    public static final EnumProperty<Section> SECTION = EnumProperty.create("section", Section.class);
    public static final BooleanProperty SMOKING = BooleanProperty.create("smoking");
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty LEVEL=net.minecraft.world.level.block.state.properties.IntegerProperty.create("level",0,10);
    public final ApplianceMaterial material;
    public ApplianceChimneyBlock(ApplianceMaterial material) {
        super(Properties.of().strength(3.5f).noOcclusion().pushReaction(PushReaction.BLOCK));
        this.material = material;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SECTION, Section.SHAFT).setValue(SMOKING, false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACING,SECTION,SMOKING,LEVEL); }
    @Override protected List<ItemStack> getDrops(BlockState s, LootParams.Builder p) { return List.of(); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c) {
        return ApplianceGeometry.chimneyShape(s.getValue(SECTION).getSerializedName(),s.getValue(FACING));
    }
    @Override protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moving) {
        if(!l.isClientSide&&s.getValue(SECTION)==Section.CAP)l.scheduleTick(p,this,100);
    }
    @Override protected void tick(BlockState s,ServerLevel l,BlockPos p,RandomSource r) {
        if(s.getValue(SECTION)!=Section.CAP||!s.getValue(SMOKING))return;
        var e=ApplianceStructures.get(l).at(p);
        var root=e==null?null:ApplianceService.controller(l,e);
        if(e==null||e.dirty||e.status!=ApplianceStructures.Status.COMMITTED||root==null||!root.fuel.ignited())
            l.setBlock(p,s.setValue(SMOKING,false),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
        else l.scheduleTick(p,this,100);
    }
    @Override public void animateTick(BlockState s, Level l, BlockPos p, RandomSource r) {
        if(s.getValue(SECTION)==Section.CAP)ApplianceClientEffects.terminalSeen.accept(l,p);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return ApplianceInteraction.use(level,pos,player,hand,stack);
    }
    @Override protected void onRemove(BlockState old, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (level instanceof ServerLevel server && old.getBlock()!=next.getBlock()) ApplianceService.damage(server,pos);
        super.onRemove(old,level,pos,next,moving);
    }
}
