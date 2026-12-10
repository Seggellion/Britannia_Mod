package com.seggellion.britannia_mod.palm;

import com.seggellion.britannia_mod.BritanniaMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid = BritanniaMod.MODID, bus = EventBusSubscriber.Bus.MOD)
record CoconutHandoffPayload(BlockPos pos, int display, Direction facing, boolean landing, boolean upper)
        implements CustomPacketPayload {
    private static final Type<CoconutHandoffPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(BritanniaMod.MODID, "coconut_handoff"));
    private static final StreamCodec<RegistryFriendlyByteBuf, CoconutHandoffPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, CoconutHandoffPayload::pos,
            ByteBufCodecs.VAR_INT, CoconutHandoffPayload::display,
            Direction.STREAM_CODEC, CoconutHandoffPayload::facing,
            ByteBufCodecs.BOOL, CoconutHandoffPayload::landing,
            ByteBufCodecs.BOOL, CoconutHandoffPayload::upper,
            CoconutHandoffPayload::new);

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC,
                (message, context) -> CoconutHandoffClient.accept(message));
    }

    @Override
    public Type<CoconutHandoffPayload> type() {
        return TYPE;
    }
}
