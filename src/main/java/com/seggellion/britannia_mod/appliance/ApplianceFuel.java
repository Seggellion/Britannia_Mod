package com.seggellion.britannia_mod.appliance;

/** Server-confined tinder accounting, independent of level time and client animation. */
public final class ApplianceFuel {
    public static final int TICKS_PER_TINDER = 6_000;
    public static final int MAX_ACTIVE_TICKS = 24_000;
    public static final int MAX_UNITS = MAX_ACTIVE_TICKS / TICKS_PER_TINDER;
    public static final int LEGACY_MAX_UNITS = 64;
    public static final int MAX_PENDING_TINDER = LEGACY_MAX_UNITS - MAX_UNITS;

    private int queuedTinder;
    private int currentFuelTicks;
    private boolean ignited;
    private int pendingTinder;
    private boolean claiming;

    public enum Visual {
        EMPTY,
        LOADED,
        LIT
    }

    /** Only queued units are refundable; currentFuelTicks belongs to an already ignited unit. */
    public record Snapshot(int queuedTinder, int currentFuelTicks, boolean ignited, int pendingTinder) {
        public Snapshot(int queuedTinder, int currentFuelTicks, boolean ignited) {
            this(queuedTinder, currentFuelTicks, ignited, 0);
        }
        public Snapshot {
            validate(queuedTinder, currentFuelTicks, ignited);
            if (pendingTinder < 0 || pendingTinder > MAX_PENDING_TINDER) throw new IllegalArgumentException("Invalid pending tinder claim");
        }
        public long remainingActiveTicks() { return remainingTicks(queuedTinder, currentFuelTicks); }
    }

    public ApplianceFuel() {
    }

    private ApplianceFuel(Snapshot state) {
        queuedTinder = state.queuedTinder();
        currentFuelTicks = state.currentFuelTicks();
        ignited = state.ignited();
        pendingTinder = state.pendingTinder();
    }

    /** Reject malformed persisted state rather than silently replenishing or losing fuel. */
    public static ApplianceFuel restore(int queuedTinder, int currentFuelTicks, boolean ignited) {
        return new ApplianceFuel(new Snapshot(queuedTinder, currentFuelTicks, ignited));
    }

    public static ApplianceFuel restore(Snapshot state) {
        return new ApplianceFuel(state);
    }

    /** One-time schema1 migration. Current partial is never converted into a whole refund. */
    public static ApplianceFuel migrateLegacy(int queued, int current, boolean ignited) {
        if (queued < 0 || queued > LEGACY_MAX_UNITS || current < 0 || current > TICKS_PER_TINDER
                || queued + (current > 0 ? 1 : 0) > LEGACY_MAX_UNITS || ignited && current == 0)
            throw new IllegalArgumentException("Invalid legacy appliance fuel");
        int admitted = Math.min(queued, (MAX_ACTIVE_TICKS - current) / TICKS_PER_TINDER);
        return restore(new Snapshot(admitted, current, ignited, queued - admitted));
    }

    /** The single authoritative overflow-safe active budget. Pending claims are excluded. */
    public static long remainingTicks(int queued, int current) {
        if (queued < 0 || current < 0) throw new IllegalArgumentException("Negative fuel");
        return Math.addExact((long) current, Math.multiplyExact((long) queued, TICKS_PER_TINDER));
    }
    public long remainingActiveTicks() { return remainingTicks(queuedTinder, currentFuelTicks); }
    public int pendingTinder() { return pendingTinder; }

    /** Normal-operation idempotence, including refused/reentrant delivery; not hard-crash atomicity. */
    public boolean claimPending(java.util.function.IntPredicate deliver) {
        if (pendingTinder == 0 || claiming) return false;
        claiming = true;
        try {
            if (!deliver.test(pendingTinder)) return false;
            pendingTinder = 0;
            return true;
        } finally { claiming = false; }
    }

    /** The caller consumes one held tinder only when this returns true. */
    public boolean addTinder() {
        if (remainingActiveTicks() > MAX_ACTIVE_TICKS - TICKS_PER_TINDER) {
            return false;
        }
        queuedTinder++;
        return true;
    }

    /**
     * The caller first validates owner/flue/tool and damages flint and steel only on true.
     * Relighting a paused partial unit resumes its remaining ticks, never a fresh 6,000 ticks.
     */
    public boolean ignite() {
        if (ignited || !hasWood()) {
            return false;
        }
        if (currentFuelTicks == 0) {
            takeQueuedUnit();
        }
        ignited = true;
        return true;
    }

    public void extinguish() {
        ignited = false;
    }

    /**
     * Consumes one active simulation tick, returning true only when a tick was consumed.
     * Call only for a loaded root. An invalid/unknown flue extinguishes without burning fuel.
     * Rolling to the next queued unit occurs at the same boundary, with no unlit frame.
     */
    public boolean tick(boolean flueValid) {
        if (!flueValid) {
            extinguish();
            return false;
        }
        if (!ignited) {
            return false;
        }
        currentFuelTicks--;
        if (currentFuelTicks == 0) {
            if (queuedTinder > 0) {
                takeQueuedUnit();
            } else {
                ignited = false;
            }
        }
        return true;
    }

    public int queuedTinder() {
        return queuedTinder;
    }

    public int currentFuelTicks() {
        return currentFuelTicks;
    }

    public boolean ignited() {
        return ignited;
    }

    public boolean burning() {
        return ignited;
    }

    public boolean hasWood() {
        return currentFuelTicks > 0 || queuedTinder > 0;
    }

    /** A partial or just-ignited current unit counts against capacity. */
    public int units() {
        return queuedTinder + (currentFuelTicks > 0 ? 1 : 0);
    }

    public Visual visual() {
        return ignited ? Visual.LIT : hasWood() ? Visual.LOADED : Visual.EMPTY;
    }

    public Snapshot snapshot() {
        return new Snapshot(queuedTinder, currentFuelTicks, ignited, pendingTinder);
    }

    private void takeQueuedUnit() {
        queuedTinder--;
        currentFuelTicks = TICKS_PER_TINDER;
    }

    private static void validate(int queued, int current, boolean ignited) {
        if (queued < 0 || queued > MAX_UNITS
                || current < 0 || current > TICKS_PER_TINDER
                || remainingTicks(queued, current) > MAX_ACTIVE_TICKS
                || ignited && current == 0) {
            throw new IllegalArgumentException("Invalid appliance tinder state");
        }
    }
}
