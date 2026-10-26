package com.seggellion.britannia_mod.appliance;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Real occupied body fragment; only its authored geometry collides. No part has ordinary loot. */
public class AppliancePartBlock extends HorizontalDirectionalBlock {
    @Override protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec() { return com.mojang.serialization.MapCodec.unit(this); }
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 35);
    public static final EnumProperty<ApplianceVisual> VISUAL = EnumProperty.create("visual", ApplianceVisual.class);
    public final ApplianceVariant variant;
    public AppliancePartBlock(ApplianceVariant variant) {
        super(Properties.of().strength(3.5f).noOcclusion().pushReaction(PushReaction.BLOCK)
                .lightLevel(s -> s.getValue(VISUAL) == ApplianceVisual.LIT && s.getValue(PART) == 1 ? 13 : 0));
        this.variant = variant;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, 1).setValue(VISUAL, ApplianceVisual.EMPTY));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, PART, VISUAL); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return ApplianceGeometry.shape(variant.kind(), s.getValue(PART), s.getValue(FACING));
    }
    @Override protected List<ItemStack> getDrops(BlockState s, LootParams.Builder p) { return List.of(); }
    @Override public void animateTick(BlockState state,Level level,BlockPos pos,net.minecraft.util.RandomSource random) {
        if(state.getValue(PART)==1&&state.getValue(VISUAL)==ApplianceVisual.LIT&&random.nextInt(12)==0)
            level.playLocalSound(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,net.minecraft.sounds.SoundEvents.FIRE_AMBIENT,net.minecraft.sounds.SoundSource.BLOCKS,.25f,.8f+random.nextFloat()*.25f,false);
    }
    @Override public BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override public BlockState mirror(BlockState s, Mirror m) { return rotate(s, m.getRotation(s.getValue(FACING))); }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return ApplianceInteraction.use(level, pos, player, hand, stack);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return ApplianceInteraction.empty(level, pos, player);
    }
    @Override protected void onRemove(BlockState old, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (level instanceof ServerLevel server && old.getBlock() != next.getBlock()) ApplianceService.damage(server, pos);
        super.onRemove(old, level, pos, next, moving);
    }
}
