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

/** Renders the long retained section from its four existing, independently claimed stem courses. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class SabalRetainedStemModels extends BakedModelWrapper<BakedModel> {
    private static final int COURSES = 4;
    private static final ResourceLocation STEM = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "sabal_palm_stem");
    private static final ModelProperty<BakedModel> SECTION = new ModelProperty<>();
    private final Map<Direction, BakedModel[]> sections;

    private SabalRetainedStemModels(BakedModel original, Map<Direction, BakedModel[]> sections) {
        super(original);
        this.sections = sections;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (int course = 0; course < COURSES; course++) event.register(retainedModel(facing, course));
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        var sections = new EnumMap<Direction, BakedModel[]>(Direction.class);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var courses = new BakedModel[COURSES];
            for (int course = 0; course < COURSES; course++) courses[course] = models.get(retainedModel(facing, course));
            sections.put(facing, courses);
        }
        models.replaceAll((id, model) -> id.id().equals(STEM) && id.variant().contains("form=2")
                ? new SabalRetainedStemModels(model, sections) : model);
    }

    private static ModelResourceLocation retainedModel(Direction facing, int course) {
        var path = "block/palms/tier1/sabal_palm/retained_" + course + "_" + facing.getName();
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, path));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var facing = state.getValue(FACING);
        int below = 0;
        while (below < COURSES && retained(level.getBlockState(pos.below(below + 1)), facing)) below++;
        int above = 0;
        while (below + above < COURSES && retained(level.getBlockState(pos.above(above + 1)), facing)) above++;
        // The short variant and interrupted trunks still use the ordinary course.
        if (below + above != COURSES - 1) return data;
        var section = sections.get(facing)[below];
        return section == null ? data : data.derive().with(SECTION, section).build();
    }

    private static boolean retained(BlockState state, Direction facing) {
        return state.is(PalmBlocks.SABAL.stem().get()) && state.getValue(FORM) == 2 && state.getValue(FACING) == facing;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var section = data.get(SECTION);
        return (section == null ? originalModel : section).getQuads(state, side, random, data, layer);
    }
}
