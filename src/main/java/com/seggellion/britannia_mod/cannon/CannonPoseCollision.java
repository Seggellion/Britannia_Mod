package com.seggellion.britannia_mod.cannon;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

/** Role-aware source-cube enclosures on C03's 1/16-block grid; at most 64 cached poses. */
public final class CannonPoseCollision {
    private record Cube(int role,List<Vec3> vertices){}
    private record Key(Direction facing,CannonAim aim){}
    private record Frame(List<AABB> boxes,VoxelShape[] cells){}
    private static final List<Cube> SOURCE=read();
    private static final Map<Key,Frame> CACHE=new LinkedHashMap<>(64,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<Key,Frame> e){return size()>64;}
    };
    private CannonPoseCollision(){}
    private static List<Cube> read(){
        try(var stream=CannonPoseCollision.class.getResourceAsStream("/data/britannia_mod/cannon/collision-source.json")){
            if(stream==null)throw new IllegalStateException("Missing cannon collision source");
            var root=JsonParser.parseReader(new InputStreamReader(stream,StandardCharsets.UTF_8)).getAsJsonObject();
            if(root.get("schema").getAsInt()!=1)throw new IllegalStateException("Cannon collision source schema");var cubes=new ArrayList<Cube>();
            for(var raw:root.getAsJsonArray("cubes")){var row=raw.getAsJsonObject();int role=row.get("role").getAsInt();var points=new ArrayList<Vec3>();
                for(var v:row.getAsJsonArray("vertices")){var a=v.getAsJsonArray();points.add(new Vec3(a.get(0).getAsDouble(),a.get(1).getAsDouble(),a.get(2).getAsDouble()));}
                if(role<0||role>2||points.size()!=8)throw new IllegalStateException("Cannon collision cube");cubes.add(new Cube(role,List.copyOf(points)));
            }if(cubes.size()!=505)throw new IllegalStateException("Cannon collision source count");return List.copyOf(cubes);
        }catch(IOException e){throw new IllegalStateException("Cannot read cannon collision source",e);}
    }
    private static Vec3 point(Cube c,Vec3 p,CannonAim a){return c.role==0?p:CannonModelSpace.pose(p,a.yaw(),c.role==2?a.pitch():0);}
    private static AABB bounds(Cube c,CannonAim a){
        double x=Double.POSITIVE_INFINITY,y=x,z=x,X=Double.NEGATIVE_INFINITY,Y=X,Z=X;
        for(var v:c.vertices){var p=point(c,v,a);x=Math.min(x,p.x);y=Math.min(y,p.y);z=Math.min(z,p.z);X=Math.max(X,p.x);Y=Math.max(Y,p.y);Z=Math.max(Z,p.z);}
        return new AABB(x/16+1,y/16,z/16+2.25,X/16+1,Y/16,Z/16+2.25);
    }
    private static AABB quantize(AABB b){return new AABB(Math.floor(b.minX*16+1e-8)/16,Math.floor(b.minY*16+1e-8)/16,Math.floor(b.minZ*16+1e-8)/16,Math.ceil(b.maxX*16-1e-8)/16,Math.ceil(b.maxY*16-1e-8)/16,Math.ceil(b.maxZ*16-1e-8)/16);}
    public static List<AABB> boxes(Direction facing,CannonAim aim){return frame(facing,aim).boxes;}
    public static VoxelShape shape(Direction facing,int part,CannonAim aim){return frame(facing,aim).cells[part];}
    private static synchronized Frame frame(Direction facing,CannonAim aim){
        var key=new Key(facing,aim);var old=CACHE.get(key);if(old!=null)return old;
        var boxes=SOURCE.stream().map(c->CannonGeometry.worldBounds(BlockPos.ZERO,facing,quantize(bounds(c,aim)))).toList();
        var shapes=new VoxelShape[CannonGeometry.CELLS];
        for(int i=0;i<shapes.length;i++){var p=CannonGeometry.cell(BlockPos.ZERO,facing,i);var cell=new AABB(p);var s=Shapes.empty();
            for(var b:boxes)if(b.intersects(cell))s=Shapes.or(s,Shapes.create(b.intersect(cell).move(-p.getX(),-p.getY(),-p.getZ())));
            shapes[i]=s.optimize();
        }var result=new Frame(boxes,shapes);CACHE.put(key,result);return result;
    }
    /** Continuous one-axis, one-degree motion enclosure; arc sag is bounded before quantization. */
    public static List<AABB> swept(Direction facing,CannonAim from,CannonAim to){
        if(Math.abs(from.yaw()-to.yaw())+Math.abs(from.pitch()-to.pitch())!=1)throw new IllegalArgumentException("One-degree sweep required");
        var boxes=new ArrayList<AABB>();boolean yaw=from.yaw()!=to.yaw();
        for(var c:SOURCE){if(c.role==0||!yaw&&c.role==1)continue;
            double radius=0;for(var v:c.vertices){var p=point(c,v,from);radius=Math.max(radius,p.distanceTo(yaw?CannonModelSpace.YAW_PIVOT:CannonModelSpace.PITCH_PIVOT)/16);}
            double sag=radius*(1-Math.cos(Math.toRadians(.5)))+1e-9;
            var local=quantize(bounds(c,from).minmax(bounds(c,to)).inflate(sag));boxes.add(CannonGeometry.worldBounds(BlockPos.ZERO,facing,local));
        }return List.copyOf(boxes);
    }
}
