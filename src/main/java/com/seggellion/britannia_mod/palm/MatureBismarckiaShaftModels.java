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
import java.util.Locale;
import java.util.Map;

@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class MatureBismarckiaShaftModels extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<BismarckiaShaftBlock.Course> COURSE = new ModelProperty<>();
    private final Map<BismarckiaShaftBlock.Course, BakedModel> adult;

    private MatureBismarckiaShaftModels(BakedModel original, Map<BismarckiaShaftBlock.Course, BakedModel> adult) {
        super(original);
        this.adult = adult;
    }

    private static ModelResourceLocation model(BismarckiaShaftBlock.Course course) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID,
                "block/palms/tier1/bismarckia_palm/adult_shaft_" + course.name().toLowerCase(Locale.ROOT)));
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (var course : BismarckiaShaftBlock.Course.values()) event.register(model(course));
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var adult = new EnumMap<BismarckiaShaftBlock.Course, BakedModel>(BismarckiaShaftBlock.Course.class);
        for (var course : BismarckiaShaftBlock.Course.values()) {
            var model = event.getModels().get(model(course));
            if (model != null) adult.put(course, model);
        }
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            wrap(event.getModels(), adult, "base", facing, 5);
            for (int form : new int[]{0, 1}) wrap(event.getModels(), adult, "stem", facing, form);
        }
    }

    private static void wrap(Map<ModelResourceLocation, BakedModel> models,
                             Map<BismarckiaShaftBlock.Course, BakedModel> adult, String part, Direction facing, int form) {
        var id = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "bismarckia_palm_" + part);
        var key = new ModelResourceLocation(id, "facing=" + facing.getName() + ",form=" + form);
        models.computeIfPresent(key, (location, original) -> new MatureBismarckiaShaftModels(original, adult));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var course = BismarckiaShaftBlock.course(level, pos, state);
        return course == null ? data : data.derive().with(COURSE, course).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var replacement = data.get(COURSE);
        var model = replacement == null ? originalModel : adult.getOrDefault(replacement, originalModel);
        return model.getQuads(state, side, random, data, layer);
    }
}
