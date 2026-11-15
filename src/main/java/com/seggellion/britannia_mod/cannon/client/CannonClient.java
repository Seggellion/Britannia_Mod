package com.seggellion.britannia_mod.cannon.client;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.seggellion.britannia_mod.cannon.*;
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

@EventBusSubscriber(modid="britannia_mod",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class CannonClient {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event){event.registerBlockEntityRenderer(CannonRegistry.CONTROLLER.get(),Renderer::new);event.registerEntityRenderer(CannonRegistry.PROJECTILE.get(),CannonballRenderer::new);}
    public static final class Model extends GeoModel<CannonBlockEntity> {
        private static ResourceLocation id(String p){return ResourceLocation.fromNamespaceAndPath("britannia_mod",p);}
        @Override public ResourceLocation getModelResource(CannonBlockEntity c){return id("geo/cannon.geo.json");}
        @Override public ResourceLocation getTextureResource(CannonBlockEntity c){return id("textures/block/cannon.png");}
        @Override public ResourceLocation getAnimationResource(CannonBlockEntity c){return id("animations/cannon.animation.json");}
        @Override public void setCustomAnimations(CannonBlockEntity c,long instance,AnimationState<CannonBlockEntity> state){
            super.setCustomAnimations(c,instance,state);getBone("aim_yaw").orElseThrow().setRotY((float)Math.toRadians(c.aim().yaw()));getBone("barrel_pitch_pivot").orElseThrow().setRotX((float)Math.toRadians(c.aim().pitch()));
            getBone("muzzle_socket").orElseThrow().setTrackingMatrices(true);getBone("barrel_pitch_pivot").orElseThrow().setTrackingMatrices(true);
        }
    }
    public static final class Renderer extends GeoBlockRenderer<CannonBlockEntity> {
        public Renderer(BlockEntityRendererProvider.Context c){super(new Model());}
        @Override protected void rotateBlock(Direction facing,PoseStack p){int degrees=switch(facing){case EAST->270;case SOUTH->180;case WEST->90;default->0;};p.mulPose(Axis.YP.rotationDegrees(degrees));p.translate(.5,0,1.75);}
        @Override public AABB getRenderBoundingBox(CannonBlockEntity c){return c.getRenderBoundingBox();}
        @Override public boolean shouldRenderOffScreen(CannonBlockEntity c){return true;}
    }
}
