package com.seggellion.britannia_mod.gametest.cannon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** Client-only C01 prototype; entire package is omitted from distributable jars. */
@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class CannonArtClient {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        if(CannonArtPreview.enabled()) event.registerBlockEntityRenderer(CannonArtPreview.type,Renderer::new);
    }
    public static final class Model extends GeoModel<CannonArtPreview.Controller> {
        private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("britannia_mod",path); }
        @Override public ResourceLocation getModelResource(CannonArtPreview.Controller c) { return id("geo/cannon.geo.json"); }
        @Override public ResourceLocation getTextureResource(CannonArtPreview.Controller c) { return id("textures/block/cannon.png"); }
        @Override public ResourceLocation getAnimationResource(CannonArtPreview.Controller c) { return id("animations/cannon.animation.json"); }
        @Override public void setCustomAnimations(CannonArtPreview.Controller c,long instance,AnimationState<CannonArtPreview.Controller> state) {
            super.setCustomAnimations(c,instance,state);
            getBone("aim_yaw").orElseThrow().setRotY((float)Math.toRadians(c.yaw()));
            getBone("barrel_pitch_pivot").orElseThrow().setRotX((float)Math.toRadians(c.elevation()));
            getBone("muzzle_socket").orElseThrow().setTrackingMatrices(true);
            getBone("barrel_pitch_pivot").orElseThrow().setTrackingMatrices(true);
        }
    }
    public static final class Renderer extends GeoBlockRenderer<CannonArtPreview.Controller> {
        public Renderer(BlockEntityRendererProvider.Context context) { super(new Model()); }
        @Override protected void rotateBlock(Direction facing,PoseStack pose) {
            int degrees=switch(facing) {case EAST->270;case SOUTH->180;case WEST->90;default->0;};
            pose.mulPose(Axis.YP.rotationDegrees(degrees));pose.translate(.5,0,1.75);
        }
        @Override public AABB getRenderBoundingBox(CannonArtPreview.Controller c) { return c.getRenderBoundingBox(); }
        @Override public boolean shouldRenderOffScreen(CannonArtPreview.Controller c) { return true; }
    }
}
