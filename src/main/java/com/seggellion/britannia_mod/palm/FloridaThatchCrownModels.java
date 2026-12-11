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

/** Selects the adult side fans from the saved crown and trunk without changing planting states. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class FloridaThatchCrownModels extends BakedModelWrapper<BakedModel> {
    private static final String PALM = "florida_thatch_palm";
    private static final int SHORT_WOOD = 4;
    private static final ModelProperty<BakedModel> SHOULDER = new ModelProperty<>();
    private final BakedModel clockwise;
    private final BakedModel counterclockwise;
    private final BakedModel rear;

    private FloridaThatchCrownModels(BakedModel original, BakedModel clockwise, BakedModel counterclockwise,
                                     @Nullable BakedModel rear) {
        super(original);
        this.clockwise = clockwise;
        this.counterclockwise = counterclockwise;
        this.rear = rear;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            event.register(model(3, "counter", facing));
            event.register(model(3, "rear", facing));
            event.register(model(4, "counter", facing));
            event.register(model(4, "clock", facing));
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        var leafId = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, PALM + "_leaf");
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (int form = 3; form <= 4; form++) {
                var clockwise = form == 4 ? models.get(model(form, "clock", facing)) : null;
                var counterclockwise = models.get(model(form, "counter", facing));
                var rear = form == 3 ? models.get(model(form, "rear", facing)) : null;
                var key = new ModelResourceLocation(leafId, "facing=" + facing.getName() + ",form=" + form);
                models.computeIfPresent(key, (id, original) ->
                        new FloridaThatchCrownModels(original, clockwise, counterclockwise, rear));
            }
        }
    }

    private static ModelResourceLocation model(int form, String side, Direction facing) {
        String section = "block/palms/tier1/" + PALM + "/adult_leaf_" + form + "_" + side + "_" + facing.getName();
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, section));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var parts = PalmBlocks.FLORIDA_THATCH;
        Direction side = state.getValue(FACING);
        BlockPos center = pos.relative(side.getOpposite());
        BlockState hub = level.getBlockState(center);
        if (!hub.is(parts.leaf().get()) || (hub.getValue(FORM) != 2 && hub.getValue(FORM) != 5)) return data;
        Direction facing = hub.getValue(FACING);
        BakedModel replacement;
        if (side == facing.getClockWise()) replacement = clockwise;
        else if (side == facing.getCounterClockWise()) replacement = counterclockwise;
        else replacement = side == facing.getOpposite() ? rear : null;
        if (replacement == null) return data;

        var collar = level.getBlockState(center.below());
        if (!collar.is(parts.stem().get()) || collar.getValue(FORM) != 4 || collar.getValue(FACING) != facing) return data;
        var root = level.getBlockState(center.below(SHORT_WOOD + 1));
        if (root.is(parts.stem().get()) && root.getValue(FACING) == facing) {
            root = level.getBlockState(center.below(SHORT_WOOD + 2));
        }
        return root.is(parts.base().get()) && root.getValue(FORM) == PalmGeometry.ADULT && root.getValue(FACING) == facing
                ? data.derive().with(SHOULDER, replacement).build() : data;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var model = data.get(SHOULDER);
        return (model == null ? originalModel : model).getQuads(state, side, random, data, layer);
    }
}

