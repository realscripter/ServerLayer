package io.github.realscripter.serverlayer;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

final class NetworkModClient {
    private static final long CHUNK_TIMEOUT = 5_000_000_000L;
    private static final int MAX_CHUNK_ATTEMPTS = 3;
    private Connection connection;
    private boolean offered;
    private boolean requested;
    private long deadline;
    private int chunkAttempts;
    private boolean requestPending;
    private Component status;
    private int statusUntil;
    private NetworkModWire.Download download;
    private NetworkModWire.Download downloaded;
    private java.util.concurrent.CompletableFuture<Prepared> preparation;
    private CachedPackage cache;
    private byte[] approvedOffer;
    private boolean prepareCached;
    private Connection preparingFor;
    private NetworkModRuntime runtime;
    private NetworkModImages images;
    private net.minecraft.client.multiplayer.ClientLevel world;
    private boolean worldObserved;
    private int ticks;

    static NetworkModClient install() {
        var client = new NetworkModClient();
        PayloadTypeRegistry.clientboundPlay().register(Payload.TYPE, Payload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(Payload.TYPE, Payload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(Payload.TYPE,
            (payload, context) -> client.receive(context.client(), context.player().connection, payload.bytes()));
        var menuKey = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(
            new net.minecraft.client.KeyMapping("key.serverlayer.network_menu",
                com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue(),
                net.minecraft.client.KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
            client.tick(minecraft);
            while (menuKey.consumeClick()) {
                if (minecraft.gui.screen() == null) client.openMenu(minecraft);
            }
        });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath("serverlayer", "network_mod_hud"), (graphics, delta) -> {
                Minecraft minecraft = Minecraft.getInstance();
                if (minecraft.gui.screen() != null) return;
                if (client.download != null && client.connection != null && client.connection.isConnected()) {
                    int center = graphics.guiWidth() / 2;
                    int width = Math.min(140, Math.max(0, graphics.guiWidth() - 12));
                    int left = center - width / 2;
                    int percent = client.download.percent();
                    graphics.centeredText(minecraft.font, Component.translatable("serverlayer.network.progress", percent),
                        center, 10, 0xFFFFFFFF);
                    graphics.fill(left, 23, left + width, 27, 0xD02A3038);
                    graphics.fill(left, 23, left + width * percent / 100, 27, 0xFF62D6A3);
                } else if (client.status != null && client.statusUntil - client.ticks > 0) {
                    graphics.centeredText(minecraft.font, client.status, graphics.guiWidth() / 2, 10, 0xFFFFAAAA);
                } else if (client.active(minecraft)) {
                    client.draw(graphics, graphics.guiWidth(), graphics.guiHeight(), false, -1, -1);
                }
            });
        ClientPlayConnectionEvents.DISCONNECT.register((listener, minecraft) -> {
            if (client.connection == listener.getConnection() && !client.connection.isConnected()) client.clear();
        });
        return client;
    }

    boolean active(Minecraft minecraft) {
        var listener = minecraft.getConnection();
        return runtime != null && listener != null && listener.getConnection() == connection
            && connection.isConnected();
    }

    void revoke(Minecraft minecraft) {
        if (!active(minecraft)) return;
        runtime = null;
        if (images != null) {
            images.close();
            images = null;
        }
        world = null;
        worldObserved = false;
        download = null;
        requestPending = false;
        minecraft.gui.setScreen(null);
    }

    boolean canOpenMenu(Minecraft minecraft) {
        return active(minecraft) && runtime.interactive();
    }

    void openMenu(Minecraft minecraft) {
        if (canOpenMenu(minecraft)) minecraft.gui.setScreen(new ModScreen());
    }

    boolean disconnect(Minecraft minecraft) {
        if (!active(minecraft)) return false;
        clear();
        minecraft.disconnectFromWorld(Component.translatable("connect.aborted"));
        return true;
    }

    private void draw(net.minecraft.client.gui.GuiGraphicsExtractor graphics, int width, int height, boolean menu, int pointerX, int pointerY) {
        if (runtime == null) return;
        graphics.enableScissor(0, 0, width, height);
        boolean customClip = false;
        boolean emptyClip = false;
        int opacity = 255;
        try {
            var font = Minecraft.getInstance().font;
            for (var command : runtime.frame(width, height, ticks, menu, pointerX, pointerY)) {
                if (command instanceof NetworkModRuntime.Clip clip) {
                    if (customClip) graphics.disableScissor();
                    customClip = false;
                    int left = Math.clamp(clip.left(), 0, width), top = Math.clamp(clip.top(), 0, height);
                    int right = Math.clamp(clip.right(), 0, width), bottom = Math.clamp(clip.bottom(), 0, height);
                    emptyClip = left >= right || top >= bottom;
                    if (!emptyClip) {
                        graphics.enableScissor(left, top, right, bottom);
                        customClip = true;
                    }
                    continue;
                }
                if (command instanceof NetworkModRuntime.ResetClip) {
                    if (customClip) graphics.disableScissor();
                    customClip = emptyClip = false;
                    continue;
                }
                if (command instanceof NetworkModRuntime.Opacity change) {
                    opacity = change.alpha();
                    continue;
                }
                if (emptyClip || opacity == 0) continue;
                switch (command) {
                    case NetworkModRuntime.Opacity ignored -> throw new AssertionError();
                    case NetworkModRuntime.Clip ignored -> throw new AssertionError();
                    case NetworkModRuntime.ResetClip ignored -> throw new AssertionError();
                    case NetworkModRuntime.Rectangle rect ->
                        graphics.fill(Math.clamp(rect.left(), 0, width), Math.clamp(rect.top(), 0, height),
                            Math.clamp(rect.right(), 0, width), Math.clamp(rect.bottom(), 0, height), withOpacity(rect.argb(), opacity));
                    case NetworkModRuntime.Gradient gradient -> {
                        int left = Math.clamp(gradient.left(), 0, width), top = Math.clamp(gradient.top(), 0, height);
                        int right = Math.clamp(gradient.right(), 0, width), bottom = Math.clamp(gradient.bottom(), 0, height);
                        if (left < right && top < bottom) {
                            graphics.fillGradient(left, top, right, bottom, withOpacity(gradient.topArgb(), opacity), withOpacity(gradient.bottomArgb(), opacity));
                        }
                    }
                    case NetworkModRuntime.Picture picture -> images.draw(graphics, picture, opacity);
                    case NetworkModRuntime.Text text -> {
                        if (text.x() >= 0 && text.x() < width && text.y() >= 0 && text.y() < height) {
                            graphics.text(font, font.plainSubstrByWidth(text.label(), width - text.x()),
                                text.x(), text.y(), withOpacity(text.argb(), opacity));
                        }
                    }
                }
            }
        } catch (RuntimeException | StackOverflowError failure) {
            stopRuntime(failure);
        } finally {
            if (customClip) graphics.disableScissor();
            graphics.disableScissor();
        }
    }

    private static int withOpacity(int argb, int opacity) {
        return (argb & 0xFFFFFF) | (((argb >>> 24) * opacity + 127) / 255 << 24);
    }

    private void stopRuntime(Throwable failure) {
        runtime = null;
        if (images != null) {
            images.close();
            images = null;
        }
        world = null;
        worldObserved = false;
        org.slf4j.LoggerFactory.getLogger("ServerLayer").warn("Stopped network mod", failure);
    }

    private final class ModScreen extends net.minecraft.client.gui.screens.Screen {
        ModScreen() { super(Component.translatable("key.serverlayer.network_menu")); }

        @Override protected void init() {
            int buttonWidth = Math.min(101, width);
            addRenderableWidget(net.minecraft.client.gui.components.Button.builder(
                Component.translatable("menu.disconnect"), button -> {
                    ServerLayerClient.disconnect(minecraft);
                }).bounds(width - buttonWidth, height - 23, buttonWidth, 20).build());
        }

        @Override public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor graphics,
                                                int x, int y, float tick) {
            int usableHeight = Math.max(0, height - 30);
            boolean inside = x >= 0 && x < width && y >= 0 && y < usableHeight;
            draw(graphics, width, usableHeight, true, inside ? x : -1, inside ? y : -1);
            super.extractRenderState(graphics, x, y, tick);
        }

        @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
            if (super.keyPressed(event)) return true;
            if (runtime == null || event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) return false;
            try {
                return runtime.keyPressed(event.key(), event.modifiers());
            } catch (RuntimeException | StackOverflowError failure) {
                stopRuntime(failure);
                return false;
            }
        }

