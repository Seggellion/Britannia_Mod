package com.seggellion.britannia_mod.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.seggellion.britannia_mod.cannon.tree.CannonTreeProvenance;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Try/finally capture around the actual configured feature, not the cancellable growth attempt. */
@Mixin(ConfiguredFeature.class)
public abstract class CannonTreeGenerationMixin {
    @WrapOperation(method="place",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/levelgen/feature/Feature;place(Lnet/minecraft/world/level/levelgen/feature/configurations/FeatureConfiguration;Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)Z"),remap=false)
    private boolean britannia$capture(Feature feature,FeatureConfiguration config,WorldGenLevel level,ChunkGenerator generator,RandomSource random,BlockPos origin,Operation<Boolean> original){
        return CannonTreeProvenance.generate((ConfiguredFeature<?,?>)(Object)this,level,()->original.call(feature,config,level,generator,random,origin));
    }
}
