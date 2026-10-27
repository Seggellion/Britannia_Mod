package com.seggellion.britannia_mod.client.appliance;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonObject;
import com.seggellion.britannia_mod.BritanniaMod;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;

/** Terrain geometry for one owned cell; legacy models retain their original baked transforms. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ApplianceFragmentGeometryLoader
        implements IGeometryLoader<ApplianceFragmentGeometryLoader.Geometry> {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(
            BritanniaMod.MODID, "appliance_fragment");
    public static final ApplianceFragmentGeometryLoader INSTANCE = new ApplianceFragmentGeometryLoader();

    @SubscribeEvent
    public static void register(ModelEvent.RegisterGeometryLoaders event) {
        event.register(ID, INSTANCE);
    }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event){event.registerBlockEntityRenderer(com.seggellion.britannia_mod.appliance.ApplianceRegistry.CONTROLLER.get(),ApplianceFireRenderer::new);}

    @Override
    public Geometry read(JsonObject json, JsonDeserializationContext context) {
        return new Geometry(json.has("legacy")
                ? ResourceLocation.parse(json.get("legacy").getAsString()) : null,
                json.has("masonry_scale")?json.get("masonry_scale").getAsDouble():1);
    }

    public record Geometry(@Nullable ResourceLocation legacy,double masonryScale) implements IUnbakedGeometry<Geometry> {
        @Override
        public void resolveParents(Function<ResourceLocation, UnbakedModel> models,
                IGeometryBakingContext context) {
            if (legacy != null) models.apply(legacy).resolveParents(models);
        }

        @Override
        public BakedModel bake(IGeometryBakingContext context, ModelBaker baker,
                Function<Material, TextureAtlasSprite> sprites, ModelState state,
                ItemOverrides overrides) {
            Map<String, TextureAtlasSprite> materials = new HashMap<>();
            for (String alias : new String[]{"stone", "inner", "baking_floor", "fire_floor", "mantel", "iron", "particle", "polish_stone", "polish_inner", "polish_baking_floor", "polish_fire_floor", "polish_mantel", "polish_iron", "polish_arch"}) {
                materials.put(alias, sprites.apply(context.getMaterial(alias)));
            }
            BakedModel old = legacy == null ? null : baker.bake(legacy, state, sprites);
            // Geometry3 is already split into cells. Its own facing rotates the vertices;
            // applying the blockstate's external transform here would rotate it twice.
            return new ApplianceFragmentBakedModel(old, Map.copyOf(materials),
                    context.getTransforms(), overrides,masonryScale);
        }
    }
}
