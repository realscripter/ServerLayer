package io.github.realscripter.serverlayer;

import io.github.realscripter.serverlayer.api.Ui;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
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
    private static final Channel READY = new Channel(ContentWire.READY, 1);
    private static final Channel CONTENT = new Channel(ContentWire.CONTENT, ContentWire.CHUNK + 5);
    private static final Channel UI = new Channel(ContentWire.UI, 24_016);
    private static final Channel REFRESH = new Channel(ContentWire.REFRESH, 0);
    private static final Channel ACTION = new Channel(ContentWire.ACTION, 18);

    ClientContent(java.util.function.Supplier<Connection> active) {
        this.active = active;
        register(CONTENT, (minecraft, bytes) -> accept(minecraft, bytes));
        register(UI, (minecraft, bytes) -> acceptUi(bytes));
        register(REFRESH, (minecraft, bytes) -> {
            long now = System.nanoTime();
            if (bytes.length != 0 || !requested || (lastRefresh != 0 && now - lastRefresh < 1_000_000_000L)) return;
            lastRefresh = now;
            resetTransfer();
            reloading = true;
            if (minecraft.gui.screen() instanceof CanvasScreen) minecraft.gui.setScreen(null);
        });
        registerOutbound(READY);
        registerOutbound(ACTION);
        ProtectedControls.install(this);
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((minecraft, screen, width, height) -> {
            if (!(screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen)) return;
            net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((current, graphics, x, y, delta) -> {
                if (connected(minecraft) && !reloading && (!requested || !complete || data != null))
                    drawProgress(graphics, screen.getFont(), width, Math.max(28, height - 33));
            });
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void register(Channel channel, java.util.function.BiConsumer<Minecraft, byte[]> handler) {
        PayloadTypeRegistry.clientboundPlay().register(channel.type, channel.codec());
        ClientPlayNetworking.registerGlobalReceiver(channel.type, (payload, context) -> {
            Minecraft minecraft = context.client();
            if (connected(minecraft) && session == active.get()) handler.accept(minecraft, payload.bytes());
        });
    }

    private void registerOutbound(Channel channel) {
        PayloadTypeRegistry.serverboundPlay().register(channel.type, channel.codec());
    }

    boolean connected(Minecraft minecraft) {
        ClientPacketListener listener = minecraft.getConnection();
        return listener != null && listener.getConnection() == active.get() && listener.getConnection().isConnected();
    }

    boolean hideVanilla() { return hideVanilla; }
    void pauseOpened() { pendingUi = null; pendingToken = null; resumeUiAt = System.nanoTime() + 10_000_000_000L; }

    private void resetTransfer() {
        requested = complete = false;
        data = hash = null;
        packedUi = pendingUi = null;
        pendingToken = null;
        received = waitTicks = 0;
        loading = null;
        reloading = false;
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
        if (!requested && minecraft.player != null && minecraft.level != null &&
            (screen == null || (!reloading && screen instanceof net.minecraft.client.gui.screens.LevelLoadingScreen))) {
            requested = true;
            // Paper only sends plugin messages to channels the client declared in the play phase.
            var channels = java.util.List.of(Identifier.parse(ContentWire.CONTENT), Identifier.parse(ContentWire.UI),
                Identifier.parse(ContentWire.REFRESH));
            session.send(new ServerboundCustomPayloadPacket(new net.fabricmc.fabric.impl.networking.RegistrationPayload(
                net.fabricmc.fabric.impl.networking.RegistrationPayload.REGISTER, channels)));
            send(READY, new byte[] {1});
            if (reloading) {
                loading = new LoadingScreen();
                shownAt = System.nanoTime();
                minecraft.gui.setScreen(loading);
            }
        }
        if (requested && !complete && data == null && waitTicks > 0 && waitTicks % 10 == 0)
            send(READY, new byte[]{1});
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
        } catch (IOException | IllegalArgumentException | NoSuchAlgorithmException invalid) {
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

    private void action(UUID token, int id) {
        ByteBuffer body = ByteBuffer.allocate(18);
        ContentWire.putToken(body, token);
        send(ACTION, body.putShort((short) id).array());
    }

    private void send(Channel channel, byte[] data) {
        if (session != null && session.isConnected())
            session.send(new ServerboundCustomPayloadPacket(new Frame(channel.type, data)));
    }

    private void drawProgress(GuiGraphicsExtractor graphics, net.minecraft.client.gui.Font font, int width, int y) {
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

    private record Frame(Type<Frame> type, byte[] bytes) implements CustomPacketPayload { }

    private static final class Channel {
        private final CustomPacketPayload.Type<Frame> type;
        private final int max;
        Channel(String id, int max) {
            type = new CustomPacketPayload.Type<>(Identifier.parse(id));
            this.max = max;
        }
        StreamCodec<RegistryFriendlyByteBuf, Frame> codec() {
            return StreamCodec.of((buffer, frame) -> buffer.writeBytes(frame.bytes()), buffer -> {
                int size = buffer.readableBytes();
                if (size > max) throw new IllegalArgumentException("ServerLayer packet is too large");
                byte[] bytes = new byte[size];
                buffer.readBytes(bytes);
                return new Frame(type, bytes);
            });
        }
    }
}
