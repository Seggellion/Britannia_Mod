package com.seggellion.britannia_mod.cannon;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Neutral C03 render controller; loading and aiming remain C04. */
public final class CannonBlockEntity extends CannonMemberBlockEntity implements GeoBlockEntity {
    private final AnimatableInstanceCache cache=GeckoLibUtil.createInstanceCache(this);
    public CannonBlockEntity(BlockPos p,BlockState s){super(CannonRegistry.CONTROLLER.get(),p,s);}
    @Override public void registerControllers(AnimatableManager.ControllerRegistrar c){}
    @Override public AnimatableInstanceCache getAnimatableInstanceCache(){return cache;}
    public AABB getRenderBoundingBox(){return CannonGeometry.reservation(worldPosition,getBlockState().getValue(CannonBlock.FACING)).inflate(.05);}
}
