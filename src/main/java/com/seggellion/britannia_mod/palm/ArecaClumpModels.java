package com.seggellion.britannia_mod.palm;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.seggellion.britannia_mod.BritanniaMod;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static com.seggellion.britannia_mod.palm.PalmVisualBlock.FACING;
import static com.seggellion.britannia_mod.palm.PalmVisualBlock.FORM;

/** Renders the existing Areca planting as overlapping, individually attached crowns. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ArecaClumpModels extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Section> SECTION = new ModelProperty<>();
    private static final Section HIDDEN = new Section(null, null);
    private static final List<String> CROWNS = List.of(
            "main_young", "main_full", "shoot_young", "shoot_full",
            "main_adult", "shoot_adult", "shoot_adult_short");
    private final boolean stem;
    private final Map<ModelResourceLocation, BakedModel> crowns;
    private final Map<QuadKey, List<BakedQuad>> bentQuads = new ConcurrentHashMap<>();

    private record Section(@Nullable BakedModel crown, @Nullable ArecaClumpLayout.Lean lean) {}
    private record QuadKey(ArecaClumpLayout.Lean lean, @Nullable Direction culledSide) {}

    private ArecaClumpModels(BakedModel model, boolean stem, Map<ModelResourceLocation, BakedModel> crowns) {
        super(model);
        this.stem = stem;
        this.crowns = crowns;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (String crown : CROWNS) {
            for (Direction facing : Direction.Plane.HORIZONTAL) event.register(crownModel(crown, facing));
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        var crowns = new HashMap<ModelResourceLocation, BakedModel>();
        for (String crown : CROWNS) {
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                var key = crownModel(crown, facing);
                var model = models.get(key);
                if (model != null) crowns.put(key, model);
            }
        }
        var leafId = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "areca_palm_leaf");
        var stemId = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "areca_palm_stem");
        var bakedCrowns = Map.copyOf(crowns);
        models.replaceAll((id, model) -> {
            if (id.id().equals(stemId)) return new ArecaClumpModels(model, true, bakedCrowns);
            if (id.id().equals(leafId)) return new ArecaClumpModels(model, false, bakedCrowns);
            return model;
        });
    }

    private static ModelResourceLocation crownModel(String crown, Direction facing) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID,
                "block/palms/tier1/areca_palm/clump_" + crown + "_" + facing.getName()));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var facing = state.getValue(FACING);
        if (stem) {
            var cane = ArecaClumpLayout.fromStem(level, pos, facing);
            return cane != null && cane.satellite()
                    ? data.derive().with(SECTION, new Section(null, cane.leanAt(pos))).build() : data;
        }

        int form = state.getValue(FORM);
        var center = form <= 2 ? pos : pos.relative(facing.getOpposite(), form == 4 ? 2 : 1);
        var centerState = level.getBlockState(center);
        if (form == 5 && !ArecaClumpLayout.isCenter(centerState)) {
            center = center.below();
            centerState = level.getBlockState(center);
        }
        if (!ArecaClumpLayout.isCenter(centerState)) return data;
        var cane = ArecaClumpLayout.atCrown(level, center, centerState.getValue(FACING));
        if (cane == null) return data;
        int growthForm = cane.growthForm();
        boolean shortShoot = centerState.getValue(FORM) == 0;
        String name;
        if (growthForm == PalmGeometry.ADULT) {
            name = cane.satellite() ? (shortShoot ? "shoot_adult_short" : "shoot_adult") : "main_adult";
        } else if (cane.satellite()) {
            name = shortShoot ? "shoot_young" : "shoot_full";
        } else {
            name = growthForm == 3 ? "main_young" : "main_full";
        }
        var model = crowns.get(crownModel(name, cane.facing()));
        if (model == null) return data;

        // The outer leaf claims remain in the saved planting. The growing point draws their replacements.
        return data.derive().with(SECTION, form <= 2 ? new Section(model, null) : HIDDEN).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var section = data.get(SECTION);
        if (section == HIDDEN) return List.of();
        if (section != null && section.crown() != null) return section.crown().getQuads(state, side, random, data, layer);

        var quads = originalModel.getQuads(state, side, random, data, layer);
        if (quads.isEmpty() || section == null || section.lean() == null) return quads;
        return bentQuads.computeIfAbsent(new QuadKey(section.lean(), side),
                key -> quads.stream().map(quad -> bend(quad, key.lean())).toList());
    }

    private static BakedQuad bend(BakedQuad quad, ArecaClumpLayout.Lean lean) {
        int[] vertices = quad.getVertices().clone();
        int stride = DefaultVertexFormat.BLOCK.getVertexSize() / Integer.BYTES;
        for (int vertex = 0; vertex < vertices.length; vertex += stride) {
            float x = Float.intBitsToFloat(vertices[vertex]);
            float y = Float.intBitsToFloat(vertices[vertex + 1]);
            float z = Float.intBitsToFloat(vertices[vertex + 2]);
            float offset = (float) lean.offset(y);
            vertices[vertex] = Float.floatToRawIntBits(x + offset * lean.outward().getStepX());
            vertices[vertex + 2] = Float.floatToRawIntBits(z + offset * lean.outward().getStepZ());
        }
        return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), quad.getSprite(),
                quad.isShade(), quad.hasAmbientOcclusion());
    }
}
