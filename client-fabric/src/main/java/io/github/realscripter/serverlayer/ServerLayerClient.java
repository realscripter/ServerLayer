package io.github.realscripter.serverlayer;

import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public final class ServerLayerClient implements ClientModInitializer {
    private final AtomicReference<Connection> active = new AtomicReference<>();

    @Override public void onInitializeClient() {
        PayloadTypeRegistry.clientboundConfiguration().register(Challenge.TYPE, StreamCodec.of(
            (buf, frame) -> buf.writeBytes(frame.bytes()), buf -> new Challenge(read(buf))));
        PayloadTypeRegistry.serverboundConfiguration().register(Reply.TYPE, StreamCodec.of(
            (buf, frame) -> buf.writeBytes(frame.bytes()), buf -> new Reply(read(buf))));
        ClientConfigurationNetworking.registerGlobalReceiver(Challenge.TYPE, (packet, context) -> {
            Connection connection = context.packetContext().orElseThrow(PacketContext.CONNECTION);
            byte[] response;
            try {
                response = Protocol.reply(packet.bytes());
            } catch (IllegalArgumentException error) {
                connection.disconnect(Component.literal("ServerLayer\n\nThis server needs a different ServerLayer build.\nYour build: " + Protocol.VERSION + " · Minecraft " + Protocol.MINECRAFT + "\n\nAsk the server admin for the matching version."));
                return;
            }
            if (active.compareAndSet(null, connection))
                context.packetListener().send(new ServerboundCustomPayloadPacket(new Reply(response)));
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) ->
            active.compareAndSet(listener.getConnection(), null));
        KeyMapping exit = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.serverlayer.disconnect", GLFW.GLFW_KEY_F8, KeyMapping.Category.MULTIPLAYER));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Connection current = active.get();
            if (current != null && !current.isConnected()) active.compareAndSet(current, null);
            while (exit.consumeClick()) {
                Connection connection = active.getAndSet(null);
                if (connection != null) connection.disconnect(Component.literal("Disconnected with ServerLayer."));
            }
        });
    }

    private static byte[] read(FriendlyByteBuf buffer) {
        int length = buffer.readableBytes();
        if (length != Protocol.PACKET_SIZE) throw new IllegalArgumentException("Invalid ServerLayer payload size");
        byte[] bytes = new byte[Protocol.PACKET_SIZE];
        buffer.readBytes(bytes);
        return bytes;
    }

    private record Challenge(byte[] bytes) implements CustomPacketPayload {
        private static final Type<Challenge> TYPE = new Type<>(Identifier.parse(Protocol.CHALLENGE));
        @Override public Type<Challenge> type() { return TYPE; }
    }

    private record Reply(byte[] bytes) implements CustomPacketPayload {
        private static final Type<Reply> TYPE = new Type<>(Identifier.parse(Protocol.REPLY));
        @Override public Type<Reply> type() { return TYPE; }
    }
}
