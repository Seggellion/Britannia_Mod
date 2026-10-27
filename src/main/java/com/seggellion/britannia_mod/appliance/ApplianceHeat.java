package com.seggellion.britannia_mod.appliance;

import java.util.Objects;

/**
 * Reproducible fire/heat queries over the existing authoritative tinder accounting.
 * No counters are spent, persisted or replenished here. Client interpolation is visual only.
 */
public final class ApplianceHeat {
    public static final int MAX_LEVEL = ApplianceFuel.MAX_UNITS;
    public static final double MAX_VISUAL_CHANGE_PER_TICK = .04;
    /** The smallest possible positive fuel fraction: one remaining active simulation tick. */
    public static final double MIN_ACTIVE_INTENSITY = 10.0 / ApplianceFuel.MAX_ACTIVE_TICKS;
    public static final double OVEN_SMOKE_RATE_FACTOR = .75;

    public record State(double effectiveUnits, double targetIntensity, int fireLevel, double heatOutput01) {}

    /**
     * Initial, bounded client smoke tuning, not a native-render acceptance result. Scale is a
     * particle-size multiplier; rise is vertical blocks/tick; spread is horizontal blocks;
     * velocityVariation is a relative variation envelope. Emit only at the attributed terminal.
     */
    public record SmokeProfile(double particlesPerSecond, double particleScale,
            double riseVelocity, double horizontalSpread, double velocityVariation) {}

    // Level 1 is intermittent smolder; 5 is a moderate plume; 10 is the sustained maximum.
    // Native observation may refine this finite table. There are no server particle broadcasts.
    private static final SmokeProfile[] FIREPLACE_SMOKE = {
        new SmokeProfile(0, 0, 0, 0, 0),
        new SmokeProfile(.4, .55, .018, .035, .10),
        new SmokeProfile(.9, .64, .021, .045, .12),
        new SmokeProfile(1.6, .73, .024, .055, .14),
        new SmokeProfile(2.6, .84, .028, .065, .16),
        new SmokeProfile(4, .95, .032, .075, .18),
        new SmokeProfile(5.2, 1.04, .036, .085, .19),
        new SmokeProfile(6.4, 1.13, .040, .095, .20),
        new SmokeProfile(7.6, 1.22, .044, .105, .22),
        new SmokeProfile(8.8, 1.31, .048, .120, .24),
        new SmokeProfile(10, 1.40, .052, .140, .25)
    };
    private static final SmokeProfile[] OVEN_SMOKE = ovenSmoke();

    private ApplianceHeat() {}

    public static State state(ApplianceFuel fuel) {
        return state(Objects.requireNonNull(fuel, "fuel").snapshot());
    }

    /** Cold queued/partial wood remains present fuel, but has zero active heat and fire level. */
    public static State state(ApplianceFuel.Snapshot fuel) {
        Objects.requireNonNull(fuel, "fuel");
        double units = fuel.remainingActiveTicks() / (double) ApplianceFuel.TICKS_PER_TINDER;
        double target = fuel.ignited() ? intensityForTicks(fuel.remainingActiveTicks()) : 0;
        int level = fuel.ignited() ? Math.max(1, (int) Math.ceil(target)) : 0;
        return new State(units, target, level, target / MAX_LEVEL);
    }

    public static double intensityForTicks(double ticks) {
        return Double.isFinite(ticks) ? Math.max(0, Math.min(MAX_LEVEL, MAX_LEVEL * ticks / ApplianceFuel.MAX_ACTIVE_TICKS)) : 0;
    }
    public static double intensityForUnits(double units) { return intensityForTicks(units * ApplianceFuel.TICKS_PER_TINDER); }

    /** Stable server query for future temperature logic; it does not implement cooking. */
    public static double heatOutput01(ApplianceFuel fuel) {
        return state(fuel).heatOutput01();
    }

    public static int fireLevel(ApplianceFuel fuel) {
        return state(fuel).fireLevel();
    }

    /**
     * One client-tick step in intensity units 0..10, at most .04 from the clamped previous
     * value while burning. A live ember never rounds to zero. Cold/invalid/exhausted state
     * clears immediately, including stale interpolation, without a fictitious afterburn tail.
     * The caller supplies actual synchronized burning, never infers it from loaded wood.
     */
    public static double smoothVisual(double previousIntensity, double targetIntensity, boolean burning) {
        if (!burning) return 0;
        if (!Double.isFinite(previousIntensity) || !Double.isFinite(targetIntensity)) {
            throw new IllegalArgumentException("Visual intensity must be finite");
        }
        double previous = clampIntensity(previousIntensity);
        double target = Math.max(MIN_ACTIVE_INTENSITY, clampIntensity(targetIntensity));
        double difference = target - previous;
        double step = Math.max(-MAX_VISUAL_CHANGE_PER_TICK,
                Math.min(MAX_VISUAL_CHANGE_PER_TICK, difference));
        return Math.max(MIN_ACTIVE_INTENSITY, Math.min(MAX_LEVEL, previous + step));
    }

    /** Bounded, allocation-free table lookup. Ovens use .75 of the fireplace emission rate. */
    public static SmokeProfile smoke(int fireLevel, ApplianceKind kind) {
        Objects.requireNonNull(kind, "kind");
        int level = Math.max(0, Math.min(MAX_LEVEL, fireLevel));
        return (kind == ApplianceKind.OVEN ? OVEN_SMOKE : FIREPLACE_SMOKE)[level];
    }

    private static double clampIntensity(double value) {
        return Math.max(0, Math.min(MAX_LEVEL, value));
    }

    private static SmokeProfile[] ovenSmoke() {
        SmokeProfile[] result = new SmokeProfile[FIREPLACE_SMOKE.length];
        for (int level = 0; level < result.length; level++) {
            SmokeProfile base = FIREPLACE_SMOKE[level];
            result[level] = new SmokeProfile(base.particlesPerSecond() * OVEN_SMOKE_RATE_FACTOR,
                    base.particleScale(), base.riseVelocity(), base.horizontalSpread(), base.velocityVariation());
        }
        return result;
    }
}
