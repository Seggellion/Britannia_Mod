package com.seggellion.britannia_mod.mixin;

import com.seggellion.britannia_mod.baking.Grain;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Common-side projection keeps chat links, server feedback and client labels consistent. */
@Mixin(ItemStack.class)
public abstract class ItemStackGrainNameMixin {
    @Inject(method = "getHoverName", at = @At("RETURN"), cancellable = true, remap = false)
    private void britannia$grainName(CallbackInfoReturnable<Component> callback) {
        ItemStack stack = (ItemStack) (Object) this;
        if (!stack.has(DataComponents.CUSTOM_NAME)) {
            var grain = Grain.fromSheaf(stack).orElse(null);
            if (grain == Grain.BRITANNIA_WHEAT || grain == Grain.WHEAT) {
                callback.setReturnValue(Component.translatable(grain == Grain.BRITANNIA_WHEAT
                        ? "item.britannia_mod.britannia_wheat_sheaf" : "item.britannia_mod.wheat_sheaf"));
            }
        }
    }
}
