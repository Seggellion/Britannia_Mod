package com.seggellion.britannia_mod.cannon;

import com.google.gson.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Independent preservation and runtime/export contracts for the explicitly approved C01-R1 revision. */
class CannonGeometryRevisionTest {
    static final Path ROOT=Path.of(System.getProperty("britannia.projectDir"));
    static JsonObject read(String name)throws Exception{return JsonParser.parseString(Files.readString(ROOT.resolve(name))).getAsJsonObject();}
    static Map<String,JsonObject> elements(JsonObject source){var out=new LinkedHashMap<String,JsonObject>();for(var raw:source.getAsJsonArray("elements")){var c=raw.getAsJsonObject();assertNull(out.put(c.get("name").getAsString(),c));}return out;}
    static JsonObject before()throws Exception{return read("content/cannon/revisions/c01-baseline/content/cannon/cannon.bbmodel");}
    static JsonObject after()throws Exception{return read("content/cannon/cannon.bbmodel");}
    static boolean barrel(String n){return n.startsWith("barrel_shell_")||n.startsWith("reinforcing_band_")||n.startsWith("breech_")||n.startsWith("bore_recess_")||n.contains("_trunnion_")&&!n.endsWith("_cap")||n.equals("touchhole_boss");}
    @Test void neutralBarrelAxisMeetsUnchangedWheelTopWithinOneModelPixel()throws Exception{
        var e=elements(after());double top=e.get("left_iron_tyre_00").getAsJsonArray("to").get(1).getAsDouble();
        assertEquals(19.98,top,1e-9);assertEquals(20,CannonModelSpace.PITCH_PIVOT.y);assertEquals(.02,CannonModelSpace.PITCH_PIVOT.y-top,1e-9);assertTrue(Math.abs(CannonModelSpace.PITCH_PIVOT.y-top)<=1);
        assertEquals(17.5,e.get("left_cheek").getAsJsonArray("to").get(1).getAsDouble());assertEquals(13.5,e.get("left_cheek").getAsJsonArray("from").get(1).getAsDouble());
    }
    @Test void everyWheelAxleTrailAndLowerChassisElementIsExactlyPreserved()throws Exception{
        var old=elements(before());var now=elements(after());int checked=0;
        for(var entry:old.entrySet()){String n=entry.getKey();boolean fixed=n.contains("_wood_rim_")||n.contains("_iron_tyre_")||n.contains("_spoke_")||n.contains("_hub")||n.contains("_trail_")||Set.of("transverse_axle","axle_bed","rear_crosspiece","forward_crossmember").contains(n);if(fixed){assertEquals(entry.getValue(),now.get(n),n);checked++;}}
        assertEquals(134,checked);
    }
    @Test void completeBarrelTrunnionsAndVentHaveOnlySixPixelTranslation()throws Exception{
        var old=elements(before());var now=elements(after());int checked=0;
        for(var entry:old.entrySet())if(barrel(entry.getKey())){var expected=entry.getValue().deepCopy();for(String key:List.of("from","to","origin")){var a=expected.getAsJsonArray(key);a.set(1,new JsonPrimitive(a.get(1).getAsDouble()-6));}assertEquals(expected,now.get(entry.getKey()),entry.getKey());checked++;}
        assertEquals(329,checked);assertEquals(old.size(),now.size());assertEquals(505,now.size());
    }
    @Test void actualNativeExportPivotsMatchRuntimeWithoutOldHeightOffsets()throws Exception{
        var geo=read("src/main/resources/assets/britannia_mod/geo/cannon.geo.json");var bones=geo.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones");int count=0;var byName=new HashMap<String,JsonObject>();for(var raw:bones){var b=raw.getAsJsonObject();byName.put(b.get("name").getAsString(),b);if(b.has("cubes"))count+=b.getAsJsonArray("cubes").size();}
        assertEquals(16,bones.size());assertEquals(505,count);
        for(var entry:Map.of("barrel_pitch_pivot",CannonModelSpace.PITCH_PIVOT,"muzzle_socket",CannonModelSpace.MUZZLE,"aim_yaw",CannonModelSpace.YAW_PIVOT).entrySet()){var a=byName.get(entry.getKey()).getAsJsonArray("pivot");var p=entry.getValue();assertEquals(-p.x,a.get(0).getAsDouble(),.000011);assertEquals(p.y,a.get(1).getAsDouble(),.000011);assertEquals(p.z,a.get(2).getAsDouble(),.000011);}
    }
    @Test void wholeApprovedAimGridKeepsActualMuzzleAxisAndLoweredOrigin(){
        var root=new BlockPos(15,100,15);for(var f:Direction.Plane.HORIZONTAL)for(int yaw=-8;yaw<=8;yaw++)for(int elevation=0;elevation<=30;elevation++){
            double p=Math.toRadians(elevation),y=Math.toRadians(yaw);var expected=new Vec3(-28.8*Math.cos(p)*Math.sin(y),20+28.8*Math.sin(p),-7-28.8*Math.cos(p)*Math.cos(y));
            var muzzle=CannonModelSpace.muzzle(root,f,yaw,elevation);assertEquals(0,muzzle.distanceTo(CannonModelSpace.world(root,f,expected)),1e-9);
            var pivot=CannonModelSpace.world(root,f,CannonModelSpace.PITCH_PIVOT);assertEquals(0,muzzle.subtract(pivot).normalize().distanceTo(CannonModelSpace.forward(f,yaw,elevation)),1e-9);
        }
    }
    @Test void historicalArtManifestAndArchivedOriginalBytesRemainAuthentic()throws Exception{
        String base="content/cannon/revisions/c01-baseline/";var snapshot=read(base+"baseline.json");for(var entry:snapshot.getAsJsonObject("original_paths_sha256").entrySet()){var bytes=Files.readAllBytes(ROOT.resolve(base+entry.getKey()));assertEquals(entry.getValue().getAsString(),HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)),entry.getKey());}
        assertEquals(read(base+"content/cannon/art-manifest.json"),read("content/cannon/art-manifest.json"));
    }
    @Test void acceptedC07PileInventoryProtectionAndRecoverySourcesRemainUnchanged()throws Exception{
        var seals=read("content/cannon/revisions/c01-r1/protected-c07.json").getAsJsonObject("normalized_lf_sha256");assertEquals(41,seals.size());
        for(var entry:seals.entrySet()){String normalized=Files.readString(ROOT.resolve(entry.getKey())).replace("\r\n","\n");assertEquals(entry.getValue().getAsString(),HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(normalized.getBytes(java.nio.charset.StandardCharsets.UTF_8))),entry.getKey());}
    }
}
