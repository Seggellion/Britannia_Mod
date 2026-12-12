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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;

@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class SpindleShaftModels extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<BakedModel> REPLACEMENT = new ModelProperty<>();
    private static final List<String> ASSETS = Stream.concat(Stream.of("green"),
            IntStream.rangeClosed(5, 7).boxed().flatMap(count -> IntStream.range(0, count)
                    .mapToObj(course -> count + "_" + course))).toList();
    private final Map<String, BakedModel> courses;

    private SpindleShaftModels(BakedModel original, Map<String, BakedModel> courses) {
        super(original);
        this.courses = courses;
    }

    private static ModelResourceLocation model(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID,
                "block/palms/tier1/spindle_palm/adult_shaft_" + name));
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (String name : ASSETS) event.register(model(name));
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        var replacement = new HashMap<String, BakedModel>();
        for (String name : ASSETS) {
            var baked = models.get(model(name));
            if (baked != null) replacement.put(name, baked);
        }
        var base = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "spindle_palm_base");
        var stem = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "spindle_palm_stem");
        models.replaceAll((id, baked) -> id.id().equals(stem)
                || (id.id().equals(base) && id.variant().endsWith("form=5"))
                ? new SpindleShaftModels(baked, replacement) : baked);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var section = SpindleShaftBlock.section(level, pos, state);
        var model = section == null ? null : courses.get(section.asset());
        return model == null ? data : data.derive().with(REPLACEMENT, model).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var model = data.get(REPLACEMENT);
        return (model == null ? originalModel : model).getQuads(state, side, random, data, layer);
    }
}
