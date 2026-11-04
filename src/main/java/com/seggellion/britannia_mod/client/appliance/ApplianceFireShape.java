package com.seggellion.britannia_mod.client.appliance;

import com.seggellion.britannia_mod.appliance.ApplianceKind;

/** Pure visual profiles, independent of fuel accounting, collision and the discrete wood mesh. */
public final class ApplianceFireShape {
    public static final int TONGUES=12, RINGS=6, SIDES=6;
    private static final double[] X={-.27,.27,0,-.22,.23,-.08,.10,-.32,.32,-.14,.15,0};
    private static final double[] Z={-.32,-.32,-.28,-.06,-.04,.08,.18,.14,.18,.26,.26,.03};
    private static final double[] RADIUS={.17,.17,.19,.18,.17,.20,.17,.14,.14,.14,.14,.23};
    private static final double[] HEIGHT={.88,.95,1,.86,.90,.94,.82,.80,.86,.91,.84,.97};
    public record Envelope(double minX,double maxX,double floorY,double ceilingY,double frontZ,double rearZ){}
    public record Volume(double width,double depth,double height,double baseY,double centerZ,double intensity,ApplianceKind kind){}
    public record Point(double x,double y,double z){}
    private static final Envelope FP=new Envelope(-.5,1.5,.25,1.625,0,1.625);
    private static final Envelope O2=new Envelope(0,1,1,1.84,.125,2.5);
    private static final Envelope O3=new Envelope(-.5,1.5,.375,1.875,.125,2.5);
    private static final Envelope O4=new Envelope(-.5,1.5,.375,1.5,.125,2.5);
    private static final Envelope COMPACT=new Envelope(-.125,1.125,.1875,.8125,.4375,2);
    // Exact previous maximum volumes used ONLY for wood length/depth/position. Flame tuning
    // cannot resize, translate, animate or cross-fade the authoritative discrete log pile.
    private static final Volume FP_WOOD=new Volume(1.8,1.3,1.25,.295,.87,10,ApplianceKind.FIREPLACE);
    private static final Volume O2_WOOD=new Volume(.82,1.3,.72,1.025,1,10,ApplianceKind.OVEN);
    private static final Volume O3_WOOD=new Volume(1.8,2.08,1.32,.42,1.25,10,ApplianceKind.OVEN);
    private static final Volume O4_WOOD=new Volume(1.8,2.08,1,.42,1.25,10,ApplianceKind.OVEN);
    private static final Volume COMPACT_WOOD=new Volume(1.1,1.3,.52,.2125,1.2,10,ApplianceKind.OVEN);
    private ApplianceFireShape(){}
    public static Envelope envelope(ApplianceKind kind,int version){
        if(version<2||version>7)throw new IllegalArgumentException("Unknown appliance fire geometry");
        return kind==ApplianceKind.FIREPLACE?FP:version==2?O2:version==3?O3:version==4?O4:COMPACT;
    }
    public static Volume woodVolume(ApplianceKind kind,int version){
        envelope(kind,version);
        return kind==ApplianceKind.FIREPLACE?FP_WOOD:version==2?O2_WOOD:version==3?O3_WOOD:version==4?O4_WOOD:COMPACT_WOOD;
    }
    /** Any positive live fraction has a readable low fire. This never changes its heat/level. */
    public static Volume volume(ApplianceKind kind,int version,double intensity){
        var e=envelope(kind,version);double level=Double.isFinite(intensity)?Math.max(0,Math.min(10,intensity)):0;
        double visual=level>0?Math.max(1,level):0;
        double lowW,midW,highW,lowD,midD,highD,lowH,midH,highH,lift,center;
        if(kind==ApplianceKind.FIREPLACE){
            lowW=.45;midW=1.10;highW=1.85;lowD=.50;midD=.85;highD=1.25;
            lowH=.36;midH=.85;highH=1.18;lift=.14;center=.87;
        }else if(version>=5){
            lowW=.30;midW=.70;highW=1.10;lowD=.80;midD=1.05;highD=1.30;
            lowH=.20;midH=.32;highH=.45;lift=.075;center=1.15;
        }else if(version==2){
            lowW=.24;midW=.55;highW=.82;lowD=.75;midD=1;highD=1.30;
            lowH=.18;midH=.38;highH=.62;lift=.10;center=1.10;
        }else{
            lowW=.35;midW=.95;highW=1.80;lowD=.80;midD=1.20;highD=1.80;
            lowH=.22;midH=version==4?.45:.55;highH=version==4?.90:1.08;lift=.10;center=1.25;
        }
        // Linear bands give every reported level a useful change; density also changes
        // continuously. Separate profiles keep an oven compact instead of scaling a fireplace.
        double blend=visual<=5?(visual-1)/4:(visual-5)/5;
        double width=lerp(blend,visual<=5?lowW:midW,visual<=5?midW:highW);
        double depth=lerp(blend,visual<=5?lowD:midD,visual<=5?midD:highD);
        double height=lerp(blend,visual<=5?lowH:midH,visual<=5?midH:highH);
        if(level==0)width=depth=height=0;
        return new Volume(width,depth,height,e.floorY()+lift,center,visual,kind);
    }
    public static Point tonguePoint(Volume v,int tongue,int ring,int side,double time,double seed){
        double[] point=new double[3];writeTonguePoint(v,tongue,ring,side,time,seed,point,0);
        return new Point(point[0],point[1],point[2]);
    }
    /** Renderer writes to one reusable primitive buffer: no per-vertex Point allocations. */
    public static void writeTonguePoint(Volume v,int tongue,int ring,int side,double time,double seed,double[] points,int offset){
        double t=ring/(double)(RINGS-1),phase=seed+tongue*1.923+Math.PI*2*time/128;
        double strong=smooth((v.intensity()-5)/5);
        double travel=lerp(strong,Math.sin(phase*3-t*3+side*.5),Math.sin(phase*4-t*10+side*.5));
        double angle=side*Math.PI*2/SIDES+tongue*.37+(.05+.10*strong)*travel;
        double breakup=1-strong*(.10+.16*(.5+.5*Math.sin(phase*7-t*13+side*1.7)))*t*t;
        double taper=Math.pow(1-t,.65-.15*strong)*(.82+.18*Math.sin(Math.PI*t))*breakup;
        double motion=v.kind()==ApplianceKind.OVEN?.028:.040;
        double bendX=motion*travel*t,bendZ=motion*Math.cos(phase*3-t*(2+5*strong))*t;
        points[offset]=.5+v.width()*(X[tongue]+RADIUS[tongue]*taper*Math.cos(angle)+bendX);
        points[offset+2]=v.centerZ()+v.depth()*(Z[tongue]+RADIUS[tongue]*taper*Math.sin(angle)+bendZ);
        points[offset+1]=v.baseY()+v.height()*HEIGHT[tongue]*(.90+.10*Math.sin(phase*3-t*4))*t*tonguePresence(v,tongue,time,seed);
    }
    public static double tonguePresence(Volume v,int tongue,double time,double seed){return presence(v.kind(),v.intensity(),tongue,time,seed);}
    /** Kept as the fireplace query for existing visual callers. */
    public static double tonguePresence(double intensity,int tongue,double time,double seed){return presence(ApplianceKind.FIREPLACE,intensity,tongue,time,seed);}
    private static double presence(ApplianceKind kind,double intensity,int tongue,double time,double seed){
        if(!Double.isFinite(intensity)||intensity<=0)return 0;
        double level=Math.max(1,Math.min(10,intensity));
        double budget=3+(kind==ApplianceKind.OVEN?9:7)*(level-1)/9;
        double weight=smooth(budget-tongue);
        double phase=Math.PI*2*time/128+seed+tongue*1.923;
        // Three front tongues stay present throughout the cycle. Higher levels add layers;
        // an oven gains more tongues per unit width, rather than an oversized tall plume.
        return weight*(.82+.18*(.5+.5*Math.sin(phase*(kind==ApplianceKind.OVEN?4:3))));
    }
    public static double emberPulse(double intensity,double time,double seed){
        double phase=Math.PI*2*time/128+seed;
        double slow=.45+.26*Math.sin(phase)+.13*Math.sin(phase*3+seed);
        double active=.57+.22*Math.sin(phase*4+seed)+.17*Math.sin(phase*7-seed);
        return Math.max(0,Math.min(1,lerp(smooth((intensity-2)/7),slow,active)));
    }
    public static double smooth(double value){double t=Math.max(0,Math.min(1,value));return t*t*(3-2*t);}
    private static double lerp(double delta,double start,double end){return start+delta*(end-start);}
}
