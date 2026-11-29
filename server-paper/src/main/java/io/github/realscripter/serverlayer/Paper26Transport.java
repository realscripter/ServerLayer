package io.github.realscripter.serverlayer;

import io.papermc.paper.connection.PlayerConfigurationConnection;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Paper 26.2 only. The public plugin message API sends only to pre-advertised channels. */
final class Paper26Transport {
    private final Field listener;
    private final Method send;
    private final Constructor<?> payload;
    private final Constructor<?> packet;
    private final Object channel;

    Paper26Transport() throws ReflectiveOperationException {
        Class<?> identifier = Class.forName("net.minecraft.resources.Identifier");
        Class<?> packetType = Class.forName("net.minecraft.network.protocol.Packet");
        Class<?> payloadType = Class.forName("net.minecraft.network.protocol.common.custom.CustomPacketPayload");
        Class<?> common = Class.forName("io.papermc.paper.connection.PaperCommonConnection");
        listener = common.getDeclaredField("packetListener");
        listener.setAccessible(true);
        send = Class.forName("net.minecraft.server.network.ServerCommonPacketListenerImpl").getMethod("send", packetType);
        payload = Class.forName("net.minecraft.network.protocol.common.custom.DiscardedPayload")
            .getConstructor(identifier, byte[].class);
        packet = Class.forName("net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket")
            .getConstructor(payloadType);
        channel = identifier.getMethod("parse", String.class).invoke(null, Protocol.CHALLENGE);
    }

    void send(PlayerConfigurationConnection connection, byte[] bytes) {
        try {
            send.invoke(listener.get(connection), packet.newInstance(payload.newInstance(channel, bytes)));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot send the configuration challenge", failure);
        }
    }
}
