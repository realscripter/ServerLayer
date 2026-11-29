package io.github.realscripter.serverlayer;

import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.cookie.ServerboundCookieResponsePacket;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public final class ServerLayerClient implements ClientModInitializer {
    private static final AtomicReference<Connection> ACTIVE = new AtomicReference<>();

    @Override public void onInitializeClient() {
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) ->
            ACTIVE.compareAndSet(listener.getConnection(), null));
        KeyMapping exit = KeyMappingHelper.registerKeyMapping(
            new KeyMapping("key.serverlayer.disconnect", GLFW.GLFW_KEY_F8, KeyMapping.Category.MULTIPLAYER));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Connection current = ACTIVE.get();
            if (current != null && !current.isConnected()) ACTIVE.compareAndSet(current, null);
            while (exit.consumeClick()) {
                Connection connection = ACTIVE.getAndSet(null);
                if (connection != null) connection.disconnect(Component.literal("Disconnected with ServerLayer."));
            }
        });
    }

    public static boolean answer(Identifier key, Connection connection) {
        if (!key.getNamespace().equals(Protocol.NAMESPACE)) return false;
        String path = key.getPath();
        if (!path.startsWith(Protocol.COOKIE_PREFIX)) return false;
        byte[] reply = null;
        try {
            String frame = path.substring(Protocol.COOKIE_PREFIX.length());
            if (frame.length() == Protocol.PACKET_SIZE * 2) {
                byte[] response = Protocol.reply(HexFormat.of().parseHex(frame));
                Connection current = ACTIVE.get();
                if (current != null && !current.isConnected()) ACTIVE.compareAndSet(current, null);
                if (ACTIVE.compareAndSet(null, connection)) reply = response;
            }
        } catch (IllegalArgumentException ignored) {
            // A short response distinguishes an incompatible mod from a vanilla client.
            reply = new byte[0];
        }
        connection.send(new ServerboundCookieResponsePacket(key, reply));
        return true;
    }
}
