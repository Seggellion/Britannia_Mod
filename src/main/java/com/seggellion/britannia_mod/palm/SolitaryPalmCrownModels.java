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
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static com.seggellion.britannia_mod.palm.PalmVisualBlock.FACING;
import static com.seggellion.britannia_mod.palm.PalmVisualBlock.FORM;

/** Draws adult solitary crowns at their saved growing point, using the existing leaf claims. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class SolitaryPalmCrownModels extends BakedModelWrapper<BakedModel> {
    private static final List<String> SPECIES = List.of("bismarckia_palm", "spindle_palm");
    private static final ModelProperty<Boolean> HIDE = new ModelProperty<>();
    private static final ModelProperty<BakedModel> CROWN = new ModelProperty<>();
    private final PalmBlocks.Parts parts;
    private final CrownVariants crowns;

    private record CrownVariants(Map<Direction, BakedModel> compact, Map<Direction, BakedModel> wide) {}

    private SolitaryPalmCrownModels(BakedModel original, PalmBlocks.Parts parts, CrownVariants crowns) {
        super(original);
        this.parts = parts;
        this.crowns = crowns;
    }

    private static ModelResourceLocation crownModel(String species, String spread, Direction facing) {
        var path = "block/palms/tier1/" + species + "/mature_" + spread + "_" + facing.getName();
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, path));
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (String species : SPECIES) {
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                event.register(crownModel(species, "compact", facing));
                event.register(crownModel(species, "wide", facing));
            }
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        wrapSpecies(event.getModels(), SPECIES.getFirst(), PalmBlocks.BISMARCKIA);
        wrapSpecies(event.getModels(), SPECIES.getLast(), PalmBlocks.SPINDLE);
    }

    private static void wrapSpecies(Map<ModelResourceLocation, BakedModel> models, String species, PalmBlocks.Parts parts) {
        var compact = new EnumMap<Direction, BakedModel>(Direction.class);
        var wide = new EnumMap<Direction, BakedModel>(Direction.class);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            compact.put(facing, models.get(crownModel(species, "compact", facing)));
            wide.put(facing, models.get(crownModel(species, "wide", facing)));
        }
        var variants = new CrownVariants(compact, wide);
        var leafId = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, species + "_leaf");
        models.replaceAll((id, model) -> id.id().equals(leafId)
                ? new SolitaryPalmCrownModels(model, parts, variants) : model);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        int form = state.getValue(FORM);
        if (form < 2) return data;
        Direction facing = state.getValue(FACING);
        BlockPos center = switch (form) {
            case 3 -> pos.relative(facing.getOpposite());
            case 4 -> pos.relative(facing.getOpposite(), 2);
            case 5 -> pos.above().relative(facing.getOpposite());
            default -> pos;
        };
        var centerState = level.getBlockState(center);
        if (!isLeaf(centerState, 2) || !level.getBlockState(center.below()).is(parts.stem().get())) return data;
        int terminals = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            var terminal = level.getBlockState(center.relative(side, 2));
            if (isLeaf(terminal, 4) && terminal.getValue(FACING) == side) terminals++;
        }
        if (terminals == 0) return data;

        // Two or four terminals identify saved mature spread. Render the whole
        // crown from one growing point and keep the old states for growth and ownership.
        var spread = terminals < 3 ? crowns.compact() : crowns.wide();
        var crown = spread.get(centerState.getValue(FACING));
        if (crown == null) return data;
        return form == 2 ? data.derive().with(CROWN, crown).build() : data.derive().with(HIDE, true).build();
    }

    private boolean isLeaf(BlockState state, int form) {
        return state.is(parts.leaf().get()) && state.getValue(FORM) == form;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        if (data.has(HIDE)) return List.of();
        var model = data.get(CROWN);
        return (model == null ? originalModel : model).getQuads(state, side, random, data, layer);
    }
}
