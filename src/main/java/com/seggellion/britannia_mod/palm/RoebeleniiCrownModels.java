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

import static com.seggellion.britannia_mod.palm.PalmVisualBlock.FACING;
import static com.seggellion.britannia_mod.palm.PalmVisualBlock.FORM;

/** Selects crown art from the plant's placed stem, leaving juvenile leaf states reusable. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class RoebeleniiCrownModels extends BakedModelWrapper<BakedModel> {
    private static final String PALM = "roebelenii_palm";
    private static final ModelProperty<BakedModel> CROWN = new ModelProperty<>();
    private final BakedModel shaggy;
    private final BakedModel turned;
    private final BakedModel legacy;
    private final boolean outer;

    private RoebeleniiCrownModels(BakedModel original, BakedModel shaggy, @Nullable BakedModel turned,
                                 @Nullable BakedModel legacy, boolean outer) {
        super(original);
        this.shaggy = shaggy;
        this.turned = turned;
        this.legacy = legacy;
        this.outer = outer;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (int form = 2; form <= 5; form++) {
                event.register(model("shaggy_leaf_" + form, facing));
                if (form == 3 || form == 4) {
                    event.register(model("shaggy_leaf_" + form + "_turn", facing));
                    event.register(model("mature_leaf_" + form, facing));
                }
            }
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        var leafId = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, PALM + "_leaf");
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (int form = 2; form <= 5; form++) {
                boolean outer = form == 3 || form == 4;
                var shaggy = models.get(model("shaggy_leaf_" + form, facing));
                if (shaggy == null) continue;
                var turned = outer ? models.get(model("shaggy_leaf_" + form + "_turn", facing)) : null;
                var legacy = outer ? models.get(model("mature_leaf_" + form, facing)) : null;
                var key = new ModelResourceLocation(leafId, "facing=" + facing.getName() + ",form=" + form);
                models.computeIfPresent(key, (id, original) -> new RoebeleniiCrownModels(original, shaggy, turned, legacy, outer));
            }
        }
    }

    private static ModelResourceLocation model(String section, Direction facing) {
        String path = "block/palms/tier1/" + PALM + "/" + section + "_" + facing.getName();
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, path));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var parts = PalmBlocks.ROEBELENII;
        Direction side = state.getValue(FACING);
        BlockPos center = outer ? pos.relative(side.getOpposite()) : pos;
        BlockState hub = level.getBlockState(center);
        if (!hub.is(parts.leaf().get()) || (hub.getValue(FORM) != 2 && hub.getValue(FORM) != 5)) return data;
        Direction facing = hub.getValue(FACING);
        var top = level.getBlockState(center.below());
        if (!isStem(top, facing)) return data;

        BakedModel replacement;
        if (top.getValue(FORM) == PalmB4Geometry.SHORT_CROWN_STEM) {
            BlockState base = level.getBlockState(center.below(2));
            if (isStem(base, facing)) base = level.getBlockState(center.below(3));
            if (!isAdultBase(base, facing)) return data;
            boolean turn = side == facing || side == facing.getCounterClockWise();
            replacement = turn && turned != null ? turned : shaggy;
        } else {
            if (legacy == null || !isStem(level.getBlockState(center.below(2)), facing)) return data;
            BlockState base = level.getBlockState(center.below(3));
            if (isStem(base, facing)) base = level.getBlockState(center.below(4));
            if (!isAdultBase(base, facing)) return data;
            replacement = legacy;
        }
        return data.derive().with(CROWN, replacement).build();
    }

    private static boolean isAdultBase(BlockState state, Direction facing) {
        return state.is(PalmBlocks.ROEBELENII.base().get())
                && state.getValue(FORM) == PalmGeometry.ADULT && state.getValue(FACING) == facing;
    }

    private static boolean isStem(BlockState state, Direction facing) {
        return state.is(PalmBlocks.ROEBELENII.stem().get()) && state.getValue(FACING) == facing;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var replacement = data.get(CROWN);
        return (replacement == null ? originalModel : replacement).getQuads(state, side, random, data, layer);
    }
}
