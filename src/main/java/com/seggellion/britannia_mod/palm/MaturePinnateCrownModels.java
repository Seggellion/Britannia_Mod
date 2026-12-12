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
public final class MaturePinnateCrownModels extends BakedModelWrapper<BakedModel> {
    private static final List<String> SECTIONS = List.of("core", "wide", "compact");
    private static final List<CrownStyle> STYLES = List.of(
            new CrownStyle(PalmSpecies.QUEEN, 7), new CrownStyle(PalmSpecies.FOXTAIL, 6));
    private static final ModelProperty<Boolean> ADULT = new ModelProperty<>();
    private final BakedModel adult;
    private final CrownStyle style;

    private record CrownStyle(PalmSpecies species, int shortTrunkDepth) {}

    private MaturePinnateCrownModels(BakedModel original, BakedModel adult, CrownStyle style) {
        super(original);
        this.adult = adult;
        this.style = style;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (CrownStyle style : STYLES) {
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                for (String section : SECTIONS) event.register(model(style, section, facing));
            }
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (CrownStyle style : STYLES) {
            var leaf = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, style.species().getSerializedName() + "_leaf");
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                for (int index = 0; index < SECTIONS.size(); index++) {
                    var replacement = models.get(model(style, SECTIONS.get(index), facing));
                    var key = new ModelResourceLocation(leaf, "facing=" + facing.getName() + ",form=" + (index + 2));
                    if (replacement != null) {
                        models.computeIfPresent(key, (location, original) -> new MaturePinnateCrownModels(original, replacement, style));
                    }
                }
            }
        }
    }

    private static ModelResourceLocation model(CrownStyle style, String section, Direction facing) {
        var path = "block/palms/tier1/" + style.species().getSerializedName() + "/adult_crown_" + section + "_" + facing.getName();
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, path));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var parts = PalmBlocks.parts(style.species());
        var center = state.getValue(FORM) == 2 ? pos : pos.relative(state.getValue(FACING).getOpposite());
        var hub = level.getBlockState(center);
        if (!hub.is(parts.leaf().get()) || hub.getValue(FORM) != 2) return data;
        for (int depth = style.shortTrunkDepth(); depth <= style.shortTrunkDepth() + 1; depth++) {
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
