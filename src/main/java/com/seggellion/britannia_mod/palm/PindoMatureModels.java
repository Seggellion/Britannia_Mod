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

/** Draws the mature Pindo from its saved woody courses and crown socket. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class PindoMatureModels extends BakedModelWrapper<BakedModel> {
    private static final int SHORT_WOOD = 4;
    private static final int TALL_WOOD = 5;
    private static final ModelProperty<BakedModel> SECTION = new ModelProperty<>();
    private static final ModelProperty<Boolean> HIDE = new ModelProperty<>();
    private static final List<String> ASSETS = List.of("compact", "wide", "base", "stem_1", "stem_2", "stem_3",
            "stem_4", "collar_4", "collar_5", "low_compact", "low_wide", "higher_compact", "higher_wide",
            "low_collar_2", "low_collar_3");

    private record Crowns(BakedModel compact, BakedModel wide) {}

    private record Sections(Crowns legacy, Crowns low, Crowns higher, BakedModel[] stem, BakedModel[] collar) {}

    private final Sections sections;

    private PindoMatureModels(BakedModel original, Sections sections) {
        super(original);
        this.sections = sections;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (String section : ASSETS) event.register(model(section, facing));
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var stem = new BakedModel[SHORT_WOOD + 1];
            for (int course = 1; course <= SHORT_WOOD; course++) {
                stem[course] = models.get(model("stem_" + course, facing));
            }
            var collar = new BakedModel[TALL_WOOD + 1];
            collar[2] = models.get(model("low_collar_2", facing));
            collar[3] = models.get(model("low_collar_3", facing));
            collar[4] = models.get(model("collar_4", facing));
            collar[5] = models.get(model("collar_5", facing));
            var sections = new Sections(crowns(models, facing, ""), crowns(models, facing, "low_"),
                    crowns(models, facing, "higher_"), stem, collar);
            for (int form = 2; form <= 5; form++) wrap(models, facing, "leaf", form, sections);
            for (int form : List.of(0, 1, 4)) wrap(models, facing, "stem", form, sections);
            var base = models.get(model("base", facing));
            if (base != null) models.computeIfPresent(stateModel("base", facing, PalmGeometry.ADULT), (id, old) -> base);
        }
    }

    private static Crowns crowns(Map<ModelResourceLocation, BakedModel> models, Direction facing, String prefix) {
        return new Crowns(models.get(model(prefix + "compact", facing)), models.get(model(prefix + "wide", facing)));
    }

    private static void wrap(Map<ModelResourceLocation, BakedModel> models, Direction facing, String part,
                             int form, Sections sections) {
        models.computeIfPresent(stateModel(part, facing, form), (id, original) -> new PindoMatureModels(original, sections));
    }

    private static ModelResourceLocation model(String asset, Direction facing) {
        String path = "block/palms/tier1/pindo_palm/adult_" + asset + "_" + facing.getName();
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, path));
    }

    private static ModelResourceLocation stateModel(String part, Direction facing, int form) {
        var id = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "pindo_palm_" + part);
        return new ModelResourceLocation(id, "facing=" + facing.getName() + ",form=" + form);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var parts = PalmBlocks.PINDO;
        var facing = state.getValue(FACING);
        if (state.is(parts.stem().get())) {
            int course = adultCourse(level, pos, facing);
            if (course == 0) return data;
            var model = state.getValue(FORM) == 4
                    ? sections.collar()[course]
                    : course <= SHORT_WOOD ? sections.stem()[course] : null;
            return model == null ? data : data.derive().with(SECTION, model).build();
        }

        int form = state.getValue(FORM);
        boolean outer = form == 3 || form == 4;
        var center = outer ? pos.relative(facing.getOpposite()) : pos;
        var hub = level.getBlockState(center);
        if (!hub.is(parts.leaf().get()) || hub.getValue(FORM) != 2 && hub.getValue(FORM) != 5) return data;
        var shaftFacing = hub.getValue(FACING);
        var collarPos = center.below();
        var collar = level.getBlockState(collarPos);
        if (!collar.is(parts.stem().get()) || collar.getValue(FORM) != 4 || collar.getValue(FACING) != shaftFacing) return data;
        int course = adultCourse(level, collarPos, shaftFacing);
        var crowns = switch (course) {
            case 2 -> sections.low();
            case 3 -> sections.higher();
            case 4, 5 -> sections.legacy();
            default -> null;
        };
        if (crowns == null) return data;
        var replacement = hub.getValue(FORM) == 5 ? crowns.wide() : crowns.compact();
        if (replacement == null) return data;
        // Crown sockets retain their states and claims. The complete crown draws from the hub.
        return outer ? data.derive().with(HIDE, true).build() : data.derive().with(SECTION, replacement).build();
    }

    private static int adultCourse(BlockAndTintGetter level, BlockPos pos, Direction facing) {
        var parts = PalmBlocks.PINDO;
        for (int course = 1; course <= TALL_WOOD; course++) {
            var below = level.getBlockState(pos.below(course));
            if (below.is(parts.base().get())) {
                return below.getValue(FORM) == PalmGeometry.ADULT && below.getValue(FACING) == facing ? course : 0;
            }
            if (!below.is(parts.stem().get()) || below.getValue(FACING) != facing || below.getValue(FORM) > 1) return 0;
        }
        return 0;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        if (data.has(HIDE)) return List.of();
        var selected = data.get(SECTION);
        return (selected == null ? originalModel : selected).getQuads(state, side, random, data, layer);
    }
}
