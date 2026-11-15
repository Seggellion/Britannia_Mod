package com.seggellion.britannia_mod.cannon;

import com.google.gson.*;
import com.seggellion.britannia_mod.cannon.pile.CannonPileGeometry;
import java.nio.file.*;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class CannonPileGeometryTest {
    private static final Path ROOT=Path.of(System.getProperty("britannia.projectDir"));
    @ParameterizedTest @ValueSource(ints={1,2,3,4})
    void allFourFacingsStayInsideOneCellWithCountSpecificPickingShape(int n){
        for(var facing:Direction.Plane.HORIZONTAL){var c=CannonPileGeometry.centers(n,facing);assertEquals(n,c.size());var shape=CannonPileGeometry.shape(n,facing);var box=shape.bounds();assertTrue(box.minX>=0&&box.maxX<=1&&box.minY>=0&&box.maxY<1&&box.minZ>=0&&box.maxZ<=1);
            for(var p:c)assertTrue(shape.toAabbs().stream().anyMatch(a->a.contains(p.scale(1.0/16))));
        }
    }
    @Test void fullPileHasThreeTouchingBaseBallsAndOneCenteredSupportedTop(){var c=CannonPileGeometry.centers(4,Direction.NORTH);for(int i=0;i<3;i++){assertEquals(1.6,c.get(i).y,1e-9);assertEquals(3.2,c.get(i).distanceTo(c.get(3)),1e-9);for(int j=i+1;j<3;j++)assertEquals(3.2,c.get(i).distanceTo(c.get(j)),1e-9);}assertEquals(8,c.get(3).x);assertEquals(8,c.get(3).z);assertEquals(c.subList(0,3),CannonPileGeometry.centers(3,Direction.NORTH));}
    @ParameterizedTest @ValueSource(ints={0,5,-1,64})void outOfContractCountsCannotProduceModels(int n){assertThrows(IllegalArgumentException.class,()->CannonPileGeometry.centers(n,Direction.NORTH));}
    @Test void verticalFacingIsRejected(){assertThrows(IllegalArgumentException.class,()->CannonPileGeometry.centers(1,Direction.UP));}
    @ParameterizedTest @ValueSource(ints={1,2,3,4})
    void authoredMeshCentersAndShapeAgree(int n)throws Exception{
        var manifest=JsonParser.parseString(Files.readString(ROOT.resolve("content/cannon/piles/manifest.json"))).getAsJsonObject();var centers=manifest.getAsJsonObject("states").getAsJsonObject(""+n).getAsJsonArray("centers");var code=CannonPileGeometry.centers(n,Direction.NORTH);
        for(int i=0;i<n;i++){var a=centers.get(i).getAsJsonArray();assertEquals(code.get(i).x,a.get(0).getAsDouble(),1e-8);assertEquals(code.get(i).y,a.get(1).getAsDouble(),1e-8);assertEquals(code.get(i).z,a.get(2).getAsDouble(),1e-8);}
        var model=JsonParser.parseString(Files.readString(ROOT.resolve("src/main/resources/assets/britannia_mod/models/block/cannonball_pile_"+n+".json"))).getAsJsonObject();assertEquals(manifest.getAsJsonObject("states").getAsJsonObject(""+n).get("elements").getAsInt(),model.getAsJsonArray("elements").size());
    }
    @Test void allSixteenBlockstateVariantsUseDedicatedCountModels()throws Exception{var variants=JsonParser.parseString(Files.readString(ROOT.resolve("src/main/resources/assets/britannia_mod/blockstates/cannonball_pile.json"))).getAsJsonObject().getAsJsonObject("variants");assertEquals(16,variants.size());for(int n=1;n<=4;n++)for(var d:Direction.Plane.HORIZONTAL)assertEquals("britannia_mod:block/cannonball_pile_"+n,variants.getAsJsonObject("count="+n+",facing="+d.getName()).get("model").getAsString());}
}
