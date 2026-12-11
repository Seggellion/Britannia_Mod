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

/** Uses the existing adult planting states to select the mature fans and fibrous collar. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class WindmillCrownModels extends BakedModelWrapper<BakedModel> {
    private static final String PALM = "windmill_palm";
    private static final ModelProperty<BakedModel> CROWN = new ModelProperty<>();
    private final BakedModel mature;
    private final BakedModel rear;
    private final boolean outer;

    private WindmillCrownModels(BakedModel original, BakedModel mature, @Nullable BakedModel rear, boolean outer) {
        super(original);
        this.mature = mature;
        this.rear = rear;
        this.outer = outer;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (int form = 2; form <= 5; form++) {
                event.register(model(Integer.toString(form), facing));
            }
            event.register(model("rear", facing));
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        var leafId = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, PALM + "_leaf");
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (int form = 2; form <= 5; form++) {
                var mature = models.get(model(Integer.toString(form), facing));
                if (mature == null) continue;
                boolean outer = form == 3 || form == 4;
                var rear = form == 3 ? models.get(model("rear", facing)) : null;
                var key = new ModelResourceLocation(leafId, "facing=" + facing.getName() + ",form=" + form);
                models.computeIfPresent(key, (id, original) -> new WindmillCrownModels(original, mature, rear, outer));
            }
        }
    }

    private static ModelResourceLocation model(String section, Direction facing) {
        var path = "block/palms/tier1/" + PALM + "/adult_leaf_" + section + "_" + facing.getName();
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, path));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var parts = PalmBlocks.WINDMILL;
        Direction side = state.getValue(FACING);
        BlockPos center = outer ? pos.relative(side.getOpposite()) : pos;
        BlockState hub = level.getBlockState(center);
        if (!hub.is(parts.leaf().get()) || (hub.getValue(FORM) != 2 && hub.getValue(FORM) != 5)) return data;
        Direction facing = hub.getValue(FACING);
        BlockState collar = level.getBlockState(center.below());
        if (!collar.is(parts.stem().get()) || collar.getValue(FACING) != facing || collar.getValue(FORM) != 4) return data;

        // Windmill adults have four to six woody courses under the leaf hub.
        for (int depth = 2; depth <= 7; depth++) {
            BlockState part = level.getBlockState(center.below(depth));
            if (part.is(parts.stem().get()) && part.getValue(FACING) == facing) continue;
            if (depth < 5 || !part.is(parts.base().get()) || part.getValue(FORM) != PalmGeometry.ADULT
                    || part.getValue(FACING) != facing) return data;
            var selected = rear != null && side == facing.getOpposite() ? rear : mature;
            return data.derive().with(CROWN, selected).build();
        }
        return data;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var replacement = data.get(CROWN);
        return (replacement == null ? originalModel : replacement).getQuads(state, side, random, data, layer);
    }
}
