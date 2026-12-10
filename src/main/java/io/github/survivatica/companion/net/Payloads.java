package io.github.survivatica.companion.net;

import io.netty.buffer.ByteBuf;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import io.github.survivatica.companion.compat.Compat;

/** The two custom payloads (one per direction); each carries one {@link Wire} chunk. */
public final class Payloads
{
    private static final int MAX_BYTES = Wire.CHUNK_SIZE + Wire.HEADER;

    public record ToServer(byte[] data) implements CustomPacketPayload
    {
        public static final Type<ToServer> TYPE = Compat.payloadType("to_server");
        public static final StreamCodec<ByteBuf, ToServer> CODEC = ByteBufCodecs.byteArray(MAX_BYTES).map(ToServer::new, ToServer::data);

        @Override
        public Type<ToServer> type()
        {
            return TYPE;
        }
    }

    public record ToClient(byte[] data) implements CustomPacketPayload
    {
        public static final Type<ToClient> TYPE = Compat.payloadType("to_client");
        public static final StreamCodec<ByteBuf, ToClient> CODEC = ByteBufCodecs.byteArray(MAX_BYTES).map(ToClient::new, ToClient::data);

        @Override
        public Type<ToClient> type()
        {
            return TYPE;
        }
    }

    private Payloads()
    {
    }

    public static void register()
    {
        PayloadTypeRegistry.playC2S().register(ToServer.TYPE, ToServer.CODEC);
        PayloadTypeRegistry.playS2C().register(ToClient.TYPE, ToClient.CODEC);
    }
}
