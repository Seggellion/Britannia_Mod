package com.seggellion.britannia_mod.appliance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

/** Independent physical measurements of the packaged geometry3, without a level or player. */
class ApplianceCorrectedGeometryTest {
    private static final double EPSILON = 1e-7;
    private static final List<Direction> FACINGS = List.of(
            Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);

    @Test
    void lowerAndUpperOvenClearWidthsAreTwoBlocksInEveryFacing() {
        var layout = ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,3);
        for (Direction facing : FACINGS) {
            List<AABB> boxes = placedBoxes(layout, facing);
            var sample = localPoint(.5, 1.125, 1.25, facing);
            double lower = measuredWidth(boxes, sample, facing.getClockWise().getAxis());
            var upperSample = localPoint(.5, 2.5, 1.25, facing);
            double upper = measuredWidth(boxes, upperSample, facing.getClockWise().getAxis());
            assertEquals(2, lower, EPSILON, "lower opening was only widened visually: " + facing);
            assertEquals(2, upper, EPSILON, "upper usable width regressed: " + facing);
            assertEquals(upper, lower, EPSILON);
            // The visible grille ends at z=.15625; its conservative 1/16 collision grid ends
            // at z=.1875. Beyond that narrow front strip the complete lower interior is clear.
            AABB lowerInterior = rotatedBox(new AABB(-.5, .375, .1875, 1.5, 1.875, 2.5), facing);
            AABB contentVolume = rotatedBox(new AABB(-.5, 2, 0, 1.5, 3, 2), facing);
            assertClear(boxes, lowerInterior, "solid hidden lower firebox " + facing);
            assertClear(boxes, contentVolume, "occupied upper content volume " + facing);
        }
    }

    @Test
    void ovenContentAndAccessRemainRealUnownedCellsWithAFullSupportAtY2() {
        var layout = ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,3);
        for (Direction facing : FACINGS) {
            var occupied = new HashSet<BlockPos>();
            for (var row : layout) occupied.add(rotatedOffset(row.offset(), facing));
            assertFalse(occupied.contains(rotatedOffset(new BlockPos(0, 2, 0), facing)));
            assertFalse(occupied.contains(rotatedOffset(new BlockPos(0, 2, 1), facing)));
            var shelf = layout.stream().filter(row -> row.offset().equals(new BlockPos(0, 1, 1)))
                    .findFirst().orElseThrow();
            VoxelShape selection = ApplianceCorrectedGeometry.shape(List.of(shelf.piece()), facing);
            assertEquals(2, shelf.offset().getY() + selection.bounds().maxY, EPSILON);
            assertFalse(Shapes.joinIsNotEmpty(Shapes.block(), selection.getFaceShape(Direction.UP), BooleanOp.ONLY_FIRST),
                    "cake/pot support has a missing top face: " + facing);
        }
    }

    @Test
    void grilleIsRealNarrowGeometryRatherThanAnInvisibleSolidDoor() {
        List<AABB> boxes = placedBoxes(ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,3), Direction.NORTH);
        assertTrue(boxes.stream().anyMatch(box -> box.contains(.15625, 1, .09)), "expected an actual thin grille bar");
        assertFalse(boxes.stream().anyMatch(box -> box.contains(.25, 1, .09)), "gap between grille bars became solid");
        assertFalse(boxes.stream().anyMatch(box -> box.contains(.5, 1, 1)), "firebox interior became a full cube");
    }

    @Test
    void projectingFireplaceHearthIsThreeWideHalfForwardAndQuarterThickInEveryFacing() {
        var hearth = ApplianceCorrectedGeometry.body(ApplianceKind.FIREPLACE,3).stream()
                .filter(row -> row.offset().getY() == 0 && row.offset().getZ() == -1).toList();
        assertEquals(3, hearth.size(), "front fragments must have their own real membership");
        for (Direction facing : FACINGS) {
            AABB actual = bounds(placedBoxes(hearth, facing));
            AABB expected = switch (facing) {
                case NORTH -> new AABB(-1, 0, -.5, 2, .25, 0);
                case EAST -> new AABB(1, 0, -1, 1.5, .25, 2);
                case SOUTH -> new AABB(-1, 0, 1, 2, .25, 1.5);
                case WEST -> new AABB(-.5, 0, -1, 0, .25, 2);
                default -> throw new AssertionError(facing);
            };
            assertBox(expected, actual);
            assertEquals(.25, actual.getYsize(), EPSILON);
            assertEquals(3, facing.getAxis() == Direction.Axis.Z ? actual.getXsize() : actual.getZsize(), EPSILON);
            assertEquals(.5, facing.getAxis() == Direction.Axis.Z ? actual.getZsize() : actual.getXsize(), EPSILON);
        }
    }

    @Test
    void shaftAndOutletHaveExactOneAndAHalfSquareBoundsAndAnOpenThreeQuarterThroat() {
        for (boolean terminal : new boolean[]{false, true}) for (Direction facing : FACINGS) {
            var layout = ApplianceCorrectedGeometry.shaft(terminal,3);
            assertEquals(9, layout.size());
            List<AABB> boxes = placedBoxes(layout, facing);
            assertBox(new AABB(-.25, 0, -.25, 1.25, 1, 1.25), bounds(boxes));
            assertClear(boxes, new AABB(.125, 0, .125, .875, 1, .875), "filled flue throat");
            double volume = boxes.stream().mapToDouble(box -> box.getXsize() * box.getYsize() * box.getZsize()).sum();
            assertEquals(1.5 * 1.5 - .75 * .75, volume, EPSILON,
                    "masonry wall volume differs from the intended hollow section");
            for (AABB box : boxes) {
                assertEquals(0, box.minY, EPSILON);
                assertEquals(1, box.maxY, EPSILON, "unequal wall top/raised rear panel");
            }
        }
    }

    @Test
    void terminalHasOnlyASameHeightOpenAnnulusWithoutLipLidCrownOrBottom() {
        var layout = ApplianceCorrectedGeometry.shaft(true,3);
        double topArea = 0;
        for (var row : layout) for (var face : ApplianceCorrectedGeometry.piece(row.piece()).faces()) {
            List<ApplianceCorrectedGeometry.Vertex> vertices = face.vertices();
            double minY = vertices.stream().mapToDouble(ApplianceCorrectedGeometry.Vertex::y).min().orElseThrow();
            double maxY = vertices.stream().mapToDouble(ApplianceCorrectedGeometry.Vertex::y).max().orElseThrow();
            assertTrue(minY >= -EPSILON && maxY <= 1 + EPSILON);
            if (Math.abs(maxY - minY) < EPSILON) {
                assertEquals(1, minY, EPSILON, "terminal acquired a floor or lower horizontal shelf");
                AABB top = faceBounds(face).move(row.offset());
                assertFalse(top.intersects(new AABB(.125, .999, .125, .875, 1.001, .875)), "top face caps the open throat");
                assertTrue(top.minX >= -.25 - EPSILON && top.maxX <= 1.25 + EPSILON
                        && top.minZ >= -.25 - EPSILON && top.maxZ <= 1.25 + EPSILON, "projecting terminal flange");
                topArea += top.getXsize() * top.getZsize();
            }
        }
        assertEquals(1.5 * 1.5 - .75 * .75, topArea, EPSILON);
        for (var row : ApplianceCorrectedGeometry.shaft(false,3)) {
            for (var face : ApplianceCorrectedGeometry.piece(row.piece()).faces()) {
                double minY = face.vertices().stream().mapToDouble(ApplianceCorrectedGeometry.Vertex::y).min().orElseThrow();
                double maxY = face.vertices().stream().mapToDouble(ApplianceCorrectedGeometry.Vertex::y).max().orElseThrow();
                assertTrue(maxY - minY > EPSILON, "buried repeated shaft end face would create a seam");
            }
        }
    }

    @Test
    void allPieceMeshesAndSelectionStayClippedToTheirOwnedCellInEveryRotation() {
        for (String id : ApplianceCorrectedGeometry.pieceIds()) {
            var piece = ApplianceCorrectedGeometry.piece(id);
            double maxY=id.startsWith("p7_")&&id.matches(".*_0_0_[01]")?2:1;
            assertFalse(piece.boxes().isEmpty());
            assertFalse(piece.faces().isEmpty());
            for (var face : piece.faces()) for (var vertex : face.vertices()) {
                assertTrue(Double.isFinite(vertex.x()) && Double.isFinite(vertex.y()) && Double.isFinite(vertex.z())
                        && Double.isFinite(vertex.u()) && Double.isFinite(vertex.v()), "nonfinite mesh vertex " + id);
                assertTrue(vertex.x() >= -EPSILON && vertex.x() <= 1 + EPSILON
                        && vertex.y() >= -EPSILON && vertex.y() <= maxY + EPSILON
                        && vertex.z() >= -EPSILON && vertex.z() <= 1 + EPSILON, "mesh escaped its owning cell " + id);
                assertTrue(piece.boxes().stream().anyMatch(box -> box.inflate(EPSILON)
                        .contains(vertex.x(), vertex.y(), vertex.z())), "visible mesh has no corresponding collision " + id);
            }
            for (Direction facing : FACINGS) {
                VoxelShape actual = ApplianceCorrectedGeometry.shape(List.of(id), facing);
                AABB selected = actual.bounds();
                assertTrue(selected.minX >= -EPSILON && selected.maxX <= 1 + EPSILON
                        && selected.minY >= -EPSILON && selected.maxY <= maxY + EPSILON
                        && selected.minZ >= -EPSILON && selected.maxZ <= 1 + EPSILON, "selection escaped cell " + id);
                VoxelShape expected = Shapes.empty();
                for (AABB box : piece.boxes()) expected = Shapes.or(expected, Shapes.create(rotatedBox(box, facing)));
                assertFalse(Shapes.joinIsNotEmpty(actual, expected, BooleanOp.NOT_SAME), "selection/collision diverged " + id);
            }
        }
    }

    @Test
    void flatAndAllSlopeProfilesKeepAContinuousBoundedCoreAcrossThreeCellRows() {
        List<List<ApplianceCorrectedGeometry.PlacedPiece>> profiles = new ArrayList<>();
        profiles.add(ApplianceCorrectedGeometry.profile(null,3));
        for (Direction slope : FACINGS) profiles.add(ApplianceCorrectedGeometry.profile(slope,3));
        for (var profile : profiles) {
            assertEquals(27, profile.size());
            var offsets = new HashSet<BlockPos>();
            for (var row : profile) {
                assertTrue(offsets.add(row.offset()), "duplicate physical profile membership");
                assertTrue(Math.abs(row.offset().getX()) <= 1 && Math.abs(row.offset().getY()) <= 1
                        && Math.abs(row.offset().getZ()) <= 1, "unbounded roof transition");
            }
            for (Direction facing : FACINGS) {
                VoxelShape actual = Shapes.empty();
                for (AABB box : placedBoxes(profile, facing)) actual = Shapes.or(actual, Shapes.create(box));
                VoxelShape requiredCore = Shapes.empty();
                for (AABB box : placedBoxes(ApplianceCorrectedGeometry.shaft(false,3), facing)) {
                    requiredCore = Shapes.or(requiredCore, Shapes.box(box.minX, -1, box.minZ, box.maxX, 2, box.maxZ));
                }
                assertFalse(Shapes.joinIsNotEmpty(requiredCore, actual, BooleanOp.ONLY_FIRST),
                        "transition leaves a gap in the straight shaft at a mesh/cell seam");
            }
        }
    }

    @Test
    void bakingSupportUsesItsOwnSurfaceMaterialAtTheRealContentFloor() {
        boolean foundBakingSurface = false;
        for (var row : ApplianceCorrectedGeometry.body(ApplianceKind.OVEN,3)) {
            for (var face : ApplianceCorrectedGeometry.piece(row.piece()).faces()) {
                if (!face.texture().equals("baking_floor")) continue;
                for (var vertex : face.vertices()) assertEquals(2, row.offset().getY() + vertex.y(), EPSILON);
                foundBakingSurface = true;
            }
        }
        assertTrue(foundBakingSurface, "real content support still uses exterior masonry artwork");
    }

    @Test
    void lowRoofLayoutsOwnTheExactCombinedCellsOnceAndKeepTheRoot() {
        for (ApplianceKind kind : ApplianceKind.values()) for (Direction slope : slopes()) {
            var combined = ApplianceCorrectedGeometry.lowRoof(kind, slope,3);
            var expected = new HashSet<BlockPos>();
            for (var row : ApplianceCorrectedGeometry.body(kind,3)) expected.add(row.offset());
            for (var row : ApplianceCorrectedGeometry.profile(slope,3)) expected.add(row.offset().offset(0, 4, 1));
            var actual = new HashSet<BlockPos>();
            for (var row : combined) {
                assertTrue(actual.add(row.offset()), "body/profile collision was left as duplicate membership");
                assertTrue(row.offset().getY() >= 0 && row.offset().getY() <= 5);
                assertTrue(Math.abs(row.offset().getX()) <= 1
                        && row.offset().getZ() >= -1 && row.offset().getZ() <= 2);
                for (var face : ApplianceCorrectedGeometry.piece(row.piece()).faces()) for (var point : face.vertices()) {
                    assertTrue(point.x() >= -EPSILON && point.x() <= 1 + EPSILON
                            && point.y() >= -EPSILON && point.y() <= 1 + EPSILON
                            && point.z() >= -EPSILON && point.z() <= 1 + EPSILON, "unclipped low-roof mesh");
                }
            }
            assertEquals(expected, actual, "pre-union lost body/profile geometry cells");
            assertEquals(kind == ApplianceKind.OVEN ? 52 : 51, combined.size());
            assertTrue(actual.contains(BlockPos.ZERO), "pre-union lost the authoritative controller cell");
        }
    }

    @Test
    void lowRoofUnionsPreserveFloorHearthAndRealOvenContentInEveryFacing() {
        for (ApplianceKind kind : ApplianceKind.values()) for (Direction slope : slopes()) {
            var combined = ApplianceCorrectedGeometry.lowRoof(kind, slope,3);
            Map<BlockPos, String> merged = new HashMap<>();
            combined.forEach(row -> merged.put(row.offset(), row.piece()));
            for (Direction facing : FACINGS) {
                // Profile starts at root+3; every lower body/support/hearth cell must be exact.
                for (var body : ApplianceCorrectedGeometry.body(kind,3)) {
                    if (body.offset().getY() >= 3) continue;
                    assertTrue(merged.containsKey(body.offset()));
                    VoxelShape before = ApplianceCorrectedGeometry.shape(List.of(body.piece()), facing);
                    VoxelShape after = ApplianceCorrectedGeometry.shape(List.of(merged.get(body.offset())), facing);
                    assertFalse(Shapes.joinIsNotEmpty(before, after, BooleanOp.NOT_SAME),
                            "low-roof merge changed a lower floor/hearth/body cell " + kind + "/" + slope);
                }
                if (kind != ApplianceKind.OVEN) continue;
                var occupied = new HashSet<BlockPos>();
                combined.forEach(row -> occupied.add(rotatedOffset(row.offset(), facing)));
                assertFalse(occupied.contains(rotatedOffset(new BlockPos(0, 2, 0), facing)));
                assertFalse(occupied.contains(rotatedOffset(new BlockPos(0, 2, 1), facing)));
                List<AABB> boxes = placedBoxes(combined, facing);
                assertClear(boxes, rotatedBox(new AABB(-.5, 2, 0, 1.5, 3, 2), facing),
                        "low roof occupied the two-block content volume");
                assertEquals(2, measuredWidth(boxes, localPoint(.5, 2.5, 1.25, facing),
                        facing.getClockWise().getAxis()), EPSILON);
                var shelf = ApplianceCorrectedGeometry.shape(List.of(merged.get(new BlockPos(0, 1, 1))), facing);
                assertEquals(2, 1 + shelf.bounds().maxY, EPSILON);
                assertFalse(Shapes.joinIsNotEmpty(Shapes.block(), shelf.getFaceShape(Direction.UP), BooleanOp.ONLY_FIRST));
            }
        }
    }

    @Test
    void preunitedLowRoofSurfacesHaveNoPositiveAreaCoplanarOverlapInAnyFacing() {
        // Independent separating-axis check over complete world-positioned layouts, including
        // opposite normals and cell boundaries; the generator uses polygon clipping per piece.
        for (ApplianceKind kind : ApplianceKind.values()) for (Direction slope : slopes()) {
            for (Direction facing : FACINGS) {
                Map<String, List<PlanarFace>> planes = new HashMap<>();
                for (var row : ApplianceCorrectedGeometry.lowRoof(kind, slope,3)) {
                    for (var face : ApplianceCorrectedGeometry.piece(row.piece()).faces()) {
                        List<double[]> points = new ArrayList<>();
                        for (var point : face.vertices()) points.add(localPoint(row.offset().getX() + point.x(),
                                row.offset().getY() + point.y(), row.offset().getZ() + point.z(), facing));
                        PlanarFace current = planarFace(points);
                        String key = Math.round(current.normal()[0] * 1_000_000) + "/"
                                + Math.round(current.normal()[1] * 1_000_000) + "/"
                                + Math.round(current.normal()[2] * 1_000_000) + "/"
                                + Math.round(current.distance() * 1_000_000);
                        var existing = planes.computeIfAbsent(key, ignored -> new ArrayList<>());
                        for (PlanarFace other : existing) {
                            if (!coplanar(current, other)) continue;
                            assertFalse(positiveAreaOverlap(current, other),
                                    "overlaid low-roof surface " + kind + "/" + slope + "/" + facing + " plane=" + key);
                        }
                        existing.add(current);
                    }
                }
            }
        }
    }

    private record PlanarFace(List<double[]> points, double[] normal, double distance) {}

    private static List<Direction> slopes() {
        List<Direction> slopes = new ArrayList<>();
        slopes.add(null);
        slopes.addAll(FACINGS);
        return slopes;
    }

    private static PlanarFace planarFace(List<double[]> points) {
        double[] normal = new double[3];
        for (int index = 0; index < points.size(); index++) {
            double[] a = points.get(index), b = points.get((index + 1) % points.size());
            normal[0] += a[1] * b[2] - a[2] * b[1];
            normal[1] += a[2] * b[0] - a[0] * b[2];
            normal[2] += a[0] * b[1] - a[1] * b[0];
        }
        double length = Math.sqrt(dot(normal, normal));
        assertTrue(length > EPSILON, "degenerate low-roof quad");
        for (int axis = 0; axis < 3; axis++) normal[axis] /= length;
        for (double component : normal) if (Math.abs(component) > EPSILON) {
            if (component < 0) for (int axis = 0; axis < 3; axis++) normal[axis] = -normal[axis];
            break;
        }
        return new PlanarFace(points, normal, dot(normal, points.getFirst()));
    }

    private static boolean coplanar(PlanarFace face, PlanarFace other) {
        for (double[] point : other.points()) if (Math.abs(dot(face.normal(), point) - face.distance()) > EPSILON) return false;
        return true;
    }

    private static boolean positiveAreaOverlap(PlanarFace first, PlanarFace second) {
        int drop = 0;
        for (int axis = 1; axis < 3; axis++) if (Math.abs(first.normal()[axis]) > Math.abs(first.normal()[drop])) drop = axis;
        int x = (drop + 1) % 3, y = (drop + 2) % 3;
        return noSeparatingEdge(first.points(), second.points(), x, y)
                && noSeparatingEdge(second.points(), first.points(), x, y);
    }

    private static boolean noSeparatingEdge(List<double[]> polygon, List<double[]> other, int x, int y) {
        for (int edge = 0; edge < polygon.size(); edge++) {
            double[] a = polygon.get(edge), b = polygon.get((edge + 1) % polygon.size());
            double axisX = b[y] - a[y], axisY = a[x] - b[x];
            double length = Math.hypot(axisX, axisY);
            if (length < EPSILON) continue;
            axisX /= length; axisY /= length;
            double minA = Double.POSITIVE_INFINITY, maxA = Double.NEGATIVE_INFINITY;
            double minB = Double.POSITIVE_INFINITY, maxB = Double.NEGATIVE_INFINITY;
            for (double[] point : polygon) {
                double projection = axisX * point[x] + axisY * point[y];
                minA = Math.min(minA, projection); maxA = Math.max(maxA, projection);
            }
            for (double[] point : other) {
                double projection = axisX * point[x] + axisY * point[y];
                minB = Math.min(minB, projection); maxB = Math.max(maxB, projection);
            }
            if (Math.min(maxA, maxB) - Math.max(minA, minB) <= EPSILON) return false;
        }
        return true;
    }

    private static double dot(double[] first, double[] second) {
        return first[0] * second[0] + first[1] * second[1] + first[2] * second[2];
    }

    private static List<AABB> placedBoxes(List<ApplianceCorrectedGeometry.PlacedPiece> layout, Direction facing) {
        List<AABB> result = new ArrayList<>();
        for (var row : layout) {
            BlockPos offset = rotatedOffset(row.offset(), facing);
            for (AABB box : ApplianceCorrectedGeometry.shape(List.of(row.piece()), facing).toAabbs()) {
                result.add(box.move(offset));
            }
        }
        return result;
    }

    private static BlockPos rotatedOffset(BlockPos point, Direction facing) {
        return switch (facing) {
            case EAST -> new BlockPos(-point.getZ(), point.getY(), point.getX());
            case SOUTH -> new BlockPos(-point.getX(), point.getY(), -point.getZ());
            case WEST -> new BlockPos(point.getZ(), point.getY(), -point.getX());
            default -> point;
        };
    }

    private static double[] localPoint(double x, double y, double z, Direction facing) {
        Direction right = facing.getClockWise(), back = facing.getOpposite();
        return new double[]{.5 + right.getStepX() * (x - .5) + back.getStepX() * (z - .5), y,
                .5 + right.getStepZ() * (x - .5) + back.getStepZ() * (z - .5)};
    }

    private static AABB rotatedBox(AABB box, Direction facing) {
        double[] first = localPoint(box.minX, box.minY, box.minZ, facing);
        double[] second = localPoint(box.maxX, box.maxY, box.maxZ, facing);
        return new AABB(Math.min(first[0], second[0]), first[1], Math.min(first[2], second[2]),
                Math.max(first[0], second[0]), second[1], Math.max(first[2], second[2]));
    }

    private static double measuredWidth(List<AABB> boxes, double[] center, Direction.Axis widthAxis) {
        double left = Double.NEGATIVE_INFINITY, right = Double.POSITIVE_INFINITY;
        for (AABB box : boxes) {
            double sideMinimum = widthAxis == Direction.Axis.X ? box.minZ : box.minX;
            double sideMaximum = widthAxis == Direction.Axis.X ? box.maxZ : box.maxX;
            double side = center[widthAxis == Direction.Axis.X ? 2 : 0];
            if (!(center[1] > box.minY && center[1] < box.maxY && side > sideMinimum && side < sideMaximum)) continue;
            double minimum = widthAxis == Direction.Axis.X ? box.minX : box.minZ;
            double maximum = widthAxis == Direction.Axis.X ? box.maxX : box.maxZ;
            double middle = center[widthAxis == Direction.Axis.X ? 0 : 2];
            assertFalse(minimum < middle && maximum > middle, "interior sample is solid");
            if (maximum <= middle) left = Math.max(left, maximum);
            if (minimum >= middle) right = Math.min(right, minimum);
        }
        assertTrue(Double.isFinite(left) && Double.isFinite(right), "opening has no real side jambs");
        return right - left;
    }

    private static AABB bounds(List<AABB> boxes) {
        assertFalse(boxes.isEmpty());
        AABB bounds = boxes.getFirst();
        for (int index = 1; index < boxes.size(); index++) bounds = bounds.minmax(boxes.get(index));
        return bounds;
    }

    private static AABB faceBounds(ApplianceCorrectedGeometry.Face face) {
        double minX = 1, minY = 1, minZ = 1, maxX = 0, maxY = 0, maxZ = 0;
        for (var vertex : face.vertices()) {
            minX = Math.min(minX, vertex.x()); maxX = Math.max(maxX, vertex.x());
            minY = Math.min(minY, vertex.y()); maxY = Math.max(maxY, vertex.y());
            minZ = Math.min(minZ, vertex.z()); maxZ = Math.max(maxZ, vertex.z());
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static void assertClear(List<AABB> boxes, AABB required, String reason) {
        assertFalse(boxes.stream().anyMatch(box -> box.intersects(required)), reason);
    }

    private static void assertBox(AABB expected, AABB actual) {
        assertEquals(expected.minX, actual.minX, EPSILON); assertEquals(expected.maxX, actual.maxX, EPSILON);
        assertEquals(expected.minY, actual.minY, EPSILON); assertEquals(expected.maxY, actual.maxY, EPSILON);
        assertEquals(expected.minZ, actual.minZ, EPSILON); assertEquals(expected.maxZ, actual.maxZ, EPSILON);
    }
}
