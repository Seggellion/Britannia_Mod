package com.seggellion.britannia_mod.palm;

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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static com.seggellion.britannia_mod.palm.PalmVisualBlock.FACING;
import static com.seggellion.britannia_mod.palm.PalmVisualBlock.FORM;

/** Selects the mature Queen Sago stipe and inner crown over the existing claimed blocks. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class MatureCycadStemModels extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<BakedModel> SECTION = new ModelProperty<>();
    private final Map<Section, BakedModel> sections;

    private enum Section {
        SHORT_BASE("short_base"), TALL_BASE("tall_base"), MIDDLE("middle"),
        SHORT_COLLAR("short_collar"), TALL_COLLAR("tall_collar"), CROWN("crown");

        private final String modelName;

        Section(String modelName) {
            this.modelName = modelName;
        }
    }

    private MatureCycadStemModels(BakedModel original, Map<Section, BakedModel> sections) {
        super(original);
        this.sections = sections;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (Section section : Section.values()) event.register(model(section, facing));
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var sections = new EnumMap<Section, BakedModel>(Section.class);
            for (Section section : Section.values()) sections.put(section, models.get(model(section, facing)));
            wrapState(models, sections, "base", facing, PalmGeometry.ADULT);
            for (int form : new int[]{0, 1, 3}) wrapState(models, sections, "stem", facing, form);
            wrapState(models, sections, "leaf", facing, 2);
        }
    }

    private static void wrapState(Map<ModelResourceLocation, BakedModel> models, Map<Section, BakedModel> sections,
                                  String role, Direction facing, int form) {
        var id = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "queen_sago_palm_" + role);
        var key = new ModelResourceLocation(id, "facing=" + facing.getName() + ",form=" + form);
        models.computeIfPresent(key, (location, original) -> new MatureCycadStemModels(original, sections));
    }

    private static ModelResourceLocation model(Section section, Direction facing) {
        var path = "block/palms/tier1/queen_sago_palm/mature_" + section.modelName + "_" + facing.getName();
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, path));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var section = sectionAt(level, pos, state);
        var selected = section == null ? null : sections.get(section);
        return selected == null ? data : data.derive().with(SECTION, selected).build();
    }

    @Nullable
    private static Section sectionAt(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        var parts = PalmBlocks.QUEEN_SAGO;
        var base = parts.base().get();
        var stem = parts.stem().get();
        var facing = state.getValue(FACING);
        if (state.is(base)) {
            var above = level.getBlockState(pos.above());
            if (matches(above, stem, facing, 3)) return Section.SHORT_BASE;
            return isMiddle(above, stem, facing) && matches(level.getBlockState(pos.above(2)), stem, facing, 3)
                    ? Section.TALL_BASE : null;
        }
        if (state.is(parts.leaf().get())) {
            var collar = pos.below();
            return matches(level.getBlockState(collar), stem, facing, 3)
                    && matureCollar(level, collar, base, stem, facing) != null ? Section.CROWN : null;
        }
        if (state.getValue(FORM) == 3) return matureCollar(level, pos, base, stem, facing);

        var below = level.getBlockState(pos.below());
        return matches(below, base, facing, PalmGeometry.ADULT)
                && matches(level.getBlockState(pos.above()), stem, facing, 3) ? Section.MIDDLE : null;
    }

    @Nullable
    private static Section matureCollar(BlockAndTintGetter level, BlockPos collar, Block base, Block stem,
                                        Direction facing) {
        var below = level.getBlockState(collar.below());
        if (matches(below, base, facing, PalmGeometry.ADULT)) return Section.SHORT_COLLAR;
        return isMiddle(below, stem, facing)
                && matches(level.getBlockState(collar.below(2)), base, facing, PalmGeometry.ADULT)
                ? Section.TALL_COLLAR : null;
    }

    private static boolean matches(BlockState state, Block block, Direction facing, int form) {
        return state.is(block) && state.getValue(FACING) == facing && state.getValue(FORM) == form;
    }

    private static boolean isMiddle(BlockState state, Block stem, Direction facing) {
        return state.is(stem) && state.getValue(FACING) == facing && state.getValue(FORM) <= 1;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var section = data.get(SECTION);
        return (section == null ? originalModel : section).getQuads(state, side, random, data, layer);
    }
}
