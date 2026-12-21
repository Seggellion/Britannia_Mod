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

/** Selects the adult Needle leaves on the root and attached low shoots. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class MatureNeedleCrownModels extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<BakedModel> ADULT = new ModelProperty<>();
    private static final List<Integer> SECTIONS = List.of(1, 2, 3);
    private final BakedModel adult;

    private MatureNeedleCrownModels(BakedModel original, BakedModel adult) {
        super(original);
        this.adult = adult;
    }

    private static ModelResourceLocation model(int form, Direction facing) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID,
                "block/palms/tier1/needle_palm/adult_leaf_" + form + "_" + facing.getName()));
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (Direction facing : Direction.Plane.HORIZONTAL)
            for (int form : SECTIONS) event.register(model(form, facing));
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        var leaf = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "needle_palm_leaf");
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (int form : SECTIONS) {
                var replacement = models.get(model(form, facing));
                var key = new ModelResourceLocation(leaf, "facing=" + facing.getName() + ",form=" + form);
                if (replacement != null)
                    models.computeIfPresent(key, (location, original) -> new MatureNeedleCrownModels(original, replacement));
            }
        }
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        return hasAdultRoot(level, pos, state) ? data.derive().with(ADULT, adult).build() : data;
    }

    private static boolean hasAdultRoot(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        var parts = PalmBlocks.NEEDLE;
        var base = parts.base().get();
        var stem = parts.stem().get();
        var heading = state.getValue(FACING);
        int form = state.getValue(FORM);
        var support = pos.below();
        var under = level.getBlockState(support);
        if (form == 2)
            return under.is(base) && under.getValue(FORM) == PalmGeometry.ADULT && under.getValue(FACING) == heading;
        if (!under.is(stem) || under.getValue(FACING) != heading || under.getValue(FORM) != 5)
            return false;
        var root = level.getBlockState(support.relative(heading.getOpposite()));
        return root.is(base) && root.getValue(FORM) == PalmGeometry.ADULT;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var selected = data.get(ADULT);
        return (selected == null ? originalModel : selected).getQuads(state, side, random, data, layer);
    }
}
