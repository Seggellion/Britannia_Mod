package com.seggellion.britannia_mod.cannon;

import com.seggellion.britannia_mod.registry.ItemRegistry;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import java.util.List;
import java.util.Optional;

/** Four game charges in the paid container. No use/fire interaction exists at C02. */
public final class PowderKegItem extends Item {
    public static final int CAPACITY = 4;
    private static final String ROOT = "CannonPowder";
    private static final ResourceLocation EMPTY = ResourceLocation.fromNamespaceAndPath("britannia_mod","metal_keg");
    public PowderKegItem(Properties properties) { super(properties); }

    public static boolean isEmptyKeg(ItemStack stack) {
        return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(EMPTY);
    }
    public static ItemStack fill(ItemStack empty, HolderLookup.Provider registries) {
        if (!isEmptyKeg(empty)) return ItemStack.EMPTY;
        ItemStack full = new ItemStack(ItemRegistry.POWDER_KEG.get());
        CompoundTag data = new CompoundTag();data.putInt("Charges",CAPACITY);
        data.put("Container",empty.copyWithCount(1).save(registries));
        CompoundTag root = new CompoundTag();root.put(ROOT,data);
        full.set(DataComponents.CUSTOM_DATA,CustomData.of(root));return full;
    }
    public static int charges(ItemStack stack) {
        if (!(stack.getItem() instanceof PowderKegItem) || stack.getCount()!=1) return 0;
        var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getCompound(ROOT);
        int n=data.getInt("Charges");
        return data.contains("Charges",net.minecraft.nbt.Tag.TAG_INT) && data.contains("Container",net.minecraft.nbt.Tag.TAG_COMPOUND)
                && n>0 && n<=CAPACITY ? n : 0;
    }
    /** Pure inventory plan for C04: input is untouched, last charge returns the exact paid keg. */
    public static Optional<ItemStack> afterOneCharge(ItemStack stack, HolderLookup.Provider registries) {
        int n=charges(stack);if(n==0)return Optional.empty();
        var root=stack.get(DataComponents.CUSTOM_DATA).copyTag();var data=root.getCompound(ROOT);
        var container=ItemStack.parseOptional(registries,data.getCompound("Container"));
        if(!isEmptyKeg(container)||container.getCount()!=1)return Optional.empty();
        if(n==1)return Optional.of(container);
        var next=stack.copy();data.putInt("Charges",n-1);root.put(ROOT,data);
        next.set(DataComponents.CUSTOM_DATA,CustomData.of(root));return Optional.of(next);
    }
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> tooltip,TooltipFlag flag) {
        super.appendHoverText(stack,context,tooltip,flag);
        tooltip.add(Component.translatable("tooltip.britannia_mod.powder_charges",charges(stack)));
    }
}
