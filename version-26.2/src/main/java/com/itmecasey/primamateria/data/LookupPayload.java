package com.itmecasey.primamateria.data;

import com.itmecasey.barelycore.api.network.BarelyCorePayloads;
import com.itmecasey.primamateria.Ids;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
// core-bypass: CustomPacketPayload record required by BarelyCorePayloads
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** One frame of the recipe lookup, server to client, delivered through {@link BarelyCorePayloads}. */
// core-bypass: CustomPacketPayload record required by BarelyCorePayloads
public record LookupPayload(LookupWire.Frame frame) implements CustomPacketPayload {
    public static final Type<LookupPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Ids.MODID, "lookup"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LookupPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, p -> p.frame().sync(),
            ByteBufCodecs.VAR_INT, p -> p.frame().index(),
            ByteBufCodecs.VAR_INT, p -> p.frame().total(),
            ByteBufCodecs.byteArray(1 << 20), p -> p.frame().data(),
            (sync, index, total, data) -> new LookupPayload(new LookupWire.Frame(sync, index, total, data)));

    @Override
    // core-bypass: CustomPacketPayload interface method
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Registers the optional client-bound lookup channel on Barely Core. */
    public static void register() {
        BarelyCorePayloads.protocolVersion(Ids.MODID, "1");
        BarelyCorePayloads.optionalPlayToClient(TYPE, CODEC, (payload, player) -> LookupSync.receive(payload.frame()));
    }

    /** Sends the full recipe lookup to {@code player} when they run in a remote JVM. */
    public static void sendTo(ServerPlayer player) {
        LookupSync.send(player, frame -> BarelyCorePayloads.sendToPlayer(player, new LookupPayload(frame)));
    }
}
