package io.github.realscripter.serverlayer;

import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicReference;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.cookie.ServerboundCookieResponsePacket;
import net.minecraft.resources.Identifier;

public final class ServerLayerClient implements ClientModInitializer {
    private static final AtomicReference<Connection> ACTIVE = new AtomicReference<>();

    private static ClientContent content;
    private static NetworkModClient networkMods;
    private static net.minecraft.client.KeyMapping emergencyDisconnect;

    public static boolean handleEmergencyKey(net.minecraft.client.Minecraft minecraft, net.minecraft.client.input.KeyEvent key) {
        return emergencyDisconnect != null && emergencyDisconnect.matches(key)
            && !(minecraft.gui.screen() instanceof net.minecraft.client.gui.screens.options.controls.KeyBindsScreen)
            && disconnect(minecraft);
    }

    static NetworkModClient networkMods() { return networkMods; }

    static boolean disconnect(net.minecraft.client.Minecraft minecraft) {
        if (content == null || !content.connected(minecraft)) return networkMods != null && networkMods.disconnect(minecraft);
        content.terminateSession();
        ACTIVE.set(null);
        minecraft.disconnectFromWorld(net.minecraft.network.chat.Component.literal("Disconnected from ServerLayer."));
        return true;
    }

    @Override public void onInitializeClient() {
        var controls = net.minecraft.client.KeyMapping.Category.register(Identifier.fromNamespaceAndPath(Protocol.NAMESPACE, "controls"));
        emergencyDisconnect = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(
            new net.minecraft.client.KeyMapping("key.serverlayer.emergency_disconnect",
                com.mojang.blaze3d.platform.InputConstants.KEY_F9,
                controls));
        var contentOverview = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(
            new net.minecraft.client.KeyMapping("key.serverlayer.content_overview",
                com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue(),
                controls));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (contentOverview.consumeClick()) {
                if (content != null && content.connected(client)) ProtectedControls.openContentOverview(client, content);
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, client) ->
            ACTIVE.compareAndSet(listener.getConnection(), null));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Connection current = ACTIVE.get();
            if (current != null && !current.isConnected()) ACTIVE.compareAndSet(current, null);
        });
        content = new ClientContent(ACTIVE::get);
        networkMods = NetworkModClient.install();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(client -> ReleaseUpdates.start());
    }

    public static void backendConfigurationStarted(Connection connection) {
        if (ACTIVE.compareAndSet(connection, null) && content != null) content.clearBackendState();
    }

    public static int motionBlurStrength(net.minecraft.client.Minecraft minecraft) {
        return content == null ? 0 : content.motionBlurStrength(minecraft);
    }

    public static String loadingText(String english, String dutch) {
        return ClientContent.promptText(english, dutch);
    }

    public static boolean installingServerContent() {
        return content != null && content.installingResourcePack();
    }

    public static void disconnectDuringContentLoad() {
        Connection connection = ACTIVE.get();
        if (!installingServerContent() || connection == null) return;
        connection.disconnect(net.minecraft.network.chat.Component.translatable("connect.aborted"));
        connection.handleDisconnection();
    }

    public static void drawServerContent(net.minecraft.client.gui.GuiGraphicsExtractor graphics,
                                         net.minecraft.client.gui.Font font, int width, int height) {
        content.drawProgress(graphics, font, width, height / 2);
    }

    public static boolean configurationFrame(Identifier key, byte[] bytes, Connection connection) {
        String path = key.getPath();
        if (!key.getNamespace().equals(Protocol.NAMESPACE)
            || !(path.equals(ContentWire.CONFIG_OFFER) || path.equals(ContentWire.CONFIG_DETAILS)
                || path.equals(ContentWire.CONFIG_CHUNK))) return false;
        if (content != null && ACTIVE.get() == connection && bytes.length <= ContentWire.CHUNK + 5) {
            var minecraft = net.minecraft.client.Minecraft.getInstance();
            minecraft.execute(() -> content.configurationFrame(minecraft, connection, path, bytes));
        }
        return true;
    }

    public static boolean configurationRequest(Identifier key, Connection connection) {
        String path = key.getPath();
        if (!key.getNamespace().equals(Protocol.NAMESPACE) || !(path.equals(ContentWire.CONFIG_PROBE)
            || path.equals(ContentWire.CONFIG_FULL_PROBE) || path.equals(ContentWire.CONFIG_WINDOW)
            || path.equals(ContentWire.CONFIG_CACHE_PROBE) || path.equals(ContentWire.CONFIG_CACHE_DECISION)
            || path.equals(ContentWire.CONFIG_DECISION) || path.equals(ContentWire.CONFIG_RESULT))) return false;
        if (content != null && ACTIVE.get() == connection)
            net.minecraft.client.Minecraft.getInstance().execute(() -> content.configurationRequest(connection, key));
        return true;
    }

    public static boolean receive(Identifier key, byte[] bytes, Connection connection) {
        if (!key.getNamespace().equals(Protocol.NAMESPACE) || !key.getPath().startsWith("content/")) return false;
        if (content != null && ACTIVE.get() == connection && bytes.length <= ContentWire.CHUNK + 5) {
            var minecraft = net.minecraft.client.Minecraft.getInstance();
            minecraft.execute(() -> content.receive(minecraft, connection, key.getPath(), bytes));
        }
        return true;
    }

    public static boolean answerContent(Identifier key, Connection connection) {
        if (!key.getNamespace().equals(Protocol.NAMESPACE)) return false;
        String path = key.getPath();
        if (!path.startsWith("content/") || ACTIVE.get() != connection) return false;
        int separator = path.indexOf("/frame/");
        if (separator < 0 || separator > 24 || path.length() - separator - 7 > (ContentWire.CHUNK + 5) * 2) return false;
        try {
            byte[] frame = HexFormat.of().parseHex(path.substring(separator + 7));
            receive(Identifier.fromNamespaceAndPath(Protocol.NAMESPACE, path.substring(0, separator)), frame, connection);
        } catch (IllegalArgumentException invalid) {
            return false;
        }
        connection.send(new ServerboundCookieResponsePacket(key, null));
        return true;
    }

    public static boolean answer(Identifier key, Connection connection) {
        if (!key.getNamespace().equals(Protocol.NAMESPACE)) return false;
        String path = key.getPath();
        boolean proxy = path.startsWith(Protocol.PROXY_COOKIE_PREFIX);
        if (!proxy && !path.startsWith(Protocol.COOKIE_PREFIX)) return false;
        byte[] reply = null;
        try {
            String frame = path.substring((proxy ? Protocol.PROXY_COOKIE_PREFIX : Protocol.COOKIE_PREFIX).length());
            if (frame.length() == Protocol.PACKET_SIZE * 2) {
                byte[] response = Protocol.reply(HexFormat.of().parseHex(frame));
                Connection current = ACTIVE.get();
                if (current != null && !current.isConnected()) ACTIVE.compareAndSet(current, null);
                if (proxy || ACTIVE.compareAndSet(null, connection)) reply = response;
            }
        } catch (IllegalArgumentException ignored) {
            // A short response distinguishes an incompatible mod from a vanilla client.
            reply = new byte[0];
        }
        connection.send(new ServerboundCookieResponsePacket(key, reply));
        return true;
    }
}
