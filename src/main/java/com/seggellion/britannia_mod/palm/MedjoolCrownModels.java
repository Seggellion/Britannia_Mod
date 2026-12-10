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
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

import static com.seggellion.britannia_mod.palm.PalmVisualBlock.FACING;
import static com.seggellion.britannia_mod.palm.PalmVisualBlock.FORM;

/** Selects the mature Medjool crown and continuous bark using existing planting blocks. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class MedjoolCrownModels extends BakedModelWrapper<BakedModel> {
    private static final int SHORT_WOOD = 6;
    private static final int TALL_WOOD = 7;
    private static final int[] OUTER_FORMS = {3, 4};
    private static final int[] WOOD_FORMS = {0, 1, 4};
    private static final ModelProperty<BakedModel> SECTION = new ModelProperty<>();
    private final Sections sections;

    private record Sections(BakedModel[] crown, BakedModel[] crosswise, BakedModel[] wood,
                            BakedModel shortCollar, BakedModel tallCollar) {
        BakedModel collar(int course) {
            return switch (course) {
                case SHORT_WOOD -> shortCollar;
                case TALL_WOOD -> tallCollar;
                default -> null;
            };
        }
    }

    private MedjoolCrownModels(BakedModel original, Sections sections) {
        super(original);
        this.sections = sections;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (int form = 2; form <= 5; form++) event.register(model("leaf_" + form, facing));
            for (int form : OUTER_FORMS) event.register(model("leaf_" + form + "_across", facing));
            for (int course = 1; course <= SHORT_WOOD; course++) event.register(model("stem_" + course, facing));
            event.register(model("collar_" + SHORT_WOOD, facing));
            event.register(model("collar_" + TALL_WOOD, facing));
            event.register(model("base", facing));
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        Map<ModelResourceLocation, BakedModel> models = event.getModels();
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var crown = new BakedModel[6];
            var crosswise = new BakedModel[6];
            var wood = new BakedModel[TALL_WOOD + 1];
            for (int form = 2; form <= 5; form++) crown[form] = models.get(model("leaf_" + form, facing));
            for (int form : OUTER_FORMS) crosswise[form] = models.get(model("leaf_" + form + "_across", facing));
            for (int course = 1; course <= SHORT_WOOD; course++) wood[course] = models.get(model("stem_" + course, facing));
            var sections = new Sections(crown, crosswise, wood, models.get(model("collar_" + SHORT_WOOD, facing)),
                    models.get(model("collar_" + TALL_WOOD, facing)));
            for (int form = 2; form <= 5; form++) wrap(models, sections, "leaf", facing, form);
            for (int form : WOOD_FORMS) wrap(models, sections, "stem", facing, form);
            var base = models.get(model("base", facing));
            if (base != null) models.computeIfPresent(stateModel("base", facing, PalmGeometry.ADULT), (id, original) -> base);
        }
    }

    private static void wrap(Map<ModelResourceLocation, BakedModel> models, Sections sections, String block,
                             Direction facing, int form) {
        models.computeIfPresent(stateModel(block, facing, form), (id, original) -> new MedjoolCrownModels(original, sections));
    }

    private static ModelResourceLocation stateModel(String block, Direction facing, int form) {
        var id = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "medjool_palm_" + block);
        return new ModelResourceLocation(id, "facing=" + facing.getName() + ",form=" + form);
    }

    private static ModelResourceLocation model(String section, Direction facing) {
        var path = "block/palms/tier1/medjool_palm/mature_" + section + "_" + facing.getName();
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, path));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var stem = state.is(PalmBlocks.MEDJOOL.stem().get());
        var section = stem ? stemSection(level, pos, state) : crownSection(level, pos, state);
        return section == null ? data : data.derive().with(SECTION, section).build();
    }

    private BakedModel crownSection(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        int form = state.getValue(FORM);
        boolean outer = form == 3 || form == 4;
        var direction = state.getValue(FACING);
        var center = outer ? pos.relative(direction.getOpposite()) : pos;
        var parts = PalmBlocks.MEDJOOL;
        var centerState = level.getBlockState(center);
        if (!centerState.is(parts.leaf().get())) return null;
        int centerForm = centerState.getValue(FORM);
        if (centerForm != 2 && centerForm != 5) return null;
        var facing = centerState.getValue(FACING);
        var collar = level.getBlockState(center.below());
        if (!collar.is(parts.stem().get()) || collar.getValue(FORM) != 4 || collar.getValue(FACING) != facing) return null;

        var root = level.getBlockState(center.below(SHORT_WOOD + 1));
        if (root.is(parts.stem().get())) root = level.getBlockState(center.below(TALL_WOOD + 1));
        if (!adultBase(root, facing)) return null;
        var crossing = sections.crosswise()[form];
        return outer && facing.getAxis() != direction.getAxis() && crossing != null ? crossing : sections.crown()[form];
    }

    private BakedModel stemSection(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        var facing = state.getValue(FACING);
        for (int course = 1; course <= TALL_WOOD; course++) {
            var below = level.getBlockState(pos.below(course));
            if (adultBase(below, facing)) {
                return state.getValue(FORM) == 4 ? sections.collar(course) : sections.wood()[course];
            }
            if (!below.is(PalmBlocks.MEDJOOL.stem().get()) || below.getValue(FACING) != facing
                    || below.getValue(FORM) > 1) return null;
        }
        return null;
    }

    private static boolean adultBase(BlockState state, Direction facing) {
        return state.is(PalmBlocks.MEDJOOL.base().get()) && state.getValue(FORM) == PalmGeometry.ADULT
                && state.getValue(FACING) == facing;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var section = data.get(SECTION);
        return (section == null ? originalModel : section).getQuads(state, side, random, data, layer);
    }
}
