package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.block.FarmingBlock;
import com.seggellion.britannia_mod.block.entity.FarmingBlockEntity;
import com.seggellion.britannia_mod.farming.FarmingClimateResolver;
import com.seggellion.britannia_mod.util.HouseUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

final class PalmSites {
    private PalmSites() {}

    static boolean substrate(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(Blocks.CLAY)
                || state.is(Blocks.FARMLAND) || state.getBlock() instanceof FarmingBlock;
    }

    static boolean canGrowAt(ServerLevel level, BlockPos pos, UUID planter) {
        var house = HouseUtil.enclosingStructure(level, pos);
        return house == null || planter.equals(house.getOwnerUuid());
    }

    static String stall(ServerLevel level, PalmWorld.Planting tree) {
        BlockPos soilPos = tree.root.below();
        BlockState soil = level.getBlockState(soilPos);
        if (tree.species.tier1()) return expansionStall(level, tree, soilPos, soil);
        boolean sand = soil.is(BlockTags.SAND);
        boolean coconut = tree.species == PalmSpecies.COCONUT;
        if (!substrate(soil) || (coconut && soil.is(Blocks.CLAY)) || (!coconut && sand)) {
            return coconut ? "This Coconut Palm needs drained sand or loam." : "This Dwarf Palmetto needs moist loam or clay.";
        }
        if (!tree.species.allows(FarmingClimateResolver.resolve(level, soilPos))) {
            return "This region's climate is unsuitable for the planting.";
        }
        if (level.getBrightness(LightLayer.SKY, tree.root) < (coconut ? 8 : 4)) return "The planting needs more sky light.";
        if (!canGrowAt(level, soilPos, tree.planter)) return "The growing site is protected.";
        if (level.getBlockEntity(soilPos) instanceof FarmingBlockEntity plot) {
            return plot.getHydration() > 0 ? "" : "Water the soil to resume growth.";
        }
        boolean ambientSand = coconut && sand && level.getBiome(soilPos).value().hasPrecipitation();
        return ambientSand || level.isRainingAt(tree.root) || nearWater(level, soilPos)
                ? "" : "The planting needs moisture.";
    }

    private static String expansionStall(ServerLevel level, PalmWorld.Planting tree, BlockPos soilPos, BlockState soil) {
        if (tree.species.batch2()) return batch2Stall(level, tree, soilPos, soil);
        if (tree.species.batch3()) return batch3Stall(level, tree, soilPos, soil);
        if (tree.species.batch4()) return batch4Stall(level, tree, soilPos, soil);
        if (tree.species.batch5()) return batch5Stall(level, tree, soilPos, soil);
        if (tree.species.batch6()) return batch6Stall(level, tree, soilPos, soil);
        if (!substrate(soil) || soil.is(Blocks.CLAY) || !level.getFluidState(soilPos).isEmpty()) {
            return "This palm needs drained sand or loam.";
        }
        if (!tree.species.allows(FarmingClimateResolver.resolve(level, soilPos))) {
            return "This region's climate is unsuitable for the planting.";
        }
        int sky = switch (tree.species) {
            case ARECA -> 7;
            case BISMARCKIA -> 12;
            default -> 10;
        };
        if (level.getBrightness(LightLayer.SKY, tree.root) < sky) return "The planting needs more sky light.";
        if (!canGrowAt(level, soilPos, tree.planter)) return "The growing site is protected.";
        if (tree.species == PalmSpecies.BISMARCKIA && tree.form >= 2) return "";
        boolean moist = level.getBlockEntity(soilPos) instanceof FarmingBlockEntity plot
                ? plot.getHydration() > 0 : level.isRainingAt(tree.root) || nearWater(level, soilPos);
        return moist ? "" : "The planting needs moisture.";
    }

    private static String batch2Stall(ServerLevel level, PalmWorld.Planting tree, BlockPos soilPos, BlockState soil) {
        boolean sand = soil.is(BlockTags.SAND);
        boolean clay = soil.is(Blocks.CLAY);
        boolean suitable = substrate(soil) && level.getFluidState(soilPos).isEmpty() && switch (tree.species) {
            case NEEDLE -> !sand;
            case SAW_PALMETTO, MEDITERRANEAN_FAN -> !clay;
            case LADY -> !sand && !clay;
            case PAUROTIS -> true;
            default -> throw new IllegalArgumentException("No B2 site for " + tree.species);
        };
        if (!suitable) return "This palm needs a suitable, exposed planting surface.";
        if (!tree.species.allows(FarmingClimateResolver.resolve(level, soilPos))) {
            return "This region's climate is unsuitable for the planting.";
        }
        int sky = switch (tree.species) {
            case NEEDLE, LADY -> 4;
            case PAUROTIS -> 8;
            case SAW_PALMETTO -> 10;
            default -> 12;
        };
        if (level.getBrightness(LightLayer.SKY, tree.root) < sky) return "The planting needs more sky light.";
        if (!canGrowAt(level, soilPos, tree.planter)) return "The growing site is protected.";
        if (tree.form >= 2 && (tree.species == PalmSpecies.MEDITERRANEAN_FAN || tree.species == PalmSpecies.SAW_PALMETTO)) {
            return "";
        }
        boolean moist = level.getBlockEntity(soilPos) instanceof FarmingBlockEntity plot
                ? plot.getHydration() > 0 : nearWater(level, soilPos)
                || (tree.species != PalmSpecies.PAUROTIS && level.isRainingAt(tree.root));
        return moist ? "" : tree.species == PalmSpecies.PAUROTIS
                ? "This Paurotis Palm needs nearby water or a hydrated plot." : "The planting needs moisture.";
    }

