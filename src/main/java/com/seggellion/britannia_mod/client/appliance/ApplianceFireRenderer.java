package com.seggellion.britannia_mod.client.appliance;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.seggellion.britannia_mod.appliance.ApplianceBlockEntity;
import com.seggellion.britannia_mod.appliance.ApplianceKind;
import com.seggellion.britannia_mod.appliance.AppliancePartBlock;
import com.seggellion.britannia_mod.client.appliance.ApplianceFireShape.Envelope;
import com.seggellion.britannia_mod.client.appliance.ApplianceFireShape.Point;
import com.seggellion.britannia_mod.client.appliance.ApplianceFireShape.Volume;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/**
 * Root-owned, bounded wood/char/ember/fire meshes. Only fire and glowing ember faces are
 * fullbright. The block entity supplies render bounds; this renderer never draws chimney smoke.
 */
public final class ApplianceFireRenderer implements BlockEntityRenderer<ApplianceBlockEntity> {
    private static final ResourceLocation FIRE = texture("fire");
    private static final ResourceLocation DEPTH = texture("fire_depth");
    private static final ResourceLocation BARK = texture("log_bark");
    private static final ResourceLocation END = texture("log_end");
    private static final ResourceLocation COAL = texture("iron");
    private static final int LOG_SIDES = 6;
    private static final int COALS = 12;
    private final Map<ApplianceBlockEntity, ApplianceFireVisualState> visuals = new WeakHashMap<>();

    public ApplianceFireRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(ApplianceBlockEntity entity, float partialTick, PoseStack poses,
            MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (entity.isRemoved() || entity.getLevel() == null
                || !(entity.getBlockState().getBlock() instanceof AppliancePartBlock part)
                || entity.geometryVersion != 2 && entity.geometryVersion != 3) return;
        double units = entity.predictedFuelUnits(partialTick);
        boolean burning = entity.effectsBurning() && Double.isFinite(units) && units > 0;
        long tick = entity.getLevel().getGameTime();
        ApplianceFireVisualState visual = visuals.computeIfAbsent(entity,
                ignored -> new ApplianceFireVisualState(tick, units, burning));
        visual.update(tick, units, burning);
        double wood = visual.woodUnits(partialTick);
        double intensity = visual.intensity(partialTick);
        if (wood <= 0 && intensity <= 0) return;

        ApplianceKind kind = part.variant.kind();
        Envelope envelope = ApplianceFireShape.envelope(kind, entity.geometryVersion);
        Volume maximum = ApplianceFireShape.volume(kind, entity.geometryVersion, 10);
        var atlas = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        TextureAtlasSprite bark = atlas.apply(BARK), end = atlas.apply(END), coal = atlas.apply(COAL);
        TextureAtlasSprite fire = atlas.apply(FIRE), depth = atlas.apply(DEPTH);
        VertexConsumer opaque = buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        double time = tick + Math.max(0, Math.min(1, partialTick));
        double seed = phase(entity.getBlockPos().asLong());
        Direction facing = entity.getBlockState().getValue(AppliancePartBlock.FACING);
        poses.pushPose();
        try {
            poses.translate(.5, 0, .5);
            poses.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
            poses.translate(-.5, 0, -.5);
            PoseStack.Pose pose = poses.last();
            boolean usedCurrentUnit = entity.fuel.currentFuelTicks() > 0;
            if (wood > 0) {
                double charAmount = usedCurrentUnit ? .20 + .62 * (1 - wood / 10) : 0;
                wood(pose, opaque, bark, end, envelope, maximum, wood, charAmount, packedLight, packedOverlay);
                if (usedCurrentUnit) coals(pose, opaque, coal, fire, depth, envelope,
                        maximum, wood, burning, time, seed, packedLight, packedOverlay);
            }
            if (burning && intensity > 0) flames(pose, opaque, fire, depth,
                    ApplianceFireShape.volume(kind, entity.geometryVersion, intensity), time, seed);
        } finally {
            poses.popPose();
        }
    }

