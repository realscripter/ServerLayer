package io.github.realscripter.serverlayer;

import io.github.realscripter.serverlayer.api.Ui;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

final class ClientContent {
    private final java.util.function.Supplier<Connection> active;
    private Connection session;
    private boolean requested, complete, hideVanilla;
    private byte[] data, hash;
    private int received, waitTicks;
    private long shownAt;
    private LoadingScreen loading;
    private boolean reloading;
    private Ui packedUi;
    private Ui pendingUi;
    private UUID pendingToken;
    private long lastAutomaticOpen, resumeUiAt, lastRefresh;
    private byte[] uiFrame;
    private String hud = "";
    private int uiOffset;
    private long motionBlurUntil;
    private int motionBlurStrength;

    int motionBlurStrength(Minecraft minecraft) {
        return System.nanoTime() < motionBlurUntil && connected(minecraft) ? motionBlurStrength : 0;
    }

    ClientContent(java.util.function.Supplier<Connection> active) {
        this.active = active;
        ProtectedControls.install(this);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath(Protocol.NAMESPACE, "plugin_status"), (graphics, tick) -> {
                Minecraft minecraft = Minecraft.getInstance();
                if (hud.isEmpty() || minecraft.gui.screen() != null || !connected(minecraft)) return;
                int right = graphics.guiWidth() - 9;
                String label = minecraft.font.plainSubstrByWidth(hud, Math.max(1, right - 20));
                int left = right - minecraft.font.width(label);
                graphics.fill(left - 6, 8, right + 5, 25, 0xB5152129);
                graphics.fill(left - 6, 8, left - 4, 25, 0xFF67D69E);
                graphics.text(minecraft.font, label, left, 12, 0xFFE3FFEA);
            });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    void receive(Minecraft minecraft, Connection connection, String path, byte[] bytes) {
        if (session != connection || !connected(minecraft)) return;
        if (path.equals("content/motionblur")) {
            if (bytes.length != 5) return;
            var payload = ByteBuffer.wrap(bytes);
            int milliseconds = payload.getInt();
            int strength = payload.get();
            if (milliseconds < 250 || milliseconds > 30_000 || strength < 1 || strength > 5) return;
            motionBlurStrength = strength;
            motionBlurUntil = System.nanoTime() + milliseconds * 1_000_000L;
            return;
        }
        if (path.equals("content/hud")) {
            if (!complete || bytes.length > 144) return;
            String value = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
            if (value.length() <= 48 && value.codePoints().noneMatch(c -> Character.isISOControl(c) || c == 167))
                hud = value;
            return;
        }
        if (path.equals("content/content")) {
            accept(minecraft, bytes);
        } else if (path.equals("content/refresh")) {
            long now = System.nanoTime();
            if (bytes.length != 0 || !requested || (lastRefresh != 0 && now - lastRefresh < 1_000_000_000L)) return;
            lastRefresh = now;
            resetTransfer();
            reloading = true;
            if (minecraft.gui.screen() instanceof CanvasScreen) minecraft.gui.setScreen(null);
        } else if (path.startsWith("content/ui/") && path.length() <= 24) {
            String[] parts = path.split("/", -1);
            if (parts.length != 4) return;
            try {
                int offset = Integer.parseInt(parts[2]);
                int total = Integer.parseInt(parts[3]);
                if (total < 16 || total > 24_016 || offset < 0 || offset > total || bytes.length == 0 ||
                    bytes.length > ContentWire.CHUNK || bytes.length > total - offset) return;
                if (offset == 0) {
                    uiFrame = new byte[total];
                    uiOffset = 0;
                }
                if (uiFrame == null || uiFrame.length != total || uiOffset != offset) return;
                System.arraycopy(bytes, 0, uiFrame, offset, bytes.length);
                uiOffset += bytes.length;
                if (uiOffset == total) {
                    acceptUi(uiFrame);
                    uiFrame = null;
                }
            } catch (NumberFormatException ignored) { }
        }
    }

    boolean connected(Minecraft minecraft) {
        ClientPacketListener listener = minecraft.getConnection();
        return listener != null && listener.getConnection() == active.get() && listener.getConnection().isConnected();
    }

    boolean hideVanilla() { return hideVanilla; }
    void pauseOpened() { pendingUi = null; pendingToken = null; resumeUiAt = System.nanoTime() + 10_000_000_000L; }

    private void resetTransfer() {
        requested = complete = false;
        data = hash = uiFrame = null;
        uiOffset = 0;
        hud = "";
        motionBlurUntil = 0;
        packedUi = pendingUi = null;
        pendingToken = null;
        received = waitTicks = 0;
        loading = null;
        reloading = false;
    }

    boolean holdWorldScreen(Minecraft minecraft) {
        if (!connected(minecraft) || minecraft.player == null || minecraft.level == null) return false;
        if (session != active.get()) {
            resetTransfer();
            session = active.get();
            hideVanilla = false;
        }
        if (reloading) return false;
        if (!requested) {
            requested = true;
            send("ready");
        }
        return !complete && waitTicks < 40;
    }

    boolean drawingWorldContent(Minecraft minecraft) {
        return connected(minecraft) && requested && !complete && !reloading && waitTicks < 40;
    }

