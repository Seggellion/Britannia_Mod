package com.seggellion.britannia_mod.appliance;

import java.util.Locale;

public enum ApplianceVariant {
    COBBLESTONE_FIREPLACE(ApplianceKind.FIREPLACE, ApplianceMaterial.COBBLESTONE),
    SANDSTONE_FIREPLACE(ApplianceKind.FIREPLACE, ApplianceMaterial.SANDSTONE),
    COBBLESTONE_OVEN(ApplianceKind.OVEN, ApplianceMaterial.COBBLESTONE),
    SANDSTONE_OVEN(ApplianceKind.OVEN, ApplianceMaterial.SANDSTONE);
    private final ApplianceKind kind;
    private final ApplianceMaterial material;
    ApplianceVariant(ApplianceKind kind, ApplianceMaterial material) { this.kind = kind; this.material = material; }
    public ApplianceKind kind() { return kind; }
    public ApplianceMaterial material() { return material; }
    public String id() { return name().toLowerCase(Locale.ROOT); }
}
