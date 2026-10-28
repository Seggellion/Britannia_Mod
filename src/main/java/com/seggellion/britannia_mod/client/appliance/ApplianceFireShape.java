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
        if (geometryVersion != 2 && geometryVersion != 3 && geometryVersion != 4 && geometryVersion != 5 && geometryVersion != 6 && geometryVersion != 7) {
            throw new IllegalArgumentException("Unknown appliance fire geometry");
        }
        if (kind == ApplianceKind.FIREPLACE) return new Envelope(-.5, 1.5, .25, 1.625, 0, 1.625);
        if (geometryVersion >= 5) return new Envelope(-.125, 1.125, .1875, .8125, .4375, 2);
        return geometryVersion == 2 ? new Envelope(0, 1, 1, 1.84, .125, 2.5)
                : new Envelope(-.5, 1.5, .375, geometryVersion==4?1.5:1.875, .125, 2.5);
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
        } else if (geometryVersion >= 5) {
            ember = new double[]{.12, .18, .06};
            medium = new double[]{.56, .65, .30};
            maximum = new double[]{1.1, 1.3, .52};
            centerZ = 1.20;
            lift = .025;
        } else {
            ember = new double[]{.20, .26, .10};
            medium = new double[]{.85, .90, geometryVersion==4?.58:.72};
            maximum = new double[]{1.8, 2.08, geometryVersion==4?1.0:1.32};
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
        double cycle = Math.PI * 2 * time / 128;
        double established=smooth((volume.intensity()-3)/2);
        double vigorous=smooth((volume.intensity()-6)/2);
        double high=smooth((volume.intensity()-8)/2);
        double phase = seed + tongue * 1.923 + cycle;
        double travelling=lerp(vigorous,Math.sin(phase+t*2.3),Math.sin(phase*4-t*11+side*.7));
        double angle = side * Math.PI * 2 / SIDES + tongue * .37 + (.05+.13*vigorous)*travelling;
        double breakup=1-high*(.12+.24*(.5+.5*Math.sin(phase*7-t*13+side*1.7)))*t*t;
        double taper = Math.pow(1 - t, .65-.18*high) * (.82 + .18 * Math.sin(Math.PI * t))*breakup;
        double bendX = (.016+.020*established)*travelling*t;
        double bendZ = (.014+.020*vigorous)*Math.cos(phase*3-t*(2+7*vigorous))*t;
        double x = .5 + volume.width() * (X[tongue] + RADIUS[tongue] * taper * Math.cos(angle) + bendX);
        double z = volume.centerZ() + volume.depth() * (Z[tongue] + RADIUS[tongue] * taper * Math.sin(angle) + bendZ);
        double presence = tonguePresence(volume.intensity(),tongue,time,seed);
        double y = volume.baseY() + volume.height() * HEIGHT[tongue]
                * (.92 + .08 * lerp(vigorous,Math.sin(phase),Math.sin(phase*4-t*5))) * t * presence;
        return new Point(x, y, z);
    }

    /** Continuous behavioral morph: ember flicker → isolated ignition/pauses → rising gaps → sustained breakup. */
    public static double tonguePresence(double intensity,int tongue,double time,double seed){
        double phase=Math.PI*2*time/128+seed+tongue*1.923;
        double ember=tongue==0?Math.pow(Math.max(0,Math.sin(phase)),24):0;
        double locations=tongue==0||tongue==3?1:tongue==6?.45:0;
        double intermittent=locations*smooth((Math.sin(phase*2)+.05)/1.05);
        double small=lerp(smooth((intensity-1)/2),ember,intermittent);
        double rising=.04+.96*smooth((Math.sin(phase*3)+.32)/1.32);
        double medium=lerp(smooth((intensity-3)/2),small,rising);
        double vigorous=.60+.40*smooth((Math.sin(phase*5)+.5)/1.5);
        double high=.84+.16*Math.pow(Math.max(0,Math.sin(phase*7)),2);
        return lerp(smooth((intensity-8)/2),lerp(smooth((intensity-6)/2),medium,vigorous),high);
    }

    public static double emberPulse(double intensity,double time,double seed){
        double phase=Math.PI*2*time/128+seed;
        double slow=.45+.26*Math.sin(phase)+.13*Math.sin(phase*3+seed);
        double active=.57+.22*Math.sin(phase*4+seed)+.17*Math.sin(phase*7-seed);
        return Math.max(0,Math.min(1,lerp(smooth((intensity-2)/7),slow,active)));
    }

    public static double smooth(double value) {
        double t = Math.max(0, Math.min(1, value));
        return t * t * (3 - 2 * t);
    }

    private static double lerp(double delta, double start, double end) { return start + delta * (end - start); }
}
