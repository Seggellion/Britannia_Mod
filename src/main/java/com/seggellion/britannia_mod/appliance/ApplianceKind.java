package com.seggellion.britannia_mod.appliance;

public enum ApplianceKind {
    FIREPLACE(2), OVEN(3);
    private final int depth;
    ApplianceKind(int depth) { this.depth = depth; }
    public int depth() { return depth; }
    public int height() { return 4; }
}