    @Override
    public int getViewDistance() { return 64; }
    @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(ApplianceBlockEntity entity){return entity.getRenderBoundingBox();}

    private static void wood(PoseStack.Pose pose, VertexConsumer vertices,
            TextureAtlasSprite bark, TextureAtlasSprite end, Envelope envelope, Volume maximum,
            double units, double charAmount, int light, int overlay) {
        double strength = Math.sqrt(units / 10);
        double presence = Math.sqrt(Math.min(1, units));
        double width = maximum.width() * .96;
        double depth = maximum.depth() * .82;
        double length = width * (.25 + .75 * strength) * presence;
        double baseRadius = (.055 + .055 * strength) * presence;
        int color = gray(1 - charAmount * .80);
        // Three base logs have their lowest polygon vertex exactly on the real firebox floor.
        for (int log = 0; log < 3; log++) {
            double z = maximum.centerZ() + (log - 1) * depth * .22 * presence;
            log(pose, vertices, bark, end, .5, envelope.floorY() + baseRadius, z,
                    length * (log == 1 ? .95 : 1), baseRadius, (log - 1) * .075, color, light, overlay);
        }
        // Extra splits grow continuously rather than switching on whole logs at item thresholds.
        double second = ApplianceFireShape.smooth((units - 1) / 3);
        double secondRadius = (.045 + .050 * strength) * second;
        if (secondRadius > .00001) for (int log = 0; log < 2; log++) {
            double x = .5 + (log == 0 ? -1 : 1) * width * .19;
            log(pose, vertices, bark, end, x, envelope.floorY() + baseRadius * 2 + secondRadius,
                    maximum.centerZ(), depth * .76 * second, secondRadius,
                    Math.PI / 2 + (log == 0 ? -.10 : .09), color, light, overlay);
        }
        double crown = ApplianceFireShape.smooth((units - 4) / 6);
        double crownRadius = .07 * crown;
        if (crownRadius > .00001) log(pose, vertices, bark, end, .5,
                envelope.floorY() + baseRadius * 2 + secondRadius * 2 + crownRadius,
                maximum.centerZ(), width * .72, crownRadius, -.12, color, light, overlay);
    }

    private static void log(PoseStack.Pose pose, VertexConsumer vertices,
            TextureAtlasSprite bark, TextureAtlasSprite end, double centerX, double centerY,
            double centerZ, double length, double radius, double angle, int color, int light, int overlay) {
        double axisX = Math.cos(angle), axisZ = Math.sin(angle);
        Point[] left = new Point[LOG_SIDES], right = new Point[LOG_SIDES];
        for (int side = 0; side < LOG_SIDES; side++) {
            double around = Math.PI / 6 + side * Math.PI * 2 / LOG_SIDES;
            double across = Math.cos(around) * radius;
            double y = centerY + Math.sin(around) * radius;
            left[side] = new Point(centerX - axisX * length / 2 - axisZ * across,
                    y, centerZ - axisZ * length / 2 + axisX * across);
            right[side] = new Point(centerX + axisX * length / 2 - axisZ * across,
                    y, centerZ + axisZ * length / 2 + axisX * across);
        }
        Point leftCenter = new Point(centerX - axisX * length / 2, centerY, centerZ - axisZ * length / 2);
        Point rightCenter = new Point(centerX + axisX * length / 2, centerY, centerZ + axisZ * length / 2);
        for (int side = 0; side < LOG_SIDES; side++) {
            int next = (side + 1) % LOG_SIDES;
            quad(pose, vertices, bark, left[side], right[side], right[next], left[next],
                    0, side / (double) LOG_SIDES, 1, (side + 1) / (double) LOG_SIDES, color, light, overlay);
            endCap(pose, vertices, end, leftCenter, left[next], left[side], next, side, color, light, overlay);
            endCap(pose, vertices, end, rightCenter, right[side], right[next], side, next, color, light, overlay);
        }
    }

