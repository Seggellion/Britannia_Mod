package com.seggellion.britannia_mod.cannon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** C01 source-art transform only. Angles here do not grant gameplay aiming permissions. */
public final class CannonModelSpace {
    public static final Vec3 PITCH_PIVOT = new Vec3(0, 20, -7);
    public static final Vec3 YAW_PIVOT = new Vec3(0, 12, -7);
    public static final Vec3 MUZZLE = new Vec3(0, 20, -35.8);
    public static final Vec3 BLOCK_ORIGIN = new Vec3(1, 0, 2.25);
    private CannonModelSpace() {}

    public static Vec3 pose(Vec3 source, double yawDegrees, double elevationDegrees) {
        finite(yawDegrees); finite(elevationDegrees);
        return rotateY(rotateX(source.subtract(PITCH_PIVOT), elevationDegrees).add(PITCH_PIVOT)
                .subtract(YAW_PIVOT), yawDegrees).add(YAW_PIVOT);
    }

    public static Vec3 world(BlockPos root, Direction facing, Vec3 source) {
        Vec3 local = source.scale(1.0 / 16).add(BLOCK_ORIGIN).subtract(.5, 0, .5);
        return cardinal(local, facing).add(root.getX() + .5, root.getY(), root.getZ() + .5);
    }

    public static Vec3 muzzle(BlockPos root, Direction facing, double yaw, double elevation) {
        return world(root, facing, pose(MUZZLE, yaw, elevation));
    }

    public static Vec3 forward(Direction facing, double yaw, double elevation) {
        finite(yaw); finite(elevation);
        return cardinal(rotateY(rotateX(new Vec3(0, 0, -1), elevation), yaw), facing);
    }

    public static Vec3 cardinal(Vec3 p, Direction facing) {
        return switch (facing) {
            case NORTH -> p;
            case EAST -> new Vec3(-p.z, p.y, p.x);
            case SOUTH -> new Vec3(-p.x, p.y, -p.z);
            case WEST -> new Vec3(p.z, p.y, -p.x);
            default -> throw new IllegalArgumentException("Horizontal cannon facing required");
        };
    }

    /** Conservative finite art frustum, deliberately includes elevated barrel and all facings. */
    public static AABB renderBounds(BlockPos root) {
        return new AABB(root).inflate(6, 4, 6);
    }

    private static Vec3 rotateX(Vec3 p, double degrees) {
        double c = Math.cos(Math.toRadians(degrees)), s = Math.sin(Math.toRadians(degrees));
        return new Vec3(p.x, c * p.y - s * p.z, s * p.y + c * p.z);
    }
    private static Vec3 rotateY(Vec3 p, double degrees) {
        double c = Math.cos(Math.toRadians(degrees)), s = Math.sin(Math.toRadians(degrees));
        return new Vec3(c * p.x + s * p.z, p.y, -s * p.x + c * p.z);
    }
    private static void finite(double angle) {
        if (!Double.isFinite(angle)) throw new IllegalArgumentException("Finite model pose required");
    }
}
