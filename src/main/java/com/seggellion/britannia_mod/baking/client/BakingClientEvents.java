package com.seggellion.britannia_mod.baking.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.seggellion.britannia_mod.baking.*;
import com.seggellion.britannia_mod.registry.ItemRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Per-draw item resolution, normal packed lighting; no shared mutable stage tint. */
@EventBusSubscriber(modid="britannia_mod",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class BakingClientEvents {
    private BakingClientEvents() {}
    private static ResourceLocation id(String name) {return ResourceLocation.fromNamespaceAndPath("britannia_mod",name);}
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {event.enqueueWork(()->{
        for(var grain:Grain.values()){
            ItemProperties.register(ItemRegistry.flourFor(grain),id("flour_open"),(stack,level,entity,seed)->BakingState.read(stack).map(s->s.opened()?1f:0f).orElse(0f));
            ItemProperties.register(ItemRegistry.flourFor(grain),id("flour_portions"),(stack,level,entity,seed)->BakingState.read(stack).map(s->(float)s.portions()).orElse(0f));
        }
        ItemProperties.register(ItemRegistry.STAGED_LOAF.get(),id("bread_stage"),(stack,level,entity,seed)->BakingState.read(stack).map(BakingState::breadStage).orElse(0));
        ItemProperties.register(ItemRegistry.PITCHER_EMPTY.get(),id("water_units"),(stack,level,entity,seed)->WaterPortions.read(stack).orElse(0));
        ItemProperties.register(ItemRegistry.SOAKING_BARLEY_BOWL.get(),id("barley_state"),(stack,level,entity,seed)->BakingState.read(stack).map(s->s.heatedTicks()>=1200?2:s.ready(level==null?0:level.getGameTime())?1:0).orElse(0));
    });}
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {event.registerBlockEntityRenderer(BakingRegistry.CONTENT_ENTITY.get(),ContentRenderer::new);}
    public static final class ContentRenderer implements BlockEntityRenderer<BakingContentBlockEntity> {
        public ContentRenderer(BlockEntityRendererProvider.Context context) {}
        @Override public void render(BakingContentBlockEntity food,float partial,PoseStack poses,MultiBufferSource buffers,int light,int overlay) {
            var payload=food.payload();if(payload.isEmpty()) return;
            poses.pushPose();try {
                poses.translate(.5,.5,.5);
                // Models already lie flat. Only the installation's horizontal facing is applied.
                poses.mulPose(Axis.YP.rotationDegrees(180-food.getBlockState().getValue(BakingContentBlock.FACING).toYRot()));
                Minecraft.getInstance().getItemRenderer().renderStatic(payload,ItemDisplayContext.FIXED,light,overlay,poses,buffers,food.getLevel(),(int)food.getBlockPos().asLong());
            } finally {poses.popPose();}
        }
    }
}
