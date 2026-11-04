package com.seggellion.britannia_mod.client.appliance;

import com.seggellion.britannia_mod.appliance.ApplianceHeat;

/** Visual-only cache value; it deliberately contains no reference back to its weak BE key. */
public final class ApplianceFireVisualState {
    private long tick;
    private double previousIntensity, intensity, wood;
    private boolean burning;

    /** First sight/late join starts at the actual synchronized target, without a false cold ramp. */
    public ApplianceFireVisualState(long tick, double units, boolean burning) {
        this(tick,units,burning,(int)Math.ceil(Math.max(0,units)));
    }
    public ApplianceFireVisualState(long tick,double units,boolean burning,int woodCount) {
        reset(tick,bounded(units),burning);wood=discrete(woodCount);
    }
    public void update(long now,double units,boolean burning) {update(now,units,burning,(int)Math.ceil(Math.max(0,units)));}
    public void update(long now, double predictedUnits, boolean actuallyBurning,int woodCount) {
        wood=discrete(woodCount);
        double target = bounded(predictedUnits);
        if (now < tick) {
            reset(now, target, actuallyBurning);wood=discrete(woodCount);
            return;
        }
        long elapsed = Math.min(250, now - tick);
        boolean active = actuallyBurning && target > 0;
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

    public double woodUnits(float partialTick) { return wood; }

    private void reset(long now, double units, boolean active) {
        tick = now;
        burning = active && units > 0;
        previousIntensity = intensity = burning ? units : 0;

    }

    private static int discrete(int count) {return Math.max(0,Math.min(10,count));}

    private static double approach(double previous, double target, long elapsed) {
        double bound = ApplianceHeat.MAX_VISUAL_CHANGE_PER_TICK * elapsed;
        return previous + Math.max(-bound, Math.min(bound, target - previous));
    }

    private static double bounded(double units) {
        return ApplianceHeat.intensityForUnits(units);
    }

    private static double interpolate(double previous, double current, float partial) {
        double alpha = Float.isFinite(partial) ? Math.max(0, Math.min(1, partial)) : 0;
        return previous + alpha * (current - previous);
    }
}
