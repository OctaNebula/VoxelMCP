package dev.octanebula.voxelmcp.net;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Packets for the screenshot tool. The server asks a client to capture its view; the client
 * answers with the PNG in chunks, since serverbound custom payloads are capped at 32 KiB.
 */
public final class ScreenshotPayloads {
    private ScreenshotPayloads() {}

    /** Serverbound payload limit is 32767 bytes; leave headroom for the fields. */
    public static final int CHUNK_BYTES = 30_000;

    /**
     * Server to client: render from a virtual camera at world (x, y, z) with the given yaw and
     * pitch, capture after {@code delayTicks}, scale to at most {@code maxWidth} pixels wide, optional FOV.
     */
    public record Request(int id, double x, double y, double z, float yaw, float pitch, int delayTicks, int maxWidth, int fov) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(net.minecraft.resources.Identifier.fromNamespaceAndPath("voxelmcp", "screenshot_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of(
                (buf, r) -> {
                    buf.writeVarInt(r.id());
                    buf.writeDouble(r.x());
                    buf.writeDouble(r.y());
                    buf.writeDouble(r.z());
                    buf.writeFloat(r.yaw());
                    buf.writeFloat(r.pitch());
                    buf.writeVarInt(r.delayTicks());
                    buf.writeVarInt(r.maxWidth());
                    buf.writeVarInt(r.fov());
                },
                buf -> new Request(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(), buf.readFloat(),
                        buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: one piece of the PNG. A chunk with {@code total == 0} carries an error message in {@code data}. */
    public record Chunk(int id, int index, int total, byte[] data) implements CustomPacketPayload {
        public static final Type<Chunk> TYPE = new Type<>(net.minecraft.resources.Identifier.fromNamespaceAndPath("voxelmcp", "screenshot_chunk"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Chunk> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Chunk::id,
                ByteBufCodecs.VAR_INT, Chunk::index,
                ByteBufCodecs.VAR_INT, Chunk::total,
                ByteBufCodecs.BYTE_ARRAY, Chunk::data,
                Chunk::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Registers both payload types; call once on both sides (common initializer). */
    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(Request.TYPE, Request.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Chunk.TYPE, Chunk.CODEC);
    }
}
