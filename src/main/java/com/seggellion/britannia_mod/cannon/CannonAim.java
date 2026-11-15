package com.seggellion.britannia_mod.cannon;

/** Approved whole-degree poses; the carriage facing remains fixed. */
public record CannonAim(int yaw,int pitch) {
    public static final CannonAim NEUTRAL=new CannonAim(0,0);
    public CannonAim {if(yaw < -8||yaw>8||pitch<0||pitch>30)throw new IllegalArgumentException("Cannon aim outside approved limits");}
    public static boolean valid(int yaw,int pitch){return yaw>=-8&&yaw<=8&&pitch>=0&&pitch<=30;}
    public CannonAim step(int yawDelta,int pitchDelta){
        if(Math.abs((long)yawDelta)+Math.abs((long)pitchDelta)!=1)throw new IllegalArgumentException("One-degree cannon step required");
        return new CannonAim(yaw+yawDelta,pitch+pitchDelta);
    }
}
