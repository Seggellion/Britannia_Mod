package com.seggellion.britannia_mod.appliance;

/** Earned residue only: paused fuel, loading and relighting never award charcoal. */
public final class ApplianceCharcoal {
    public static final int CAPACITY = 64;
    private int pending;
    private boolean claiming;

    public ApplianceCharcoal() { this(0); }
    public ApplianceCharcoal(int saved) {
        if (saved < 0 || saved > CAPACITY) throw new IllegalArgumentException("Invalid charcoal claim");
        pending = saved;
    }
    public int pending() { return pending; }

    public boolean tickFuel(ApplianceFuel fuel, boolean valid) {
        boolean completes = fuel.ignited() && fuel.currentFuelTicks() == 1;
        // Keep the last paid fuel tick until collection makes room. No discarded output.
        if (completes && pending == CAPACITY) { fuel.extinguish(); return false; }
        boolean consumed = fuel.tick(valid);
        if (consumed && completes) pending++;
        return consumed;
    }
    public boolean claim(java.util.function.IntPredicate deliver) {
        if (pending == 0 || claiming) return false;
        claiming = true;
        try {
            if (!deliver.test(pending)) return false;
            pending = 0;
            return true;
        } finally { claiming = false; }
    }
}
