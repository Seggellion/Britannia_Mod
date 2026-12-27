package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.BritanniaMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static com.seggellion.britannia_mod.palm.PalmVisualBlock.FACING;
import static com.seggellion.britannia_mod.palm.PalmVisualBlock.FORM;

@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class MatureDwarfFanModels extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<BakedModel> ADULT = new ModelProperty<>();
    // Section builders query the same roots from worker threads.
    private static final Set<BlockPos> matureRoots = ConcurrentHashMap.newKeySet();
    private final BakedModel adult;

    private MatureDwarfFanModels(BakedModel original, BakedModel adult) {
        super(original);
        this.adult = adult;
    }

    private static ModelResourceLocation model(int habit, int form, Direction facing) {
        var color = form % 2 == 0 ? "a" : "b";
        var path = "block/palms/crown_corrections/adult_fan_" + habit + "_" + form / 2
                + "_" + color + "_" + facing.getName();
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, path));
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (int habit = 1; habit <= 3; habit++)
            for (int form = 0; form <= 5; form++)
                for (Direction facing : Direction.Plane.HORIZONTAL) event.register(model(habit, form, facing));
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        var leaf = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "dwarf_palmetto_fan");
        for (int habit = 1; habit <= 3; habit++) {
            for (int form = 0; form <= 5; form++) {
                for (Direction facing : Direction.Plane.HORIZONTAL) {
                    var model = models.get(model(habit, form, facing));
                    if (model == null) continue;
                    var key = new ModelResourceLocation(leaf, "facing=" + facing.getName()
                            + ",folded=2,form=" + form + ",outline=" + habit);
                    models.computeIfPresent(key, (id, original) -> new MatureDwarfFanModels(original, model));
                }
            }
        }
    }

    static void update(DwarfCrownPayload message) {
        var root = message.root();
        boolean changed = message.mature() ? matureRoots.add(root) : matureRoots.remove(root);
        var level = Minecraft.getInstance().level;
        if (changed && level != null) {
            // A crown may cross a section boundary, and the last growth step can leave every block unchanged.
            level.setSectionDirtyWithNeighbors(SectionPos.blockToSectionCoord(root.getX()),
                    SectionPos.blockToSectionCoord(root.getY()), SectionPos.blockToSectionCoord(root.getZ()));
        }
    }

    @EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT)
    static final class Cleanup {
        @SubscribeEvent
        public static void unloadChunk(ChunkEvent.Unload event) {
            if (event.getLevel() instanceof ClientLevel) {
                var chunk = event.getChunk().getPos();
                matureRoots.removeIf(root -> chunk.equals(new ChunkPos(root)));
            }
        }

        @SubscribeEvent
        public static void unloadLevel(LevelEvent.Unload event) {
            if (event.getLevel() instanceof ClientLevel) matureRoots.clear();
        }
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var root = pos.below();
        if (state.getValue(FORM) < 4) {
            var inward = state.getValue(FACING).getOpposite();
            root = pos.relative(inward);
            if (level.getBlockState(root).is(PalmBlocks.PALMETTO_FAN.get())) root = root.relative(inward);
        }
        if (!matureRoots.contains(root) || !level.getBlockState(root).is(PalmBlocks.PALMETTO_BASE.get())) return data;
        return data.derive().with(ADULT, adult).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var selected = data.get(ADULT);
        return (selected == null ? originalModel : selected).getQuads(state, side, random, data, layer);
    }
}
