package com.seggellion.britannia_mod.palm;

import com.mojang.blaze3d.vertex.PoseStack;
import com.seggellion.britannia_mod.BritanniaMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.HashMap;
import java.util.Map;

/** Coordinates the baked sections and the cosmetic display without changing the server's fruit state. */
@EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT)
final class CoconutHandoffClient {
    private record Release(BlockPos source, BlockEntity bakedMarker, Vec3 origin, BlockState body, long expires) {}
    private static final Map<Integer, Release> releases = new HashMap<>();
    private static final Map<BlockPos, BlockState> waitingForMesh = new HashMap<>();
    private static ClientLevel currentLevel;

    private CoconutHandoffClient() {}

    static void accept(CoconutHandoffPayload message) {
        var level = Minecraft.getInstance().level;
        useLevel(level);
        if (level == null || !level.hasChunkAt(message.pos())) return;
        var state = PalmBlocks.RESTING_COCONUT.get().form(message.facing(), 1);
        var pos = message.pos();
        if (message.landing()) {
            // Install the server's confirmed ground block and retire the flight in the same client task.
            level.setServerVerifiedBlockState(pos, state, 19);
            level.removeEntity(message.display(), Entity.RemovalReason.DISCARDED);
            releases.remove(message.display());
            waitingForMesh.put(pos, state);
        } else {
            var marker = level.getBlockEntity(pos);
            var origin = CoconutBlock.attachedCenter(pos, message.facing(), message.upper()).subtract(CoconutBlock.RESTING_CENTER);
            releases.put(message.display(), new Release(pos, marker, origin, state, level.getGameTime() + 12));
            level.setServerVerifiedBlockState(pos, Blocks.AIR.defaultBlockState(), 19);
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
        var mc = Minecraft.getInstance();
        var level = mc.level;
        useLevel(level);
        if (level == null || waitingForMesh.isEmpty() && releases.isEmpty()) return;
        releases.entrySet().removeIf(entry -> !level.hasChunkAt(entry.getValue().source)
                || level.getGameTime() >= entry.getValue().expires);
        waitingForMesh.entrySet().removeIf(entry -> !level.hasChunkAt(entry.getKey())
                || !level.getBlockState(entry.getKey()).equals(entry.getValue()));

        // The marker is part of the same compiled section as the baked coconut model.
        event.getLevelRenderer().iterateVisibleBlockEntities(marker -> {
            var pos = marker.getBlockPos();
            if (marker instanceof CoconutBlockEntity && waitingForMesh.containsKey(pos)
                    && level.getBlockEntity(pos) == marker) waitingForMesh.remove(pos);
        });
        if (waitingForMesh.isEmpty() && releases.isEmpty()) return;

        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        var layer = RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS);
        waitingForMesh.forEach((pos, state) -> draw(event, level, pos, Vec3.atLowerCornerOf(pos), state, camera, pose, buffers, layer));
        for (var release : releases.values()) {
            if (!inVisibleMesh(event.getLevelRenderer(), release.bakedMarker)) {
                draw(event, level, release.source, release.origin, release.body, camera, pose, buffers, layer);
            }
        }
        buffers.endBatch(layer);
    }

    private static void draw(RenderLevelStageEvent event, ClientLevel level, BlockPos pos, Vec3 origin,
                             BlockState state, Vec3 camera, PoseStack pose, MultiBufferSource buffers, RenderType layer) {
        if (Vec3.atCenterOf(pos).distanceToSqr(camera) > 64 * 64 || !event.getFrustum().isVisible(new AABB(pos))) return;
        pose.pushPose();
        pose.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, LevelRenderer.getLightColor(level, pos),
                OverlayTexture.NO_OVERLAY, ModelData.EMPTY, layer);
        pose.popPose();
    }

    private static boolean inVisibleMesh(LevelRenderer renderer, BlockEntity marker) {
        if (marker == null) return false;
        boolean[] found = {false};
        renderer.iterateVisibleBlockEntities(candidate -> {
            if (candidate == marker) found[0] = true;
        });
        return found[0];
    }

    private static void useLevel(ClientLevel level) {
        if (level != currentLevel) {
            waitingForMesh.clear();
            releases.clear();
            currentLevel = level;
        }
    }

    @EventBusSubscriber(modid = BritanniaMod.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Registration {
        @SubscribeEvent
        public static void register(EntityRenderersEvent.RegisterRenderers event) {
            // A compiled marker proves the section already contains the resting block mesh.
            event.registerBlockEntityRenderer(PalmBlocks.FRUIT_IDENTITY.get(),
                    context -> (marker, partialTick, pose, buffer, light, overlay) -> {});
            event.registerEntityRenderer(PalmBlocks.COCONUT_FALL.get(), FlightRenderer::new);
        }
    }

    private static final class FlightRenderer extends DisplayRenderer.BlockDisplayRenderer {
        FlightRenderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public void render(Display.BlockDisplay display, float yaw, float partialTick, PoseStack pose,
                           MultiBufferSource buffers, int light) {
            var release = releases.get(display.getId());
            if (release != null) {
                if (display.renderState() == null || display.blockRenderState() == null
                        || inVisibleMesh(Minecraft.getInstance().levelRenderer, release.bakedMarker)) return;
                releases.remove(display.getId());
            }
            super.render(display, yaw, partialTick, pose, buffers, light);
        }
    }
}
