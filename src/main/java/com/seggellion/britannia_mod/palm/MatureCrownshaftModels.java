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

/** Selects adult crown art from the existing planting blocks. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class MatureCrownshaftModels extends BakedModelWrapper<BakedModel> {
    private static final List<PalmSpecies> SPECIES = List.of(
            PalmSpecies.ROYAL, PalmSpecies.MONTGOMERY, PalmSpecies.ADONIDIA, PalmSpecies.SOLITAIRE);
    private static final int CENTER_FORM = 2;
    private static final ModelProperty<BakedModel> SECTION = new ModelProperty<>();
    private final PalmBlocks.Parts parts;
    private final int shortCrownHeight;
    private final BakedModel along;
    private final BakedModel across;

    private MatureCrownshaftModels(BakedModel original, PalmSpecies species, BakedModel along, BakedModel across) {
        super(original);
        this.parts = PalmBlocks.parts(species);
        this.shortCrownHeight = PalmB5Geometry.minimumCourses(species) + 2;
        this.along = along;
        this.across = across;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (var species : SPECIES) {
            for (var facing : Direction.Plane.HORIZONTAL) {
                for (int form = CENTER_FORM; form <= 4; form++) {
                    event.register(model(species, facing, form, false));
                    if (form != CENTER_FORM) event.register(model(species, facing, form, true));
                }
            }
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (var species : SPECIES) {
            var block = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, species.getSerializedName() + "_leaf");
            for (var facing : Direction.Plane.HORIZONTAL) {
                for (int form = CENTER_FORM; form <= 4; form++) {
                    var state = new ModelResourceLocation(block, "facing=" + facing.getName() + ",form=" + form);
                    var along = models.get(model(species, facing, form, false));
                    var across = form == CENTER_FORM ? along : models.get(model(species, facing, form, true));
                    if (along != null && across != null) {
                        models.computeIfPresent(state, (id, original) -> new MatureCrownshaftModels(original, species, along, across));
                    }
                }
            }
        }
    }

    private static ModelResourceLocation model(PalmSpecies species, Direction facing, int form, boolean across) {
        var section = "mature_leaf_" + form + (across ? "_across" : "");
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID,
                "block/palms/tier1/" + species.getSerializedName() + "/" + section + "_" + facing.getName()));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var direction = state.getValue(FACING);
        var center = state.getValue(FORM) == CENTER_FORM ? pos : pos.relative(direction.getOpposite());
        var crown = level.getBlockState(center);
        if (!crown.is(parts.leaf().get()) || crown.getValue(FORM) != CENTER_FORM) return data;
        var facing = crown.getValue(FACING);
        var shaft = level.getBlockState(center.below());
        if (!shaft.is(parts.stem().get()) || shaft.getValue(FORM) != 5 || shaft.getValue(FACING) != facing) return data;

        var base = level.getBlockState(center.below(shortCrownHeight));
        if (base.is(parts.stem().get()) && base.getValue(FACING) == facing) {
            base = level.getBlockState(center.below(shortCrownHeight + 1));
        }
        if (!base.is(parts.base().get()) || base.getValue(FORM) != PalmGeometry.ADULT
                || base.getValue(FACING) != facing) return data;

        return data.derive().with(SECTION, direction.getAxis() == facing.getAxis() ? along : across).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var section = data.get(SECTION);
        return (section == null ? originalModel : section).getQuads(state, side, random, data, layer);
    }
}