    private static void coals(PoseStack.Pose pose, VertexConsumer vertices, TextureAtlasSprite coal,
            TextureAtlasSprite fire, TextureAtlasSprite depth, Envelope envelope, Volume maximum,
            double woodUnits, boolean burning, double time, double seed, int light, int overlay) {
        // The last active fraction still has a readable ember bed. Exact exhaustion bypasses
        // this entire pass; cold partial fuel gets no emissive floor or artificial afterburn.
        double presence = Math.sqrt(Math.min(1, burning ? Math.max(.25, woodUnits) : woodUnits));
        double strength = Math.sqrt(woodUnits / 10);
        double spread = (.35 + .65 * strength) * presence;
        for (int index = 0; index < COALS; index++) {
            double x = .5 + ((index % 4) / 3.0 - .5) * maximum.width() * .70 * spread;
            double z = maximum.centerZ() + ((index / 4) / 2.0 - .5) * maximum.depth() * .60 * spread;
            x += Math.sin(seed + index * 2.1) * .027 * presence;
            z += Math.cos(seed + index * 1.7) * .025 * presence;
            double radius = (.037 + .017 * (1 + Math.sin(index * 1.3 + seed)) / 2) * presence;
            double height = radius * (.48 + .17 * Math.cos(index + seed));
            Point center = new Point(x, envelope.floorY() + height, z);
            for (int side = 0; side < 6; side++) {
                double a = (side + .17) * Math.PI / 3, b = (side + 1.17) * Math.PI / 3;
                Point topA = new Point(x + Math.cos(a) * radius, center.y(), z + Math.sin(a) * radius);
                Point topB = new Point(x + Math.cos(b) * radius, center.y(), z + Math.sin(b) * radius);
                Point lowA = new Point(topA.x(), envelope.floorY(), topA.z());
                Point lowB = new Point(topB.x(), envelope.floorY(), topB.z());
                quad(pose, vertices, coal, lowA, lowB, topB, topA, 0, 0, 1, 1, 0xffb2a99f, light, overlay);
                triangle(pose, vertices, coal, center, topA, topB, 0xff9c938b, light, overlay);
                if (burning) {
                    double glow = .65 + .35 * Math.sin(time * .105 + index * 1.71 + seed);
                    int tint = 0xffff0000 | ((int) (90 + 85 * glow) << 8) | (int) (30 + 45 * glow);
                    Point glowCenter = new Point(x, center.y() + .002, z);
                    Point glowA = new Point(x + (topA.x() - x) * .79, center.y() + .002, z + (topA.z() - z) * .79);
                    Point glowB = new Point(x + (topB.x() - x) * .79, center.y() + .002, z + (topB.z() - z) * .79);
                    quad(pose, vertices, index % 2 == 0 ? fire : depth,
                            glowCenter, glowA, glowB, glowCenter, .25, .68, .75, .98,
                            tint, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                }
            }
        }
    }

    private static void flames(PoseStack.Pose pose, VertexConsumer vertices, TextureAtlasSprite fire,
            TextureAtlasSprite depth, Volume volume, double time, double seed) {
        for (int tongue = 0; tongue < ApplianceFireShape.TONGUES; tongue++) {
            TextureAtlasSprite sprite = tongue % 2 == 0 ? fire : depth;
            for (int ring = 0; ring < ApplianceFireShape.RINGS - 1; ring++) {
                double lower = ring / (double) (ApplianceFireShape.RINGS - 1);
                double upper = (ring + 1) / (double) (ApplianceFireShape.RINGS - 1);
                for (int side = 0; side < ApplianceFireShape.SIDES; side++) {
                    int next = (side + 1) % ApplianceFireShape.SIDES;
                    Point a = ApplianceFireShape.tonguePoint(volume, tongue, ring, side, time, seed);
                    Point b = ApplianceFireShape.tonguePoint(volume, tongue, ring, next, time, seed);
                    Point c = ApplianceFireShape.tonguePoint(volume, tongue, ring + 1, next, time, seed);
                    Point d = ApplianceFireShape.tonguePoint(volume, tongue, ring + 1, side, time, seed);
                    quad(pose, vertices, sprite, a, b, c, d,
                            side / (double) ApplianceFireShape.SIDES, 1 - lower,
                            (side + 1) / (double) ApplianceFireShape.SIDES, 1 - upper,
                            0xffffffff, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                }
            }
        }
    }

    private static void triangle(PoseStack.Pose pose, VertexConsumer vertices, TextureAtlasSprite sprite,
            Point center, Point a, Point b, int color, int light, int overlay) {
        quad(pose, vertices, sprite, center, a, b, center, 0, 0, 1, 1, color, light, overlay);
    }

    private static void endCap(PoseStack.Pose pose, VertexConsumer vertices, TextureAtlasSprite sprite,
            Point center, Point a, Point b, int firstSide, int secondSide, int color, int light, int overlay) {
        double ax = a.x() - center.x(), ay = a.y() - center.y(), az = a.z() - center.z();
        double bx = b.x() - center.x(), by = b.y() - center.y(), bz = b.z() - center.z();
        double nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length < 1e-10) return;
        nx /= length; ny /= length; nz /= length;
        double firstAngle = Math.PI / 6 + firstSide * Math.PI * 2 / LOG_SIDES;
        double secondAngle = Math.PI / 6 + secondSide * Math.PI * 2 / LOG_SIDES;
        vertex(pose, vertices, sprite, center, .5, .5, color, light, overlay, nx, ny, nz);
        vertex(pose, vertices, sprite, a, .5 + Math.cos(firstAngle) * .5,
                .5 + Math.sin(firstAngle) * .5, color, light, overlay, nx, ny, nz);
        vertex(pose, vertices, sprite, b, .5 + Math.cos(secondAngle) * .5,
                .5 + Math.sin(secondAngle) * .5, color, light, overlay, nx, ny, nz);
        vertex(pose, vertices, sprite, center, .5, .5, color, light, overlay, nx, ny, nz);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer vertices, TextureAtlasSprite sprite,
            Point a, Point b, Point c, Point d, double u0, double v0, double u1, double v1,
            int color, int light, int overlay) {
        double abX = b.x() - a.x(), abY = b.y() - a.y(), abZ = b.z() - a.z();
        double acX = c.x() - a.x(), acY = c.y() - a.y(), acZ = c.z() - a.z();
        double nx = abY * acZ - abZ * acY, ny = abZ * acX - abX * acZ, nz = abX * acY - abY * acX;
        double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length < 1e-10) { nx = 0; ny = 1; nz = 0; length = 1; }
        vertex(pose, vertices, sprite, a, u0, v0, color, light, overlay, nx / length, ny / length, nz / length);
        vertex(pose, vertices, sprite, b, u1, v0, color, light, overlay, nx / length, ny / length, nz / length);
        vertex(pose, vertices, sprite, c, u1, v1, color, light, overlay, nx / length, ny / length, nz / length);
        vertex(pose, vertices, sprite, d, u0, v1, color, light, overlay, nx / length, ny / length, nz / length);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer vertices, TextureAtlasSprite sprite,
            Point point, double u, double v, int color, int light, int overlay, double nx, double ny, double nz) {
        float atlasU = (float) (sprite.getU0() + u * (sprite.getU1() - sprite.getU0()));
        float atlasV = (float) (sprite.getV0() + v * (sprite.getV1() - sprite.getV0()));
        vertices.addVertex(pose, (float) point.x(), (float) point.y(), (float) point.z())
                .setColor(color).setUv(atlasU, atlasV).setOverlay(overlay).setLight(light)
                .setNormal(pose, (float) nx, (float) ny, (float) nz);
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath("britannia_mod", "block/appliance/" + name);
    }

    private static int gray(double amount) {
        int value = (int) Math.round(Math.max(0, Math.min(1, amount)) * 255);
        return 0xff000000 | value << 16 | value << 8 | value;
    }

    private static double phase(long position) {
        long mixed = position ^ position >>> 33;
        mixed *= 0xff51afd7ed558ccdl;
        mixed ^= mixed >>> 33;
        return (mixed & 0xffff) * (Math.PI * 2 / 65_536);
    }
}
