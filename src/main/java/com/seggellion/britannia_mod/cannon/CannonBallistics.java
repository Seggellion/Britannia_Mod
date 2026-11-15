package com.seggellion.britannia_mod.cannon;

import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Deterministic tick units; no spread, wind, damage or world mutation. */
public final class CannonBallistics {
    public static final double RADIUS=.1, BORE_EXIT=.5, MAX_SPEED=3.5;
    public record Parameters(double speed,double gravity,double drag,int lifetime,double range) {
        public Parameters {
            if(!Double.isFinite(speed)||speed<.25||speed>MAX_SPEED||!Double.isFinite(gravity)||gravity<.005||gravity>.15
                    ||!Double.isFinite(drag)||drag<.9||drag>1||lifetime<20||lifetime>600||!Double.isFinite(range)||range<16||range>512)
                throw new IllegalArgumentException("Cannon ballistic bounds");
        }
    }
    public static final Parameters DEFAULTS=new Parameters(3,.05,.99,200,256);
    public static final ModConfigSpec SPEC;
    private static final ModConfigSpec.DoubleValue SPEED,GRAVITY,DRAG,RANGE;
    private static final ModConfigSpec.IntValue LIFETIME;
    static {
        var b=new ModConfigSpec.Builder();b.comment("C05 review tuning. Tick units, 20 ticks/second; no combat damage. Existing worlds retain configured values.").push("ballistics");
        SPEED=b.comment("Blocks/tick. Default 3 gives visible heavy-ball flight. Capped below vanilla velocity packet limits.").defineInRange("speed",3d,.25,MAX_SPEED);
        GRAVITY=b.comment("Downward blocks/tick squared after movement; arrow-like default 0.05.").defineInRange("gravity",.05,.005,.15);
        DRAG=b.comment("Velocity multiplier after movement; arrow-like air drag. Water resolves the shot at its surface.").defineInRange("drag",.99,.9,1);
        LIFETIME=b.comment("Maximum active flight ticks. No forced chunk tickets.").defineInRange("lifetimeTicks",200,20,600);
        RANGE=b.comment("Maximum accumulated flight distance in blocks.").defineInRange("rangeBlocks",256d,16,512);b.pop();SPEC=b.build();
    }
    public static Parameters configured(){return new Parameters(SPEED.get(),GRAVITY.get(),DRAG.get(),LIFETIME.get(),RANGE.get());}
    public static Vec3 nextVelocity(Vec3 v,double gravity,double drag){
        var next=v.scale(drag).add(0,-gravity,0);double speed=next.length();return speed>MAX_SPEED?next.scale(MAX_SPEED/speed):next;
    }
    private CannonBallistics(){}
}
