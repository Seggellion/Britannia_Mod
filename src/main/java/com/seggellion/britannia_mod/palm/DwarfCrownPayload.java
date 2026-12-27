package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.BritanniaMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** The last intermediate form can have exactly the same block states as a mature Dwarf Palmetto. */
@EventBusSubscriber(modid = BritanniaMod.MODID, bus = EventBusSubscriber.Bus.MOD)
record DwarfCrownPayload(BlockPos root, boolean mature) implements CustomPacketPayload {
    private static final Type<DwarfCrownPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "dwarf_crown"));
    private static final StreamCodec<RegistryFriendlyByteBuf, DwarfCrownPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, DwarfCrownPayload::root,
            ByteBufCodecs.BOOL, DwarfCrownPayload::mature,
            DwarfCrownPayload::new);

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(TYPE, CODEC,
                (message, context) -> MatureDwarfFanModels.update(message));
    }

    @Override
    public Type<DwarfCrownPayload> type() {
        return TYPE;
    }

    static void send(ServerLevel level, BlockPos root, boolean mature) {
        var message = new DwarfCrownPayload(root, mature);
        for (var player : level.getChunkSource().chunkMap.getPlayers(new ChunkPos(root), false)) {
            if (player.connection.hasChannel(TYPE)) PacketDistributor.sendToPlayer(player, message);
        }
    }

    @EventBusSubscriber(modid = BritanniaMod.MODID)
    static final class Watch {
        @SubscribeEvent
        public static void sent(net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent event) {
            var player = event.getPlayer();
            if (!player.connection.hasChannel(TYPE)) return;
            for (var section : event.getChunk().getSections()) {
                if (!section.maybeHas(state -> state.is(PalmBlocks.PALMETTO_BASE.get()))) continue;
                PalmWorld.get(event.getLevel()).forEachMatureDwarf(event.getPos(),
                        root -> PacketDistributor.sendToPlayer(player, new DwarfCrownPayload(root, true)));
                return;
            }
        }
    }
}
