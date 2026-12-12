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

/** Adult visual substitution keeps the claimed wood and crown states of both retention variants. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CaliforniaFanCrownModels extends BakedModelWrapper<BakedModel> {
    private static final String SPECIES = "california_fan_palm";
    private static final List<String> SECTIONS = List.of("short", "long", "wide_short", "wide_long", "outer", "slant", "rear");
    private static final ModelProperty<BakedModel> ADULT = new ModelProperty<>();
    private final BakedModel ordinaryAdult;
    private final BakedModel alternateAdult;
    private final boolean stem;
    private final boolean inner;

    private CaliforniaFanCrownModels(BakedModel original, BakedModel ordinaryAdult, BakedModel alternateAdult,
                                    boolean stem, boolean inner) {
        super(original);
        this.ordinaryAdult = ordinaryAdult;
        this.alternateAdult = alternateAdult;
        this.stem = stem;
        this.inner = inner;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (String section : SECTIONS) event.register(model(section, facing));
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            wrap(models, block("leaf", facing, 2), model("short", facing), model("long", facing), false, true);
            wrap(models, block("leaf", facing, 5), model("wide_short", facing), model("wide_long", facing), false, true);
            wrap(models, block("leaf", facing, 3), model("outer", facing), model("rear", facing), false, false);
            wrap(models, block("leaf", facing, 4), model("slant", facing), model("rear", facing), false, false);
            // The old retained courses share this exact bare bark. The new skirt lives at the leaf hub.
            var bark = block("stem", facing, 0);
            wrap(models, block("stem", facing, 3), bark, bark, true, false);
        }
    }

    private static void wrap(Map<ModelResourceLocation, BakedModel> models, ModelResourceLocation original,
                             ModelResourceLocation ordinary, ModelResourceLocation alternate, boolean stem, boolean inner) {
        var first = models.get(ordinary);
        var second = models.get(alternate);
        if (first != null && second != null) {
            models.computeIfPresent(original, (key, fallback) ->
                    new CaliforniaFanCrownModels(fallback, first, second, stem, inner));
        }
    }

    private static ModelResourceLocation model(String section, Direction facing) {
        return ModelResourceLocation.standalone(id("block/palms/tier1/" + SPECIES + "/adult_fans_" + section
                + "_" + facing.getName()));
    }

    private static ModelResourceLocation block(String role, Direction facing, int form) {
        return new ModelResourceLocation(id(SPECIES + "_" + role), "facing=" + facing.getName() + ",form=" + form);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, path);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var parts = PalmBlocks.CALIFORNIA_FAN;
        var facing = state.getValue(FACING);
        var center = inner ? pos : pos.relative(facing.getOpposite());
        if (stem) {
            var above = level.getBlockState(pos.above());
            center = above.is(parts.stem().get()) && above.getValue(FORM) == 3
                    && above.getValue(FACING) == facing ? pos.above(2) : pos.above();
        }
        var hub = level.getBlockState(center);
        if (!hub.is(parts.leaf().get()) || (hub.getValue(FORM) != 2 && hub.getValue(FORM) != 5)) return data;
        var collar = level.getBlockState(center.below());
        var heading = hub.getValue(FACING);
        if (!collar.is(parts.stem().get()) || collar.getValue(FORM) != 3 || collar.getValue(FACING) != heading) return data;

        for (int depth = 8; depth <= 9; depth++) {
            var base = level.getBlockState(center.below(depth));
            if (!base.is(parts.base().get()) || base.getValue(FORM) != PalmGeometry.ADULT
                    || base.getValue(FACING) != heading) continue;
            var course = level.getBlockState(center.below(2));
            boolean longer = course.is(parts.stem().get()) && course.getValue(FORM) == 3
                    && course.getValue(FACING) == heading;
            boolean alternate = inner ? longer : !stem && facing == heading.getOpposite();
            return data.derive().with(ADULT, alternate ? alternateAdult : ordinaryAdult).build();
        }
        return data;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var model = data.get(ADULT);
        return (model == null ? originalModel : model).getQuads(state, side, random, data, layer);
    }
}
