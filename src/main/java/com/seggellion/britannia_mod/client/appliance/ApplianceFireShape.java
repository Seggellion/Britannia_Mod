package com.seggellion.britannia_mod.client.appliance;

import com.seggellion.britannia_mod.appliance.ApplianceKind;

/** Pure local-space visual envelopes. These meshes never replace collision or content cells. */
public final class ApplianceFireShape {
    public static final int TONGUES = 7;
    public static final int RINGS = 6;
    public static final int SIDES = 6;
    private static final double[] X = {-.28, .26, -.12, .15, -.25, .28, 0};
    private static final double[] Z = {-.22, .18, .17, -.23, .07, -.08, 0};
    private static final double[] RADIUS = {.20, .21, .22, .18, .19, .18, .24};
    private static final double[] HEIGHT = {.82, .88, .94, .76, .80, .91, 1};

    public record Envelope(double minX, double maxX, double floorY, double ceilingY,
            double frontZ, double rearZ) {}
    public record Volume(double width, double depth, double height, double baseY,
            double centerZ, double intensity) {}
    public record Point(double x, double y, double z) {}

    private ApplianceFireShape() {}

    public static Envelope envelope(ApplianceKind kind, int geometryVersion) {
        if (geometryVersion != 2 && geometryVersion != 3) {
            throw new IllegalArgumentException("Unknown appliance fire geometry");
        }
        if (kind == ApplianceKind.FIREPLACE) return new Envelope(-.5, 1.5, .25, 1.625, 0, 1.625);
        return geometryVersion == 2 ? new Envelope(0, 1, 1, 1.84, .125, 2.5)
                : new Envelope(-.5, 1.5, .375, 1.875, .125, 2.5);
    }

    /** Level5 retains the previous fireplace's approximate .75/.65/1.1 flame volume. */
    public static Volume volume(ApplianceKind kind, int geometryVersion, double intensity) {
        Envelope envelope = envelope(kind, geometryVersion);
        double level = Math.max(0, Math.min(10, intensity));
        double[] ember, medium, maximum;
        double centerZ, lift;
        if (kind == ApplianceKind.FIREPLACE) {
            ember = new double[]{.24, .24, .12};
            medium = new double[]{.75, .65, 1.1};
            maximum = new double[]{1.8, 1.3, 1.25};
            centerZ = .87;
            lift = .045;
        } else if (geometryVersion == 2) {
            ember = new double[]{.12, .16, .05};
            medium = new double[]{.60, .70, .48};
            maximum = new double[]{.82, 1.3, .72};
            centerZ = 1;
            lift = .025;
        } else {
            ember = new double[]{.20, .26, .10};
            medium = new double[]{.85, .90, .72};
            maximum = new double[]{1.8, 2.08, 1.32};
            centerZ = 1.25;
            lift = .045;
        }
        double width, depth, height;
        if (level <= 1) {
            double grow = Math.sqrt(level);
            width = ember[0] * grow;
            depth = ember[1] * grow;
            height = ember[2] * grow;
        } else {
            double[] low = level <= 5 ? ember : medium;
            double[] high = level <= 5 ? medium : maximum;
            double blend = smooth(level <= 5 ? (level - 1) / 4 : (level - 5) / 5);
            width = lerp(blend, low[0], high[0]);
            depth = lerp(blend, low[1], high[1]);
            height = lerp(blend, low[2], high[2]);
        }
        return new Volume(width, depth, height, envelope.floorY() + lift, centerZ, level);
    }

    /** A curved, twisting, tapered shell; no crossing billboard planes or masonry intersection. */
    public static Point tonguePoint(Volume volume, int tongue, int ring, int side, double time, double seed) {
        double t = ring / (double) (RINGS - 1);
        double phase = seed + tongue * 1.923 + time * .075;
        double angle = side * Math.PI * 2 / SIDES + tongue * .37 + .09 * Math.sin(phase + t);
        double taper = Math.pow(1 - t, .65) * (.82 + .18 * Math.sin(Math.PI * t));
        double bendX = .028 * Math.sin(phase + t * 2.3) * t;
        double bendZ = .026 * Math.cos(phase * .83 + t * 1.8) * t;
        double x = .5 + volume.width() * (X[tongue] + RADIUS[tongue] * taper * Math.cos(angle) + bendX);
        double z = volume.centerZ() + volume.depth() * (Z[tongue] + RADIUS[tongue] * taper * Math.sin(angle) + bendZ);
        double emberPulse = .015 + .985 * Math.pow(Math.max(0, Math.sin(time * .09 + seed + tongue)), 8);
        double established = smooth(Math.max(0, Math.min(1, volume.intensity() - 1)));
        double presence = lerp(established, emberPulse, 1);
        double y = volume.baseY() + volume.height() * HEIGHT[tongue]
                * (.95 + .05 * Math.sin(phase)) * t * presence;
        return new Point(x, y, z);
    }

    public static double smooth(double value) {
        double t = Math.max(0, Math.min(1, value));
        return t * t * (3 - 2 * t);
    }

    private static double lerp(double delta, double start, double end) { return start + delta * (end - start); }
}
