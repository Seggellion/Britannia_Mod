package com.seggellion.britannia_mod.cannon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.seggellion.britannia_mod.cannon.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

/** Reuses the approved C02 three-dimensional iron sphere and C01 atlas, at physical scale. */
public final class CannonballRenderer extends EntityRenderer<CannonballProjectile> {
    private final ItemRenderer items;
    private final ItemStack model;
    public CannonballRenderer(EntityRendererProvider.Context c){super(c);items=c.getItemRenderer();model=new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("britannia_mod:cannon_ball")));shadowRadius=.1f;}
    @Override public void render(CannonballProjectile ball,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        pose.pushPose();pose.translate(0,CannonBallistics.RADIUS,0);
        items.renderStatic(model,ItemDisplayContext.NONE,light,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,pose,buffers,ball.level(),ball.getId());pose.popPose();
        super.render(ball,yaw,partial,pose,buffers,light);
    }
    @Override public ResourceLocation getTextureLocation(CannonballProjectile ball){return ResourceLocation.parse("britannia_mod:textures/block/cannon.png");}
}
