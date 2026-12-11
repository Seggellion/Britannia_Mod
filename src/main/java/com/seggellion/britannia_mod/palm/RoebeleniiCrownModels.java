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

/** Supplies older outer feathers when the shared leaf states belong to a mature Roebelenii. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class RoebeleniiCrownModels extends BakedModelWrapper<BakedModel> {
    private static final String PALM = "roebelenii_palm";
    private static final ModelProperty<Boolean> MATURE = new ModelProperty<>();
    private final BakedModel mature;

    private RoebeleniiCrownModels(BakedModel original, BakedModel mature) {
        super(original);
        this.mature = mature;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            event.register(model(3, facing));
            event.register(model(4, facing));
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        var leafId = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, PALM + "_leaf");
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (int form = 3; form <= 4; form++) {
                var mature = models.get(model(form, facing));
                if (mature == null) continue;
                var key = new ModelResourceLocation(leafId, "facing=" + facing.getName() + ",form=" + form);
                models.computeIfPresent(key, (id, original) -> new RoebeleniiCrownModels(original, mature));
            }
        }
    }

    private static ModelResourceLocation model(int form, Direction facing) {
        String path = "block/palms/tier1/" + PALM + "/mature_leaf_" + form + "_" + facing.getName();
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, path));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var parts = PalmBlocks.ROEBELENII;
        BlockPos center = pos.relative(state.getValue(FACING).getOpposite());
        BlockState hub = level.getBlockState(center);
        if (!hub.is(parts.leaf().get()) || (hub.getValue(FORM) != 2 && hub.getValue(FORM) != 5)) return data;
        Direction facing = hub.getValue(FACING);
        if (!isStem(level.getBlockState(center.below()), facing)
                || !isStem(level.getBlockState(center.below(2)), facing)) return data;

        BlockState base = level.getBlockState(center.below(3));
        if (isStem(base, facing)) base = level.getBlockState(center.below(4));
        return base.is(parts.base().get()) && base.getValue(FORM) == PalmGeometry.ADULT && base.getValue(FACING) == facing
                ? data.derive().with(MATURE, true).build() : data;
    }

    private static boolean isStem(BlockState state, Direction facing) {
        return state.is(PalmBlocks.ROEBELENII.stem().get()) && state.getValue(FACING) == facing;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var model = Boolean.TRUE.equals(data.get(MATURE)) ? mature : originalModel;
        return model.getQuads(state, side, random, data, layer);
    }
}
