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

/** Selects the adult blades while keeping the shared intermediate leaf states intact. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class MaturePinnateCrownModels extends BakedModelWrapper<BakedModel> {
    private static final List<String> SECTIONS = List.of("core", "wide", "compact");
    private static final List<String> FISHTAIL_VARIANTS = List.of("shoot_core", "shoot_compact", "asymmetric");
    private static final List<CrownStyle> STYLES = List.of(
            new CrownStyle(PalmSpecies.QUEEN, 7), new CrownStyle(PalmSpecies.FOXTAIL, 6),
            new CrownStyle(PalmSpecies.FISHTAIL, 5));
    private static final ModelProperty<BakedModel> ADULT = new ModelProperty<>();
    private final BakedModel adult;
    private final BakedModel shoot;
    private final BakedModel asymmetric;
    private final CrownStyle style;

    private record CrownStyle(PalmSpecies species, int shortTrunkDepth) {}

    private MaturePinnateCrownModels(BakedModel original, BakedModel adult, CrownStyle style,
                                     @Nullable BakedModel shoot, @Nullable BakedModel asymmetric) {
        super(original);
        this.adult = adult;
        this.style = style;
        this.shoot = shoot;
        this.asymmetric = asymmetric;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (CrownStyle style : STYLES) {
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                for (String section : SECTIONS) event.register(model(style, section, facing));
                if (style.species() == PalmSpecies.FISHTAIL) {
                    for (String section : FISHTAIL_VARIANTS) event.register(model(style, section, facing));
                }
            }
        }
    }

    @SubscribeEvent
    public static void wrap(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (CrownStyle style : STYLES) {
            var leaf = ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, style.species().getSerializedName() + "_leaf");
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                for (int index = 0; index < SECTIONS.size(); index++) {
                    var replacement = models.get(model(style, SECTIONS.get(index), facing));
                    var key = new ModelResourceLocation(leaf, "facing=" + facing.getName() + ",form=" + (index + 2));
                    if (replacement != null) {
                        boolean fishtail = style.species() == PalmSpecies.FISHTAIL;
                        var shoot = fishtail ? models.get(model(style, index == 0 ? "shoot_core" : "shoot_compact", facing)) : null;
                        var asymmetric = fishtail && index != 0 ? models.get(model(style, "asymmetric", facing)) : null;
                        models.computeIfPresent(key, (location, original) ->
                                new MaturePinnateCrownModels(original, replacement, style, shoot, asymmetric));
                    }
                }
            }
        }
    }

    private static ModelResourceLocation model(CrownStyle style, String section, Direction facing) {
        var path = "block/palms/tier1/" + style.species().getSerializedName() + "/adult_crown_" + section + "_" + facing.getName();
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, path));
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        boolean core = state.getValue(FORM) == 2;
        var facing = state.getValue(FACING);
        var center = core ? pos : pos.relative(facing.getOpposite());
        var hub = level.getBlockState(center);
        if (!hub.is(PalmBlocks.parts(style.species()).leaf().get()) || hub.getValue(FORM) != 2) return data;
        var heading = hub.getValue(FACING);
        if (style.species() != PalmSpecies.FISHTAIL) {
            return adultSolitary(level, center, heading) ? data.derive().with(ADULT, adult).build() : data;
        }
        var base = adultFishtailBase(level, center, heading);
        if (base == null) return data;
        boolean shorterShoot = base.getX() != center.getX() || base.getZ() != center.getZ();
        var selected = shorterShoot ? shoot : facing == heading.getClockWise() ? asymmetric : null;
        return data.derive().with(ADULT, selected == null ? adult : selected).build();
    }

    private boolean adultSolitary(BlockAndTintGetter level, BlockPos center, Direction heading) {
        var baseBlock = PalmBlocks.parts(style.species()).base().get();
        for (int depth = style.shortTrunkDepth(); depth <= style.shortTrunkDepth() + 1; depth++) {
            var base = level.getBlockState(center.below(depth));
            if (base.is(baseBlock) && base.getValue(FORM) == PalmGeometry.ADULT
                    && base.getValue(FACING) == heading) return true;
        }
        return false;
    }

    @Nullable
    private static BlockPos adultFishtailBase(BlockAndTintGetter level, BlockPos center, Direction heading) {
        var parts = PalmBlocks.FISHTAIL;
        var baseBlock = parts.base().get();
        var stemBlock = parts.stem().get();
        for (int depth = 1; depth <= 6; depth++) {
            var coursePos = center.below(depth);
            var course = level.getBlockState(coursePos);
            if (course.is(baseBlock)) {
                return course.getValue(FORM) == PalmGeometry.ADULT && course.getValue(FACING) == heading ? coursePos : null;
            }
            if (!course.is(stemBlock) || course.getValue(FACING) != heading) return null;
            if (course.getValue(FORM) == 5) {
                // The shoot's facing points away from the shared planting base.
                var parent = coursePos.relative(heading.getOpposite());
                var base = level.getBlockState(parent);
                return base.is(baseBlock) && base.getValue(FORM) == PalmGeometry.ADULT ? parent : null;
            }
        }
        return null;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
                                   ModelData data, @Nullable RenderType layer) {
        var selected = data.get(ADULT);
        return (selected == null ? originalModel : selected).getQuads(state, side, random, data, layer);
    }
}
