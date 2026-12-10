package com.seggellion.britannia_mod.bowlpreparation;

import com.seggellion.britannia_mod.BritanniaMod;
import com.seggellion.britannia_mod.palm.PalmCoconutSplit;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Carries the physical use-key release that vanilla omits when no item use is active. */
@EventBusSubscriber(modid = BritanniaMod.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class BowlEmptyingPressNetwork {
    private BowlEmptyingPressNetwork() {
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(
                ReleasePayload.TYPE,
                ReleasePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> handleRelease(payload, context.player())));
    }

    /** Server handler target kept separate so the rejected-press lifecycle is regression-testable. */
    public static void handleRelease(ReleasePayload payload, Player player) {
        BowlEmptyingPressState.release(player);
        PalmCoconutSplit.release(player);
    }

    public record ReleasePayload() implements CustomPacketPayload {
        public static final ReleasePayload INSTANCE = new ReleasePayload();
        public static final Type<ReleasePayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath(
                        BritanniaMod.MODID, "bowl_emptying_press_release"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ReleasePayload> STREAM_CODEC =
                StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
