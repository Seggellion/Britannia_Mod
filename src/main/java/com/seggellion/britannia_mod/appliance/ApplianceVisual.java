package com.seggellion.britannia_mod.appliance;

import net.minecraft.util.StringRepresentable;

public enum ApplianceVisual implements StringRepresentable {
    EMPTY, LOADED, LIT;
    @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
}
