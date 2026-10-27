package com.seggellion.britannia_mod.client.appliance;

import java.util.ArrayList;
import java.util.List;

/** Pure world-coordinate mapping, split at repeats before atlas sampling. Terrain bake only. */
public final class ApplianceMasonryUV {
    private ApplianceMasonryUV() {}
    public static int period(double scale) {
        int n=(int)Math.round(scale*100),d=100;
        if(n<100||n>400||Math.abs(n/100.0-scale)>1e-8)throw new IllegalArgumentException("Masonry scale");
        int a=n,b=d;while(b!=0){int r=a%b;a=b;b=r;}return n/a;
    }
    /** Each returned quad contains local xyz and tile-contained UV in model units0..16. */
    public static List<double[][]> map(double[][] xyz,double[] normal,int ox,int oy,int oz,double scale) {
        if(!(scale>=1&&scale<=4))throw new IllegalArgumentException("Masonry scale");
        int axis=Math.abs(normal[0])>Math.abs(normal[1])?0:1;
        if(Math.abs(normal[2])>Math.abs(normal[axis]))axis=2;
        List<double[]> polygon=new ArrayList<>();
        for(double[] p:xyz){
            double x=p[0]+ox,y=p[1]+oy,z=p[2]+oz;
            double u=axis==0?(normal[0]>0?-z:z):axis==1?x:normal[2]<0?x:-x;
            double v=axis==1?(normal[1]>0?z:-z):-y;
            polygon.add(new double[]{p[0],p[1],p[2],u/scale,v/scale});
        }
        double minU=polygon.stream().mapToDouble(p->p[3]).min().orElseThrow(),maxU=polygon.stream().mapToDouble(p->p[3]).max().orElseThrow();
        double minV=polygon.stream().mapToDouble(p->p[4]).min().orElseThrow(),maxV=polygon.stream().mapToDouble(p->p[4]).max().orElseThrow();
        List<double[][]> result=new ArrayList<>();
        int u0=(int)Math.floor(minU+1e-9),u1=(int)Math.floor(maxU-1e-9);
        int v0=(int)Math.floor(minV+1e-9),v1=(int)Math.floor(maxV-1e-9);
        if(u1<u0)u1=u0;if(v1<v0)v1=v0;
        if(u1-u0>2||v1-v0>2)throw new IllegalArgumentException("Unbounded UV bake");
        for(int u=u0;u<=u1;u++)for(int v=v0;v<=v1;v++){
            List<double[]> clipped=clip(clip(clip(clip(polygon,3,u,true),3,u+1,false),4,v,true),4,v+1,false);
            if(clipped.size()<3)continue;
            List<double[]> tile=new ArrayList<>();
            for(double[] p:clipped){double[] q=p.clone();q[3]=Math.max(0,Math.min(16,(q[3]-u)*16));q[4]=Math.max(0,Math.min(16,(q[4]-v)*16));tile.add(q);}
            if(tile.size()==4)result.add(tile.toArray(double[][]::new));
            else for(int i=1;i+1<tile.size();i++)result.add(new double[][]{tile.get(0),tile.get(i),tile.get(i+1),tile.get(i+1)});
        }
        return List.copyOf(result);
    }
    private static List<double[]> clip(List<double[]> polygon,int axis,double boundary,boolean above){
        List<double[]> out=new ArrayList<>();if(polygon.isEmpty())return out;
        double[] previous=polygon.getLast();double dp=(previous[axis]-boundary)*(above?1:-1);
        for(double[] p:polygon){double d=(p[axis]-boundary)*(above?1:-1);
            if((dp>=-1e-9)!=(d>=-1e-9)){double t=dp/(dp-d);double[] q=new double[5];for(int i=0;i<5;i++)q[i]=previous[i]+t*(p[i]-previous[i]);out.add(q);}
            if(d>=-1e-9)out.add(p);previous=p;dp=d;
        }return out;
    }
}