    private static String batch3Stall(ServerLevel level, PalmWorld.Planting tree, BlockPos soilPos, BlockState soil) {
        var species = tree.species;
        boolean oasis = species == PalmSpecies.MEXICAN_FAN || species == PalmSpecies.CALIFORNIA_FAN;
        boolean drained = !soil.is(Blocks.CLAY) || species == PalmSpecies.SABAL;
        if (!substrate(soil) || !drained || !level.getFluidState(soilPos).isEmpty()) {
            return "This palm needs a suitable, exposed planting surface.";
        }
        if (!species.allows(FarmingClimateResolver.resolve(level, soilPos))) {
            return "This region's climate is unsuitable for the planting.";
        }
        int sky = switch (species) {
            case MEXICAN_FAN, CALIFORNIA_FAN -> 12;
            case FLORIDA_THATCH, SABAL -> 9;
            default -> 7;
        };
        if (level.getBrightness(LightLayer.SKY, tree.root) < sky) return "The planting needs more sky light.";
        if (!canGrowAt(level, soilPos, tree.planter)) return "The growing site is protected.";
        boolean moist = level.getBlockEntity(soilPos) instanceof FarmingBlockEntity plot
                ? plot.getHydration() > 0 : nearWater(level, soilPos) || (!oasis && level.isRainingAt(tree.root));
        if (moist || (tree.form >= 2 && (species == PalmSpecies.FLORIDA_THATCH || species == PalmSpecies.CHINESE_FAN))) return "";
        return oasis ? "This palm needs nearby water or a hydrated plot." : "The planting needs moisture.";
    }

    private static String batch4Stall(ServerLevel level, PalmWorld.Planting tree, BlockPos soilPos, BlockState soil) {
        var species = tree.species;
        if (!substrate(soil) || soil.is(Blocks.CLAY) || !level.getFluidState(soilPos).isEmpty()) {
            return "This palm needs drained sand or loam.";
        }
        if (!species.allows(FarmingClimateResolver.resolve(level, soilPos))) {
            return "This region's climate is unsuitable for the planting.";
        }
        int sky = switch (species) {
            case ROEBELENII -> 7;
            case PINDO -> 9;
            default -> 12;
        };
        if (level.getBrightness(LightLayer.SKY, tree.root) < sky) return "The planting needs more sky light.";
        if (!canGrowAt(level, soilPos, tree.planter)) return "The growing site is protected.";
        boolean irrigated = level.getBlockEntity(soilPos) instanceof FarmingBlockEntity plot
                ? plot.getHydration() > 0 : nearWater(level, soilPos);
        if (species == PalmSpecies.MEDJOOL) return irrigated ? "" : "This Medjool Palm needs nearby water or a hydrated plot.";
        boolean establishedDryTolerant = tree.form >= 2 && species != PalmSpecies.ROEBELENII;
        return irrigated || establishedDryTolerant || level.isRainingAt(tree.root) ? "" : "The planting needs moisture.";
    }

    private static String batch5Stall(ServerLevel level, PalmWorld.Planting tree, BlockPos soilPos, BlockState soil) {
        var species = tree.species;
        if (!substrate(soil) || soil.is(Blocks.CLAY) || !level.getFluidState(soilPos).isEmpty()) {
            return "This palm needs drained sand or loam.";
        }
        if (!species.allows(FarmingClimateResolver.resolve(level, soilPos))) {
            return "This region's climate is unsuitable for the planting.";
        }
        int sky = switch (species) {
            case SOLITAIRE -> 7;
            case KING_ALEXANDER -> 9;
            default -> 12;
        };
        if (level.getBrightness(LightLayer.SKY, tree.root) < sky) return "The planting needs more sky light.";
        if (!canGrowAt(level, soilPos, tree.planter)) return "The growing site is protected.";
        boolean hydrated = level.getBlockEntity(soilPos) instanceof FarmingBlockEntity plot
                ? plot.getHydration() > 0 : nearWater(level, soilPos) || level.isRainingAt(tree.root);
        return hydrated || (species == PalmSpecies.ADONIDIA && tree.form >= 2) ? "" : "The planting needs moisture.";
    }

    private static String batch6Stall(ServerLevel level, PalmWorld.Planting tree, BlockPos soilPos, BlockState soil) {
        var species = tree.species;
        if (!substrate(soil) || soil.is(Blocks.CLAY) || !level.getFluidState(soilPos).isEmpty()) {
            return "This planting needs drained sand or loam.";
        }
        if (!species.allows(FarmingClimateResolver.resolve(level, soilPos))) {
            return "This region's climate is unsuitable for the planting.";
        }
        int sky = switch (species) {
            case FISHTAIL -> 7;
            case QUEEN_SAGO -> 9;
            default -> 12;
        };
        if (level.getBrightness(LightLayer.SKY, tree.root) < sky) return "The planting needs more sky light.";
        if (!canGrowAt(level, soilPos, tree.planter)) return "The growing site is protected.";
        boolean hydrated = level.getBlockEntity(soilPos) instanceof FarmingBlockEntity plot
                ? plot.getHydration() > 0 : nearWater(level, soilPos) || level.isRainingAt(tree.root);
        boolean established = tree.form >= 2 && (species == PalmSpecies.FOXTAIL || species == PalmSpecies.QUEEN);
        return hydrated || established ? "" : "The planting needs moisture.";
    }

    private static boolean nearWater(ServerLevel level, BlockPos soil) {
        for (var pos : BlockPos.betweenClosed(soil.offset(-2, -1, -2), soil.offset(2, 0, 2))) {
            if (level.hasChunkAt(pos) && level.getFluidState(pos).is(FluidTags.WATER)) return true;
        }
        return false;
    }
}
