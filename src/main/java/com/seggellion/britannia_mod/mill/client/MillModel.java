package com.seggellion.britannia_mod.mill.client;

import com.seggellion.britannia_mod.mill.MillBlockEntity;
import com.seggellion.britannia_mod.mill.MillMode;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

public final class MillModel extends GeoModel<MillBlockEntity> {
    private static ResourceLocation id(String path) {return ResourceLocation.fromNamespaceAndPath("britannia_mod",path);}
    @Override public ResourceLocation getModelResource(MillBlockEntity mill) {return id("geo/grain_mill.geo.json");}
    @Override public ResourceLocation getTextureResource(MillBlockEntity mill) {return id("textures/block/grain_mill.png");}
    @Override public ResourceLocation getAnimationResource(MillBlockEntity mill) {return id("animations/grain_mill.animation.json");}
    @Override public void setCustomAnimations(MillBlockEntity mill,long instanceId,AnimationState<MillBlockEntity> state) {
        super.setCustomAnimations(mill,instanceId,state);
        for(int i=1;i<=4;i++) {final int fill=i;getBone("fill_"+i).ifPresent(b->b.setHidden(mill.visibleFill()!=fill));}
        getBone("mode_lever").ifPresent(b->b.setRotX((float)Math.toRadians(mill.visibleMode()==MillMode.FINE?-30:30)));
        getBone("bone4").ifPresent(b->b.setHidden(!mill.visibleBusy()));
        if(!mill.visibleBusy()) {
            getBone("bone2").ifPresent(b->{b.setRotX(0);b.setRotY(0);b.setRotZ((float)Math.toRadians(25));});
            for(String name:new String[]{"bone","bone3"}) getBone(name).ifPresent(b->{b.setRotX(0);b.setRotY(0);b.setRotZ(0);});
            getBone("bone4").ifPresent(b->{b.setPosX(0);b.setPosY(0);b.setPosZ(0);});
        }
    }
}
