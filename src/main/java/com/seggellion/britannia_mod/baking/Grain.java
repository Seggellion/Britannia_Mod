package com.seggellion.britannia_mod.baking;

import com.seggellion.britannia_mod.farming.CropQualityCalculator;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** The owner-approved food grains, not the broader grain-blade tool classification. */
public enum Grain {
    BARLEY("barley", "barley_flour"), OATS("oats", "oat_flour"),
    RYE("rye", "rye_flour"), CORN("corn", "corn_flour"),
    WHEAT("wheat", "flour"), BRITANNIA_WHEAT("britannia_wheat", "britannia_wheat_flour");

    private final String id;
    private final String flourId;

    Grain(String id, String flourId) { this.id = id; this.flourId = flourId; }
    public String id() { return id; }
    public String flourId() { return flourId; }

    public static Optional<Grain> byId(String id) {
        for (Grain grain : values()) if (grain.id.equals(id)) return Optional.of(grain);
        return Optional.empty();
    }

    public static boolean includedSoilCrop(String id) {
        return switch (id) {
            case "barley", "oats", "rye", "corn", "wheat" -> true;
            default -> false;
        };
    }

    /** Stable vanilla wheat ID; existing authoritative crop provenance separates the two wheats. */
    public static Optional<Grain> fromSheaf(ItemStack stack) {
        if (stack.isEmpty()) return Optional.empty();
        var itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (itemId.toString().equals("minecraft:wheat")) {
            var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            return Optional.of("wheat".equals(data.getString(CropQualityCalculator.CROP_ID_KEY))
                    ? BRITANNIA_WHEAT : WHEAT);
        }
        if (!itemId.getNamespace().equals("britannia_mod")) return Optional.empty();
        return switch (itemId.getPath()) {
            case "barley" -> Optional.of(BARLEY);
            case "oats" -> Optional.of(OATS);
            case "rye" -> Optional.of(RYE);
            case "corn" -> Optional.of(CORN);
            default -> Optional.empty();
        };
    }
}