    private void tick(Minecraft minecraft) {
        if (!connected(minecraft)) {
            if (session != null) {
                resetTransfer();
                session = null;
                hideVanilla = false;
                lastAutomaticOpen = resumeUiAt = lastRefresh = 0;
            }
            return;
        }
        Connection current = active.get();
        if (session != current) {
            resetTransfer();
            session = current;
            hideVanilla = false;
        }
        var screen = minecraft.gui.screen();
        if (!requested && minecraft.player != null && minecraft.level != null && screen == null) {
            requested = true;
            send("ready");
            if (reloading) {
                loading = new LoadingScreen();
                shownAt = System.nanoTime();
                minecraft.gui.setScreen(loading);
            }
        }
        if (requested && !complete && data == null && waitTicks > 0 && waitTicks % 10 == 0)
            send("ready");
        if (requested && !complete && ++waitTicks > 400) {
            complete = true;
            data = null;
            if (minecraft.gui.screen() == loading) minecraft.gui.setScreen(null);
            return;
        }
        if (complete && minecraft.gui.screen() == loading && System.nanoTime() - shownAt >= 450_000_000L)
            minecraft.gui.setScreen(null);
        if (complete && (minecraft.gui.screen() == null || minecraft.gui.screen() instanceof CanvasScreen) && pendingUi != null) {
            if (System.nanoTime() - lastAutomaticOpen < 500_000_000L) { pendingUi = null; return; }
            UUID token = pendingToken;
            minecraft.gui.setScreen(new CanvasScreen(pendingUi, token == null ? null : id -> action(token, id)));
            lastAutomaticOpen = System.nanoTime();
            pendingUi = null;
            pendingToken = null;
        }
    }

    private void accept(Minecraft minecraft, byte[] bytes) {
        if (!requested || complete || bytes.length < 5) return;
        try {
            ByteBuffer packet = ByteBuffer.wrap(bytes);
            int type = packet.get();
            if (type == 0) {
                if (data != null || bytes.length != 1 + ContentWire.HEADER + 32) throw new IOException("Invalid manifest");
                int size = packet.getInt();
                int flags = Byte.toUnsignedInt(packet.get());
                if (size <= 0 || size > ContentWire.MAX || flags > 3) throw new IOException("Invalid manifest");
                data = new byte[size];
                hash = new byte[32];
                packet.get(hash);
                hideVanilla = (flags & 1) != 0;
                return;
            }
            if (type != 1 || data == null || packet.getInt() != received || !packet.hasRemaining()
                || packet.remaining() > ContentWire.CHUNK || packet.remaining() > data.length - received)
                throw new IOException("Invalid transfer");
            int length = packet.remaining();
            packet.get(data, received, length);
            received += length;
            if (received != data.length) return;
            if (!MessageDigest.isEqual(hash, MessageDigest.getInstance("SHA-256").digest(data)))
                throw new IOException("Invalid content hash");
            packedUi = ContentWire.decode(data);
            complete = true;
            org.slf4j.LoggerFactory.getLogger("ServerLayer").info("Loaded {} bytes of server content", received);
            send("loaded");
        } catch (IOException | IllegalArgumentException | NoSuchAlgorithmException invalid) {
            org.slf4j.LoggerFactory.getLogger("ServerLayer").warn("Rejected server content after {} bytes ({})", received, invalid.getClass().getSimpleName());
            complete = true;
            data = null;
            pendingUi = null;
            if (minecraft.gui.screen() == loading) minecraft.gui.setScreen(null);
        }
    }

    private void acceptUi(byte[] bytes) {
        if (!complete || packedUi == null || bytes.length < 16 || resumeUiAt - System.nanoTime() > 0) return;
        try {
            ByteBuffer packet = ByteBuffer.wrap(bytes);
            UUID token = ContentWire.readToken(packet);
            byte[] body = new byte[packet.remaining()];
            packet.get(body);
            pendingUi = body.length == 0 ? packedUi : ContentWire.decode(body);
            pendingToken = token;
        } catch (IOException | IllegalArgumentException ignored) { }
    }

    private void action(UUID token, int id) { send("action/" + token + "/" + id); }

    private void send(String path) {
        if (session != null && session.isConnected())
            session.send(new net.minecraft.network.protocol.common.ServerboundCustomClickActionPacket(
                Identifier.fromNamespaceAndPath(Protocol.NAMESPACE, path), java.util.Optional.empty()));
    }

    void drawProgress(GuiGraphicsExtractor graphics, net.minecraft.client.gui.Font font, int width, int y) {
        int bar = Math.min(200, Math.max(24, width - 32));
        int x = (width - bar) / 2;
        int total = data == null ? 0 : data.length;
        int filled = total == 0 ? 0 : bar * received / total;
        graphics.centeredText(font, complete && total > 0 ? "Server content loaded" : "Loading server content", width / 2, y - 12, 0xFFFFFFFF);
        graphics.fill(x, y, x + bar, y + 3, 0xFF343434);
        graphics.fill(x, y, x + filled, y + 3, 0xFFB0E3F3);
        String progress = total == 0 ? "Requesting server content..." :
            String.format(Locale.ROOT, "%.4f MB / %.4f MB", received / 1_000_000.0, total / 1_000_000.0);
        graphics.centeredText(font, progress, width / 2, y + 8, 0xFFD1D9E0);
    }

    private final class LoadingScreen extends ProtectedControls.ProtectedScreen {
        LoadingScreen() { super(Component.literal("Loading server content")); }

        @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
            drawProgress(graphics, font, width, height / 2);
            super.extractRenderState(graphics, mouseX, mouseY, tick);
        }
    }

}