        @Override public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
            if (super.mouseClicked(event, doubleClick)) return true;
            if (runtime == null || event.x() < 0 || event.x() >= width || event.y() < 0 || event.y() >= height - 30) return false;
            try {
                return runtime.click((int) event.x(), (int) event.y(), event.button());
            } catch (RuntimeException | StackOverflowError failure) {
                stopRuntime(failure);
                return false;
            }
        }

        @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
            if (super.mouseScrolled(x, y, horizontal, vertical)) return true;
            if (runtime == null || x < 0 || x >= width || y < 0 || y >= height - 30) return false;
            try {
                return runtime.scroll((int) x, (int) y, scrollDelta(horizontal), scrollDelta(vertical));
            } catch (RuntimeException | StackOverflowError failure) {
                stopRuntime(failure);
                return false;
            }
        }

        private int scrollDelta(double value) {
            return (int) Math.round(Math.clamp(value, -16.0, 16.0) * 1024);
        }

        @Override public void tick() {
            if (runtime == null) onClose();
        }

        @Override public boolean isPauseScreen() { return false; }
    }

    private void tick(Minecraft minecraft) {
        ticks++;
        var listener = minecraft.getConnection();
        if (listener == null) {
            if (connection != null && !connection.isConnected()) clear();
            else observeWorld(null);
            return;
        }
        if (connection != listener.getConnection()) {
            clear();
            connection = listener.getConnection();
        }
        prepareRuntime();
        observeWorld(minecraft.level);
        if (runtime != null && connection.isConnected()) {
            try {
                runtime.tick(ticks);
            } catch (RuntimeException | StackOverflowError failure) {
                stopRuntime(failure);
            }
        }
        if (!requested) {
            requested = true;
            send(NetworkModWire.offerRequest());
        }
        if (download != null && requestPending) {
            requestPending = false;
            requestChunk();
        } else if (download != null && System.nanoTime() - deadline >= 0) {
            if (chunkAttempts < MAX_CHUNK_ATTEMPTS) {
                requestChunk();
            } else {
                download = null;
                showStatus("serverlayer.network.timeout");
            }
        }
    }

    private void receive(Minecraft minecraft, net.minecraft.client.multiplayer.ClientPacketListener sender, byte[] bytes) {
        if (!requested || sender != minecraft.getConnection() || sender.getConnection() != connection
            || !connection.isConnected()) return;
        if (download != null) {
            if (!download.accept(bytes)) return;
            chunkAttempts = 0;
            if (download.complete()) {
                downloaded = download;
                download = null;
                showStatus("serverlayer.network.preparing");
            } else {
                requestPending = true;
            }
            return;
        }
        if (offered) return;
        int length;
        try {
            length = NetworkModWire.offeredLength(bytes);
        } catch (IllegalArgumentException invalid) {
            return;
        }
        offered = true;
        var expected = connection;
        var previous = minecraft.gui.screen();
        var server = minecraft.getCurrentServer();
        String address = server != null ? server.ip : String.valueOf(expected.getRemoteAddress());
        String fingerprint = NetworkModWire.offerFingerprint(bytes).substring(0, 12);
        minecraft.gui.setScreen(new ConfirmScreen(accepted -> {
            if (connection != expected || minecraft.getConnection() == null
                || minecraft.getConnection().getConnection() != expected) return;
            minecraft.gui.setScreen(previous);
            if (accepted && expected.isConnected()) {
                approvedOffer = bytes.clone();
                if (cache != null && java.util.Arrays.equals(cache.offer(), approvedOffer)) {
                    prepareCached = true;
                    showStatus("serverlayer.network.preparing");
                } else {
                    download = new NetworkModWire.Download(approvedOffer);
                    requestPending = true;
                }
            }
        }, Component.translatable("serverlayer.network.consent.title"),
            Component.translatable("serverlayer.network.consent.details", address,
                String.format(java.util.Locale.ROOT, "%.2f", length / 1048576.0), fingerprint),
            Component.translatable("serverlayer.network.consent.allow"),
            Component.translatable("serverlayer.network.consent.skip")));
    }

    private void observeWorld(net.minecraft.client.multiplayer.ClientLevel next) {
        if (runtime == null || (worldObserved && world == next)) return;
        try {
            if (worldObserved && world != null) runtime.worldChanged(false);
            if (!worldObserved || next != null) runtime.worldChanged(next != null);
            world = next;
            worldObserved = true;
        } catch (RuntimeException | StackOverflowError failure) {
            stopRuntime(failure);
        }
    }

    private void prepareRuntime() {
        if (preparation != null && preparation.isDone()) {
            try {
                if (preparingFor == connection && connection.isConnected()) {
                    Prepared prepared = preparation.join();
                    runtime = prepared.runtime();
                    images = prepared.images();
                    worldObserved = false;
                    cache = prepared.pack();
                    status = null;
                }
            } catch (java.util.concurrent.CompletionException failure) {
                showStatus("serverlayer.network.invalid");
                org.slf4j.LoggerFactory.getLogger("ServerLayer").warn("Rejected invalid network package", failure.getCause());
            } finally {
                preparation = null;
                preparingFor = null;
            }
        }
        if (preparation != null || (downloaded == null && !prepareCached)) return;
        var completed = downloaded;
        var offer = approvedOffer;
        var reusable = prepareCached ? cache : null;
        downloaded = null;
        prepareCached = false;
        preparingFor = connection;
        preparation = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try {
                CachedPackage pack = reusable == null
                    ? new CachedPackage(offer, NetworkModPackage.read(completed.finish())) : reusable;
                return new Prepared(pack, new NetworkModRuntime(pack.content()), new NetworkModImages(pack.content()));
            } catch (java.io.IOException failure) {
                throw new java.util.concurrent.CompletionException(failure);
            }
        });
    }

    private void requestChunk() {
        chunkAttempts++;
        deadline = System.nanoTime() + CHUNK_TIMEOUT;
        send(download.nextRequest());
    }

    private void send(byte[] payload) {
        if (connection != null && connection.isConnected()) {
            connection.send(ClientPlayNetworking.createServerboundPacket(new Payload(payload)));
        }
    }

    private void showStatus(String key) {
        status = Component.translatable(key);
        statusUntil = ticks + 100;
    }

    private void clear() {
        status = null;
        connection = null;
        requested = offered = requestPending = false;
        chunkAttempts = 0;
        download = null;
        downloaded = null;
        preparingFor = null;
        approvedOffer = null;
        prepareCached = false;
        runtime = null;
        if (images != null) {
            images.close();
            images = null;
        }
        world = null;
        worldObserved = false;
        ticks = 0;
    }

    private record CachedPackage(byte[] offer, NetworkModPackage content) {}
    private record Prepared(CachedPackage pack, NetworkModRuntime runtime, NetworkModImages images) {}

    private record Payload(byte[] bytes) implements CustomPacketPayload {
        private static final Type<Payload> TYPE = new Type<>(Identifier.parse(NetworkModWire.CHANNEL));
        private static final StreamCodec<FriendlyByteBuf, Payload> CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeBytes(payload.bytes),
            buffer -> {
                int size = buffer.readableBytes();
                if (size > NetworkModWire.CHUNK_BYTES + 37) {
                    buffer.skipBytes(size);
                    return new Payload(new byte[0]);
                }
                byte[] bytes = new byte[size];
                buffer.readBytes(bytes);
                return new Payload(bytes);
            });

        @Override public Type<Payload> type() { return TYPE; }
    }
}
