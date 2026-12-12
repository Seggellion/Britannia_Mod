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

/** Selects the adult blades while keeping the shared intermediate leaf states intact. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class QueenPalmCrownModels extends BakedModelWrapper<BakedModel> {
    private static final List<String> SECTIONS = List.of("core", "wide", "compact");
    private static final ModelProperty<Boolean> ADULT = new ModelProperty<>();
    private final BakedModel adult;

    private QueenPalmCrownModels(BakedModel original, BakedModel adult) {
        super(original);
        this.adult = adult;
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
        var leaf = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "queen_palm_leaf");
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (int index = 0; index < SECTIONS.size(); index++) {
                var replacement = models.get(model(SECTIONS.get(index), facing));
                var key = new ModelResourceLocation(leaf, "facing=" + facing.getName() + ",form=" + (index + 2));
                if (replacement != null) {
                    models.computeIfPresent(key, (location, original) -> new QueenPalmCrownModels(original, replacement));
                }
            }
        }
    }

    private static ModelResourceLocation model(String section, Direction facing) {
        var path = "block/palms/tier1/queen_palm/adult_crown_" + section + "_" + facing.getName();
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, path));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var parts = PalmBlocks.QUEEN;
        var center = state.getValue(FORM) == 2 ? pos : pos.relative(state.getValue(FACING).getOpposite());
        var hub = level.getBlockState(center);
        if (!hub.is(parts.leaf().get()) || hub.getValue(FORM) != 2) return data;
        // Mature Queens have six or seven woody courses between the base and the hub.
        for (int depth = 7; depth <= 8; depth++) {
            var base = level.getBlockState(center.below(depth));
            if (base.is(parts.base().get()) && base.getValue(FORM) == PalmGeometry.ADULT
                    && base.getValue(FACING) == hub.getValue(FACING)) return data.derive().with(ADULT, true).build();
        }
        return data;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        return (data.has(ADULT) ? adult : originalModel).getQuads(state, side, random, data, layer);
    }
}
