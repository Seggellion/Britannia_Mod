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

/** Selects the adult leaves on the existing roots, runner tips and attached branch tips. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class MatureSawCrownModels extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<BakedModel> ADULT = new ModelProperty<>();
    private static final List<Integer> SECTIONS = List.of(2, 3, 4);
    private final BakedModel adult;

    private MatureSawCrownModels(BakedModel original, BakedModel adult) {
        super(original);
        this.adult = adult;
    }

    private static ModelResourceLocation model(int form, Direction facing) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID,
                "block/palms/tier1/saw_palmetto/adult_leaf_" + form + "_" + facing.getName()));
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (Direction facing : Direction.Plane.HORIZONTAL)
            for (int form : SECTIONS) event.register(model(form, facing));
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        var leaf = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "saw_palmetto_leaf");
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (int form : SECTIONS) {
                var replacement = models.get(model(form, facing));
                var key = new ModelResourceLocation(leaf, "facing=" + facing.getName() + ",form=" + form);
                if (replacement != null)
                    models.computeIfPresent(key, (location, original) -> new MatureSawCrownModels(original, replacement));
            }
        }
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return hasAdultRoot(level, pos, state) ? data.derive().with(ADULT, adult).build() : data;
    }

    private static boolean hasAdultRoot(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        var parts = PalmBlocks.SAW_PALMETTO;
        var base = parts.base().get();
        var stem = parts.stem().get();
        var heading = state.getValue(FACING);
        int form = state.getValue(FORM);
        var support = pos.below();
        var under = level.getBlockState(support);
        if (form == 2)
            return under.is(base) && under.getValue(FORM) == PalmGeometry.ADULT && under.getValue(FACING) == heading;
        if (!under.is(stem) || under.getValue(FACING) != heading || under.getValue(FORM) != form)
            return false;
        if (form == 4) {
            support = support.relative(heading.getOpposite());
            var parent = level.getBlockState(support);
            if (!parent.is(stem) || (parent.getValue(FORM) != 1 && parent.getValue(FORM) != 2))
                return false;
            var runnerHeading = parent.getValue(FACING);
            var branchHeading = parent.getValue(FORM) == 1 ? runnerHeading.getClockWise() : runnerHeading.getCounterClockWise();
            if (branchHeading != heading) return false;
            heading = runnerHeading;
        }
        // Mature runner length is two or three blocks. The juvenile can have
        // the same leaf state on its current tip, so the shared base decides.
        for (int i = 1; i <= 3; i++) {
            var previous = level.getBlockState(support.relative(heading.getOpposite(), i));
            if (previous.is(base))
                return previous.getValue(FORM) == PalmGeometry.ADULT && previous.getValue(FACING) == heading;
            if (!previous.is(stem) || previous.getValue(FACING) != heading) return false;
        }
        return false;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var selected = data.get(ADULT);
        return (selected == null ? originalModel : selected).getQuads(state, side, random, data, layer);
    }
}
