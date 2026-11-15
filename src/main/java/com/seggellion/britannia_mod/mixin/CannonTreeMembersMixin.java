package com.seggellion.britannia_mod.mixin;

import java.util.Set;
import com.llamalad7.mixinextras.sugar.Local;
import com.seggellion.britannia_mod.cannon.tree.CannonTreeProvenance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(TreeFeature.class)
public abstract class CannonTreeMembersMixin {
    @Inject(method="place",at=@At("RETURN"),remap=false)
    private void britannia$recordMembers(FeaturePlaceContext<TreeConfiguration> context,CallbackInfoReturnable<Boolean> result,
            @Local(ordinal=0) Set<BlockPos> roots,@Local(ordinal=1) Set<BlockPos> wood,
            @Local(ordinal=2) Set<BlockPos> leaves,@Local(ordinal=3) Set<BlockPos> decorations){
        if(result.getReturnValue())CannonTreeProvenance.completed(context.level(),context.origin(),roots,wood,leaves,decorations);
    }
}
