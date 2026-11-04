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
    // An opaque neutral atlas mask lets vertex tint produce actual orange heat. The dark
    // iron sprite remains the charcoal body; animated fire alpha cannot erase these spots.
    private static final ResourceLocation HOT_COAL = ResourceLocation.withDefaultNamespace("block/white_concrete");
    private static final int LOG_SIDES = 6;
    private static final int COALS = 12;
    private final Map<ApplianceBlockEntity, ApplianceFireVisualState> visuals = new WeakHashMap<>();
    private final double[] flamePoints = new double[ApplianceFireShape.RINGS * ApplianceFireShape.SIDES * 3];

    public ApplianceFireRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(ApplianceBlockEntity entity, float partialTick, PoseStack poses,
            MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (entity.isRemoved() || entity.getLevel() == null
                || !(entity.getBlockState().getBlock() instanceof AppliancePartBlock part)
                || entity.geometryVersion != 2 && entity.geometryVersion != 3 && entity.geometryVersion != 4 && entity.geometryVersion != 5 && entity.geometryVersion != 6 && entity.geometryVersion != 7) return;
        double units = entity.predictedFuelUnits(partialTick);
        boolean burning = entity.effectsBurning() && Double.isFinite(units) && units > 0;
        long tick = entity.getLevel().getGameTime();
        ApplianceFireVisualState visual = visuals.computeIfAbsent(entity,
                ignored -> new ApplianceFireVisualState(tick, units, burning,entity.woodUnits()));
        visual.update(tick, units, burning,entity.woodUnits());
        double wood = visual.woodUnits(partialTick);
        double intensity = visual.intensity(partialTick);
        if (wood <= 0 && intensity <= 0) return;

        ApplianceKind kind = part.variant.kind();
        Envelope envelope = ApplianceFireShape.envelope(kind, entity.geometryVersion);
        Volume maximum = ApplianceFireShape.woodVolume(kind, entity.geometryVersion);
        var atlas = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        TextureAtlasSprite bark = atlas.apply(BARK), end = atlas.apply(END), coal = atlas.apply(COAL);
        TextureAtlasSprite hotCoal = atlas.apply(HOT_COAL);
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
                if (usedCurrentUnit) charAmount = Math.max(charAmount,
                        .94 * (1 - ApplianceFireShape.smooth(wood - 1)));
                wood(pose, opaque, bark, end, hotCoal, envelope, maximum, wood, charAmount,
                        burning, time, seed, packedLight, packedOverlay);
                if (usedCurrentUnit) coals(pose, opaque, coal, hotCoal, envelope,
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
            TextureAtlasSprite bark, TextureAtlasSprite end, TextureAtlasSprite heat,
            Envelope envelope, Volume maximum, double units, double charAmount,
            boolean burning, double time, double seed, int light, int overlay) {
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
            if (burning) logCracks(pose, vertices, heat, envelope.floorY() + baseRadius, z,
                    length * (log == 1 ? .95 : 1), baseRadius, (log - 1) * .075,
                    time, seed + log * 2.7);
        }
        // Extra splits use the authoritative discrete wood count; only flames interpolate.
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
            TextureAtlasSprite heat, Envelope envelope, Volume maximum,
            double woodUnits, boolean burning, double time, double seed, int light, int overlay) {
        // The last active fraction still has a readable ember bed. Exact exhaustion bypasses
        // this entire pass; cold partial fuel gets no emissive floor or artificial afterburn.
        double presence = Math.sqrt(Math.min(1, burning ? Math.max(.25, woodUnits) : woodUnits));
        double strength = Math.sqrt(woodUnits / 10);
        double spread = (.35 + .65 * strength) * presence;
        for (int index = 0; index < COALS; index++) {
            double x = .5 + ((index % 4) / 3.0 - .5) * maximum.width() * .70 * spread;
            int row = index / 4;
            double z = row == 0 ? Math.max(envelope.frontZ() + .16, maximum.centerZ() - maximum.depth() * .42)
                    : maximum.centerZ() + (row == 1 ? -1 : 1) * maximum.depth() * .82 * .11;
            x += Math.sin(seed + index * 2.1) * .027 * presence;
            z += Math.cos(seed + index * 1.7) * .025 * presence;
            double radius = (.085 + .040 * (1 + Math.sin(index * 1.3 + seed)) / 2) * presence;
            // The oven's lower grille rail ends at floor+.0625. Grounded live nuggets rise
            // above it, including the final ember fraction, instead of hiding all heat below.
            double railClearance = envelope.floorY() > .3 ? .085 : .045;
            double height = burning ? Math.max(railClearance, radius * (.45 + .12 * Math.cos(index + seed)))
                    : radius * (.35 + .12 * Math.cos(index + seed));
            Point center = new Point(x, envelope.floorY() + height, z);
            Point[] rim = new Point[6];
            for (int side = 0; side < 6; side++) {
                double angle = (side + .17 + index * .31) * Math.PI / 3;
                double jagged = .77 + .23 * (.5 + .5 * Math.sin(seed + index * 2.3 + side * 1.77));
                rim[side] = new Point(x + Math.cos(angle) * radius * jagged,
                        envelope.floorY() + height * (.48 + .24 * (.5 + .5 * Math.cos(seed + index + side * 2.1))),
                        z + Math.sin(angle) * radius * jagged);
            }
            for (int side = 0; side < 6; side++) {
                Point topA = rim[side], topB = rim[(side + 1) % 6];
                Point lowA = new Point(x + (topA.x() - x) * .76, envelope.floorY(), z + (topA.z() - z) * .76);
                Point lowB = new Point(x + (topB.x() - x) * .76, envelope.floorY(), z + (topB.z() - z) * .76);
                quad(pose, vertices, coal, lowA, lowB, topB, topA, 0, 0, 1, 1, 0xffb2a99f, light, overlay);
                triangle(pose, vertices, coal, center, topA, topB, 0xff9c938b, light, overlay);
                if (burning && (side + index) % 3 != 0) {
                    int tint = emberColor(time, seed + index * 1.71,woodUnits);
                    Point glowCenter = new Point(x, center.y() + .002, z);
                    Point glowA = new Point(x + (topA.x() - x) * .72, center.y() + (topA.y() - center.y()) * .72 + .002, z + (topA.z() - z) * .72);
                    Point glowB = new Point(x + (topB.x() - x) * .66, center.y() + (topB.y() - center.y()) * .66 + .002, z + (topB.z() - z) * .66);
                    quad(pose, vertices, heat, glowCenter, glowA, glowB, glowCenter, .15, .15, .85, .85,
                            tint, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                    // Opaque hot patches on the coal facets remain visible from low front views,
                    // not only the top view that is hidden behind the grounded logs/grille.
                    Point edgeA = new Point(lowA.x() + (topA.x() - lowA.x()) * .4, envelope.floorY() + (topA.y() - envelope.floorY()) * .4, lowA.z() + (topA.z() - lowA.z()) * .4 - .001);
                    Point edgeB = new Point(lowB.x() + (topB.x() - lowB.x()) * .4, envelope.floorY() + (topB.y() - envelope.floorY()) * .4, lowB.z() + (topB.z() - lowB.z()) * .4 - .001);
                    // Broken triangular hot facets avoid a continuous bright band around a cylinder.
                    quad(pose, vertices, heat, edgeA, edgeB, topB, edgeA,
                            .2, .3, .8, .7, tint, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                }
            }
        }
    }

    private static void logCracks(PoseStack.Pose pose, VertexConsumer vertices, TextureAtlasSprite heat,
            double centerY, double centerZ, double length, double radius, double angle, double time, double seed) {
        double across = -Math.sqrt(3) * radius / 2 - .001;
        for (int crack = 0; crack < 4; crack++) {
            double along = ((crack + .5) / 4 - .5) * length * .82;
            double halfWidth = length * (.025 + .009 * Math.sin(seed + crack));
            double y = centerY + Math.sin(seed + crack * 1.7) * radius * .20;
            double height = radius * .24;
            Point a = logSurface(along - halfWidth, y - height / 2, across, centerZ, angle);
            Point b = logSurface(along + halfWidth, y - height / 3, across, centerZ, angle);
            Point c = logSurface(along + halfWidth * .72, y + height / 2, across, centerZ, angle);
            Point d = logSurface(along - halfWidth * .84, y + height / 3, across, centerZ, angle);
            quad(pose, vertices, heat, a, b, c, d, .2, .2, .8, .8,
                    emberColor(time, seed + crack * 1.3), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        }
    }

    private static Point logSurface(double along, double y, double across, double centerZ, double angle) {
        return new Point(.5 + Math.cos(angle) * along - Math.sin(angle) * across,
                y, centerZ + Math.sin(angle) * along + Math.cos(angle) * across);
    }

    private static int emberColor(double time, double seed) {
        return emberColor(time,seed,5);
    }
    private static int emberColor(double time,double seed,double intensity){
        double pulse = ApplianceFireShape.emberPulse(intensity,time,seed);
        return 0xffff0000 | ((int) (100 + 68 * pulse) << 8) | (int) (14 + 26 * pulse);
    }

    private void flames(PoseStack.Pose pose, VertexConsumer vertices, TextureAtlasSprite fire,
            TextureAtlasSprite depth, Volume volume, double time, double seed) {
        double strength=ApplianceFireShape.smooth((volume.intensity()-1)/9);
        double topV=volume.kind()==ApplianceKind.OVEN?.16+.14*strength:.10+.12*strength;
        double bottomV=.98;
        for(int tongue=0;tongue<ApplianceFireShape.TONGUES;tongue++){
            if(ApplianceFireShape.tonguePresence(volume,tongue,time,seed)<.003)continue;
            TextureAtlasSprite sprite=tongue%2==0?fire:depth;
            for(int ring=0;ring<ApplianceFireShape.RINGS;ring++)for(int side=0;side<ApplianceFireShape.SIDES;side++)
                ApplianceFireShape.writeTonguePoint(volume,tongue,ring,side,time,seed,flamePoints,(ring*ApplianceFireShape.SIDES+side)*3);
            for(int ring=0;ring<ApplianceFireShape.RINGS-1;ring++){
                double lower=ring/(double)(ApplianceFireShape.RINGS-1),upper=(ring+1)/(double)(ApplianceFireShape.RINGS-1);
                for(int side=0;side<ApplianceFireShape.SIDES;side++){
                    int next=(side+1)%ApplianceFireShape.SIDES;
                    flameQuad(pose,vertices,sprite,(ring*ApplianceFireShape.SIDES+side)*3,(ring*ApplianceFireShape.SIDES+next)*3,
                            ((ring+1)*ApplianceFireShape.SIDES+next)*3,((ring+1)*ApplianceFireShape.SIDES+side)*3,
                            side/(double)ApplianceFireShape.SIDES,bottomV-(bottomV-topV)*lower,
                            (side+1)/(double)ApplianceFireShape.SIDES,bottomV-(bottomV-topV)*upper);
                }
            }
        }
    }
    private void flameQuad(PoseStack.Pose pose,VertexConsumer vertices,TextureAtlasSprite sprite,
            int a,int b,int c,int d,double u0,double v0,double u1,double v1){
        double abX=flamePoints[b]-flamePoints[a],abY=flamePoints[b+1]-flamePoints[a+1],abZ=flamePoints[b+2]-flamePoints[a+2];
        double acX=flamePoints[c]-flamePoints[a],acY=flamePoints[c+1]-flamePoints[a+1],acZ=flamePoints[c+2]-flamePoints[a+2];
        double nx=abY*acZ-abZ*acY,ny=abZ*acX-abX*acZ,nz=abX*acY-abY*acX;
        double length=Math.sqrt(nx*nx+ny*ny+nz*nz);if(length<1e-10){nx=0;ny=1;nz=0;length=1;}
        nx/=length;ny/=length;nz/=length;
        flameVertex(pose,vertices,sprite,a,u0,v0,nx,ny,nz);flameVertex(pose,vertices,sprite,b,u1,v0,nx,ny,nz);
        flameVertex(pose,vertices,sprite,c,u1,v1,nx,ny,nz);flameVertex(pose,vertices,sprite,d,u0,v1,nx,ny,nz);
    }
    private void flameVertex(PoseStack.Pose pose,VertexConsumer vertices,TextureAtlasSprite sprite,int p,double u,double v,double nx,double ny,double nz){
        float atlasU=(float)(sprite.getU0()+u*(sprite.getU1()-sprite.getU0()));
        float atlasV=(float)(sprite.getV0()+v*(sprite.getV1()-sprite.getV0()));
        vertices.addVertex(pose,(float)flamePoints[p],(float)flamePoints[p+1],(float)flamePoints[p+2])
                .setColor(0xffffffff).setUv(atlasU,atlasV).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose,(float)nx,(float)ny,(float)nz);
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
