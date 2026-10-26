package com.seggellion.britannia_mod.client.appliance;

import com.seggellion.britannia_mod.appliance.ApplianceHeat;

/** Visual-only cache value; it deliberately contains no reference back to its weak BE key. */
public final class ApplianceFireVisualState {
    private long tick;
    private double previousIntensity, intensity, previousWood, wood;
    private boolean burning;

    /** First sight/late join starts at the actual synchronized target, without a false cold ramp. */
    public ApplianceFireVisualState(long tick, double units, boolean burning) {
        reset(tick, bounded(units), burning);
    }

    public void update(long now, double predictedUnits, boolean actuallyBurning) {
        double target = bounded(predictedUnits);
        if (now < tick) {
            reset(now, target, actuallyBurning);
            return;
        }
        long elapsed = Math.min(250, now - tick);
        boolean active = actuallyBurning && target > 0;
        if (target == 0) previousWood = wood = 0;
        else if (elapsed > 0) {
            previousWood = wood;
            wood = approach(wood, target, elapsed);
        }
        if (!active) {
            previousIntensity = intensity = 0;
        } else if (!burning) {
            previousIntensity = 0;
            intensity = ApplianceHeat.smoothVisual(0, target, true);
        } else if (elapsed > 0) {
            previousIntensity = intensity;
            intensity = Math.max(ApplianceHeat.MIN_ACTIVE_INTENSITY, approach(intensity, target, elapsed));
        }
        burning = active;
        tick = now;
    }

    public double intensity(float partialTick) {
        return burning ? Math.max(ApplianceHeat.MIN_ACTIVE_INTENSITY,
                interpolate(previousIntensity, intensity, partialTick)) : 0;
    }

    public double woodUnits(float partialTick) { return interpolate(previousWood, wood, partialTick); }

    private void reset(long now, double units, boolean active) {
        tick = now;
        burning = active && units > 0;
        previousIntensity = intensity = burning ? units : 0;
        previousWood = wood = units;
    }

    private static double approach(double previous, double target, long elapsed) {
        double bound = ApplianceHeat.MAX_VISUAL_CHANGE_PER_TICK * elapsed;
        return previous + Math.max(-bound, Math.min(bound, target - previous));
    }

    private static double bounded(double units) {
        return Double.isFinite(units) ? Math.max(0, Math.min(10, units)) : 0;
    }

    private static double interpolate(double previous, double current, float partial) {
        double alpha = Float.isFinite(partial) ? Math.max(0, Math.min(1, partial)) : 0;
        return previous + alpha * (current - previous);
    }
}
