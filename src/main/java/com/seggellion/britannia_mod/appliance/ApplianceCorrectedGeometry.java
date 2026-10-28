package com.seggellion.britannia_mod.appliance;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.*;

/** Packaged physical authority; earlier installation geometries remain immutable. */
public final class ApplianceCorrectedGeometry {
    public static final int VERSION=7;
    public record Vertex(double x,double y,double z,double u,double v) {}
    public record Face(String texture,List<Vertex> vertices,boolean shade){public Face{vertices=List.copyOf(vertices);}}
    public record Piece(List<AABB> boxes,List<Face> faces){public Piece{boxes=List.copyOf(boxes);faces=List.copyOf(faces);}}
    public record PlacedPiece(BlockPos offset,String piece) {}
    private static final JsonObject LEGACY=read(3);
    private static final JsonObject POLISH=read(4);
    private static final JsonObject COMPACT=read(5);
    private static final JsonObject DOME_JOIN=read(6);
    private static final JsonObject SOURCE=read(7);
    private static final Map<String,Piece> PIECES=pieces();
    private static final Map<String,VoxelShape> SHAPES=new ConcurrentHashMap<>();
    public static double maximumLocalY(String id){return id.startsWith("p7_")&&id.matches(".*_0_0_[01]")?2:1;}
    private static JsonObject read(int version){
        try(InputStream in=ApplianceCorrectedGeometry.class.getResourceAsStream("/assets/britannia_mod/appliance/geometry_v"+version+".json")){
            if(in==null)throw new IllegalStateException("Missing appliance geometry3");
            return JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();
        }catch(IOException e){throw new ExceptionInInitializerError(e);}
    }
    private static Map<String,Piece> pieces(){
        Map<String,Piece> out=new LinkedHashMap<>();
        for(JsonObject library:List.of(LEGACY,POLISH,COMPACT,DOME_JOIN,SOURCE))for(var row:library.getAsJsonObject("pieces").entrySet()){
            JsonObject p=row.getValue().getAsJsonObject();List<AABB> boxes=new ArrayList<>();List<Face> faces=new ArrayList<>();
            for(JsonElement e:p.getAsJsonArray("boxes")){JsonArray b=e.getAsJsonArray();double[] n=new double[6];for(int i=0;i<6;i++){n[i]=b.get(i).getAsDouble();if(!Double.isFinite(n[i])||n[i]<-1e-7||n[i]>(((i==1||i==4)?maximumLocalY(row.getKey()):1)+1e-7))throw new IllegalArgumentException("Unclipped box");}boxes.add(new AABB(n[0],n[1],n[2],n[3],n[4],n[5]));}
            for(JsonElement e:p.getAsJsonArray("faces")){JsonObject f=e.getAsJsonObject();List<Vertex> vs=new ArrayList<>();for(JsonElement q:f.getAsJsonArray("vertices")){JsonArray a=q.getAsJsonArray();vs.add(new Vertex(a.get(0).getAsDouble(),a.get(1).getAsDouble(),a.get(2).getAsDouble(),a.get(3).getAsDouble(),a.get(4).getAsDouble()));}if(vs.size()!=4)throw new IllegalArgumentException("Nonquad");faces.add(new Face(f.get("texture").getAsString(),vs,!f.has("shade")||f.get("shade").getAsBoolean()));}
            out.put(row.getKey(),new Piece(boxes,faces));
        }return Collections.unmodifiableMap(out);
    }
    public static Piece piece(String id){Piece p=PIECES.get(id);if(p==null)throw new IllegalArgumentException("Unknown appliance piece "+id);return p;}
    public static Set<String> pieceIds(){return PIECES.keySet();}
    private static JsonObject source(int version){return switch(version){case 3->LEGACY;case 4->POLISH;case 5->COMPACT;case 6->DOME_JOIN;case 7->SOURCE;default->throw new IllegalArgumentException("Unknown expanded geometry");};}
    public static BlockPos cavity(BlockPos root,Direction facing,int version){return ApplianceGeometry.world(root,facing,new BlockPos(0,version>=5?1:2,1));}
    public static BlockPos access(BlockPos root,Direction facing,int version){return ApplianceGeometry.world(root,facing,new BlockPos(0,version>=5?1:2,0));}
    public static BlockPos bakingSupport(BlockPos root,Direction facing,int version){return cavity(root,facing,version).below();}
    public static List<PlacedPiece> body(ApplianceKind kind){return body(kind,VERSION);}
    public static List<PlacedPiece> body(ApplianceKind kind,int version){return layout(source(version).getAsJsonObject("body").getAsJsonArray(kind.name().toLowerCase(Locale.ROOT)));}
    public static List<PlacedPiece> shaft(boolean terminal){return shaft(terminal,VERSION);}
    public static List<PlacedPiece> shaft(boolean terminal,int version){return layout(source(version).getAsJsonArray(terminal?"outlet":"shaft"));}
    public static List<PlacedPiece> profile(Direction localSlope){return profile(localSlope,VERSION);}
    public static List<PlacedPiece> profile(Direction localSlope,int version){JsonObject s=source(version);return layout(localSlope==null?s.getAsJsonArray("flat"):s.getAsJsonObject("slope").getAsJsonArray(localSlope.getSerializedName()));}
    public static List<PlacedPiece> lowRoof(ApplianceKind kind,Direction slope){return lowRoof(kind,slope,VERSION);}
    public static List<PlacedPiece> lowRoof(ApplianceKind kind,Direction slope,int version){return layout(source(version).getAsJsonObject("low_roof").getAsJsonObject(kind.name().toLowerCase(Locale.ROOT)).getAsJsonArray(slope==null?"flat":slope.getSerializedName()));}
    private static List<PlacedPiece> layout(JsonArray rows){List<PlacedPiece> out=new ArrayList<>();for(JsonElement e:rows){JsonObject r=e.getAsJsonObject();JsonArray p=r.getAsJsonArray("offset");String id=r.get("piece").getAsString();piece(id);out.add(new PlacedPiece(new BlockPos(p.get(0).getAsInt(),p.get(1).getAsInt(),p.get(2).getAsInt()),id));}return List.copyOf(out);}
    public static String rootPiece(ApplianceKind kind){return rootPiece(kind,VERSION);}
    public static String rootPiece(ApplianceKind kind,int version){return body(kind,version).stream().filter(p->p.offset().equals(BlockPos.ZERO)).findFirst().orElseThrow().piece();}
    public static VoxelShape shape(List<String> ids,Direction facing){
        return SHAPES.computeIfAbsent(String.join(";",ids)+"/"+facing,k->{VoxelShape result=Shapes.empty();for(String id:ids)for(AABB b:piece(id).boxes()){AABB r=rotate(b,facing);result=Shapes.or(result,Shapes.box(r.minX,r.minY,r.minZ,r.maxX,r.maxY,r.maxZ));}return result.optimize();});
    }
    public static AABB rotate(AABB b,Direction facing){return switch(facing){case EAST->new AABB(1-b.maxZ,b.minY,b.minX,1-b.minZ,b.maxY,b.maxX);case SOUTH->new AABB(1-b.maxX,b.minY,1-b.maxZ,1-b.minX,b.maxY,1-b.minZ);case WEST->new AABB(b.minZ,b.minY,1-b.maxX,b.maxZ,b.maxY,1-b.minX);default->b;};}
    private ApplianceCorrectedGeometry(){}
}
