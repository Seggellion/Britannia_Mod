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

/** Builds the adult crown and basal foliage on the existing Lady Palm cane sockets. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class LadyCrownModels extends BakedModelWrapper<BakedModel> {
    private static final String PALM = "lady_palm";
    private static final int COLLAR = 5;
    private static final ModelProperty<BakedModel> CROWN = new ModelProperty<>();
    private static final List<String> POSES = List.of("leaf_leader", "leaf_peripheral", "leaf_clock",
            "leaf_counter", "understory_root", "understory_socket", "cane_lower", "cane_tip");

    private final BakedModel leader;
    private final BakedModel peripheral;
    private final BakedModel clock;
    private final BakedModel counter;

    private LadyCrownModels(BakedModel original, BakedModel leader, BakedModel peripheral,
                            BakedModel clock, BakedModel counter) {
        super(original);
        this.leader = leader;
        this.peripheral = peripheral;
        this.clock = clock;
        this.counter = counter;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (String pose : POSES) event.register(model(pose, facing));
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var leader = models.get(model("leaf_leader", facing));
            var peripheral = models.get(model("leaf_peripheral", facing));
            var clock = models.get(model("leaf_clock", facing));
            var counter = models.get(model("leaf_counter", facing));
            if (leader != null && peripheral != null && clock != null && counter != null) {
                models.computeIfPresent(stateModel("leaf", facing, 2), (id, original) ->
                        new LadyCrownModels(original, leader, peripheral, clock, counter));
            }
            wrapCane(models, facing, "base", PalmGeometry.ADULT, "understory_root");
            wrapCane(models, facing, "stem", COLLAR, "understory_socket");
            wrapCane(models, facing, "stem", 0, "cane_lower");
            wrapCane(models, facing, "stem", 1, "cane_tip");
        }
    }

    private static void wrapCane(java.util.Map<ModelResourceLocation, BakedModel> models, Direction facing,
                                 String role, int form, String pose) {
        var model = models.get(model(pose, facing));
        if (model != null) {
            models.computeIfPresent(stateModel(role, facing, form), (id, original) ->
                    new LadyCrownModels(original, model, model, model, model));
        }
    }

    private static ModelResourceLocation model(String pose, Direction facing) {
        var path = "block/palms/tier1/" + PALM + "/adult_" + pose + "_" + facing.getName();
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, path));
    }

    private static ModelResourceLocation stateModel(String role, Direction facing, int form) {
        return new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, PALM + "_" + role),
                "facing=" + facing.getName() + ",form=" + form);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var facing = state.getValue(FACING);
        if (isAdultBase(state)) return data.derive().with(CROWN, leader).build();
        if (state.is(PalmBlocks.LADY.stem().get())) {
            var socket = findSocket(level, pos, facing);
            if (socket == null) return data;
            var foot = level.getBlockState(socket);
            boolean adult = isAdultBase(foot) && foot.getValue(FACING) == facing;
            if (!adult && isCollar(foot, facing)) adult = sidePose(level, socket, facing, 0) != null;
            return adult ? data.derive().with(CROWN, leader).build() : data;
        }
        var socket = findSocket(level, pos.below(), facing);
        if (socket == null) return data;
        var part = level.getBlockState(socket);
        int depth = pos.getY() - socket.getY();
        if (depth >= 3 && isAdultBase(part) && part.getValue(FACING) == facing) {
            return data.derive().with(CROWN, leader).build();
        }
        if (depth < 2 || depth > 3 || !isCollar(part, facing)) return data;
        var selected = sidePose(level, socket, facing, depth);
        return selected == null ? data : data.derive().with(CROWN, selected).build();
    }

    @Nullable
    private static BlockPos findSocket(BlockAndTintGetter level, BlockPos pos, Direction facing) {
        // The tallest seeded Lady cane has three woody courses above its socket.
        for (int depth = 0; depth <= 3; depth++) {
            var cursor = pos.below(depth);
            var part = level.getBlockState(cursor);
            if (part.is(PalmBlocks.LADY.stem().get()) && part.getValue(FACING) == facing
                    && (part.getValue(FORM) == 0 || part.getValue(FORM) == 1)) continue;
            return cursor;
        }
        return null;
    }

    private BakedModel sidePose(BlockAndTintGetter level, BlockPos socket, Direction facing, int depth) {
        var inward = socket.relative(facing.getOpposite());
        var base = level.getBlockState(inward);
        if (isAdultBase(base) && base.getValue(FACING) != facing) return peripheral;
        if (depth != 2 && depth != 0) return null;

        // The shortest diagonal shoot sits one forward and one sideways from its adult base.
        for (Direction side : List.of(facing.getClockWise(), facing.getCounterClockWise())) {
            if (!isCollar(base, side)) continue;
            var root = level.getBlockState(inward.relative(side.getOpposite()));
            if (isAdultBase(root) && root.getValue(FACING) == facing) {
                return side == facing.getClockWise() ? clock : counter;
            }
        }
        return null;
    }

    private static boolean isAdultBase(BlockState state) {
        return state.is(PalmBlocks.LADY.base().get()) && state.getValue(FORM) == PalmGeometry.ADULT;
    }

    private static boolean isCollar(BlockState state, Direction facing) {
        return state.is(PalmBlocks.LADY.stem().get()) && state.getValue(FORM) == COLLAR
                && state.getValue(FACING) == facing;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var selected = data.get(CROWN);
        return (selected == null ? originalModel : selected).getQuads(state, side, random, data, layer);
    }
}
