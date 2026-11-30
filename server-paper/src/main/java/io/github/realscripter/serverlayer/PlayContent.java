package io.github.realscripter.serverlayer;

import io.github.realscripter.serverlayer.api.ServerLayerUi;
import io.github.realscripter.serverlayer.api.Ui;
import java.net.InetSocketAddress;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntConsumer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.scheduler.BukkitTask;

final class PlayContent implements Listener, ServerLayerUi, io.github.realscripter.serverlayer.api.ServerLayerHud, io.github.realscripter.serverlayer.api.ServerLayerFeedback,
        io.github.realscripter.serverlayer.api.ServerLayerMedia {
    private record Key(UUID player, InetSocketAddress address) {}
    private record Approval(long expires, Pack downloaded, boolean prejoin) {}
    private static final class Session {
        boolean requested;
        boolean accepted;
        boolean sent;
        boolean confirmed;
        boolean revoked;
        long nextOfferRequest;
        UUID offer;
        int offset;
        long nextOpen;
        long nextAction;
        long nextFeedback;
        long nextSpatialCue;
        long nextMusic;
        long nextBurst;
        final java.util.NavigableMap<Integer, HudWire.Row> hud = new java.util.TreeMap<>();
        boolean hudDirty;
        UUID token;
        Ui menu;
        boolean menuOpened;
        byte[] menuFrame;
        int menuOffset;
        final Map<Integer, Integer> progressUpdates = new HashMap<>();
        final Map<Integer, MenuLabelWire> labelUpdates = new java.util.LinkedHashMap<>();
        java.util.Set<Integer> allowed = java.util.Set.of();
        IntConsumer action;
    }

    private final ServerLayerPlugin plugin;
    private final Map<Key, Approval> approvals = new ConcurrentHashMap<>();
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final java.util.ArrayDeque<UUID> transfers = new java.util.ArrayDeque<>();
    private record Pack(Ui ui, byte[] bytes, byte[] digest, int flags, boolean required, byte[] fullBytes, byte[] fullDigest, String name, String description) {
        boolean allows(int capability) { return (flags & capability) != 0; }
    }
    private final java.util.ArrayDeque<String> history = new java.util.ArrayDeque<>();
    private volatile Pack pack;
    private boolean reloading;
    private long reloadAllowedAt;
    private final BukkitTask ticker;

    PlayContent(ServerLayerPlugin plugin) {
        this.plugin = plugin;
        try {
            pack = prepare(plugin.getConfig());
        } catch (Exception problem) {
            note("UI JAR rejected during startup. Using the sample.");
            try { pack = prepare(new org.bukkit.configuration.file.YamlConfiguration()); }
            catch (Exception impossible) { throw new IllegalStateException(impossible); }
        }
        note("Ready. UI size: " + pack.bytes.length + " bytes.");
        var server = plugin.getServer();
        server.getPluginManager().registerEvents(this, plugin);
        server.getServicesManager().register(ServerLayerUi.class, this, plugin, ServicePriority.Normal);
        server.getServicesManager().register(io.github.realscripter.serverlayer.api.ServerLayerHud.class, this, plugin, ServicePriority.Normal);
        server.getServicesManager().register(io.github.realscripter.serverlayer.api.ServerLayerFeedback.class,
            this, plugin, ServicePriority.Normal);
        server.getServicesManager().register(io.github.realscripter.serverlayer.api.ServerLayerMedia.class,
            this, plugin, ServicePriority.Normal);
        ticker = server.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    boolean requiresDownload() { return pack.required; }

    void configure(io.papermc.paper.connection.PlayerConfigurationConnection connection) {
        Pack snapshot = pack;
        boolean fullSupported = acknowledged(configReply(connection, ContentWire.CONFIG_FULL_PROBE, 5));
        if (!connection.isConnected()) return;
        if (snapshot.fullBytes != null && !fullSupported) {
            connection.disconnect(net.kyori.adventure.text.Component.text("Update ServerLayer to load this server's complete content."));
            return;
        }
        boolean cacheSupported = fullSupported || acknowledged(configReply(connection, ContentWire.CONFIG_CACHE_PROBE, 5));
        if (!connection.isConnected()) return;
        boolean prejoin = cacheSupported || acknowledged(configReply(connection, ContentWire.CONFIG_PROBE, 5));
        if (!connection.isConnected()) return;
        Pack downloaded = null;
        if (prejoin) {
            boolean full = snapshot.fullBytes != null;
            byte[] transfer = full ? snapshot.fullBytes : snapshot.bytes;
            byte[] digest = full ? snapshot.fullDigest : snapshot.digest;
            int kind = full ? (snapshot.required ? ContentWire.REQUIRED_FULL_MANIFEST : ContentWire.FULL_MANIFEST)
                : (snapshot.required ? ContentWire.REQUIRED_MANIFEST : 0);
            var manifest = ByteBuffer.allocate(ContentWire.MANIFEST_SIZE)
                .put((byte) kind).putInt(transfer.length).put((byte) snapshot.flags);
            UUID offerId = UUID.randomUUID();
            ContentWire.putToken(manifest, offerId);
            connection.storeCookie(configKey(ContentWire.CONFIG_OFFER), manifest.put(digest).array());
            try {
                connection.storeCookie(configKey(ContentWire.CONFIG_DETAILS),
                    new OfferDetails(offerId, snapshot.name, snapshot.description).encode());
            } catch (IOException invalid) {
                connection.disconnect(net.kyori.adventure.text.Component.text("Invalid ServerLayer package details."));
                return;
            }
            byte[] decision = configReply(connection,
                cacheSupported ? ContentWire.CONFIG_CACHE_DECISION : ContentWire.CONFIG_DECISION, 120);
            if (acknowledged(decision)) {
                for (int offset = 0; offset < transfer.length && connection.isConnected();) {
                    int size = Math.min(ContentWire.CHUNK, transfer.length - offset);
                    var frame = ByteBuffer.allocate(5 + size).put((byte) 1).putInt(offset)
                        .put(transfer, offset, size);
                    connection.storeCookie(configKey(ContentWire.CONFIG_CHUNK), frame.array());
                    offset += size;
                    if (full && (offset % (ContentWire.CHUNK * 64) == 0 || offset == transfer.length)
                        && !acknowledged(configReply(connection, ContentWire.CONFIG_WINDOW, 30))) {
                        connection.disconnect(net.kyori.adventure.text.Component.text("ServerLayer download interrupted."));
                        return;
                    }
                }
            }
            boolean reusedCache = cacheSupported && decision != null && decision.length == 1 && decision[0] == 2;
            if ((reusedCache || acknowledged(decision)) && connection.isConnected()
                && acknowledged(configReply(connection, ContentWire.CONFIG_RESULT, 120))) downloaded = snapshot;
        }
        if (!connection.isConnected()) return;
        if (pack.required && downloaded != pack) {
            connection.disconnect(net.kyori.adventure.text.Component.text(prejoin
                ? "The required ServerLayer download was declined, failed, or changed. Reconnect to try again."
                : "Update ServerLayer before joining this server. Its download is required."));
            return;
        }
        var key = new Key(connection.getProfile().getId(), connection.getClientAddress());
        if (approvals.size() < 512)
            approvals.put(key, new Approval(System.nanoTime() + 30_000_000_000L, downloaded, prejoin));
    }

    private static org.bukkit.NamespacedKey configKey(String path) {
        return new org.bukkit.NamespacedKey(Protocol.NAMESPACE, path);
    }

    private static byte[] configReply(io.papermc.paper.connection.PlayerConfigurationConnection connection,
                                       String path, int seconds) {
        return connection.retrieveCookie(configKey(path))
            .completeOnTimeout(null, seconds, java.util.concurrent.TimeUnit.SECONDS).join();
    }

    private static boolean acknowledged(byte[] reply) {
        return reply != null && reply.length == 1 && reply[0] == 1;
    }

    @EventHandler public void join(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Approval approval = approvals.remove(new Key(player.getUniqueId(), player.getAddress()));
        if (approval != null && approval.expires - System.nanoTime() > 0
            && (!pack.required || approval.downloaded == pack)) {
            var session = new Session();
            session.requested = approval.prejoin;
            session.confirmed = approval.downloaded == pack;
            sessions.put(player.getUniqueId(), session);
            if (session.confirmed) plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (sessions.get(player.getUniqueId()) != session || !session.confirmed) return;
                new io.github.realscripter.serverlayer.api.ServerLayerReadyEvent(player).callEvent();
                if (pack.allows(ContentWire.OPEN_ON_JOIN) && session.token == null) openPack(player);
            });
        } else if (pack.required) {
            player.kick(net.kyori.adventure.text.Component.text("ServerLayer is required to download this server's content."));
        } else remember("No matching content session for " + player.getName());
    }

    @EventHandler public void quit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        sessions.remove(id);
        transfers.remove(id);
    }

    @EventHandler public void click(io.papermc.paper.event.player.PlayerCustomClickEvent event) {
        if (!(event.getCommonConnection() instanceof io.papermc.paper.connection.PlayerGameConnection game)
            || !event.getIdentifier().namespace().equals(Protocol.NAMESPACE)) return;
        String value = event.getIdentifier().value();
        if (value.equals("ready-required-aware") || value.equals("ready")) {
            if (pack.required && value.equals("ready")) {
                var session = sessions.get(game.getPlayer().getUniqueId());
                if (session != null && !session.requested)
                    game.getPlayer().kick(net.kyori.adventure.text.Component.text("Update ServerLayer to download the required server content."));
                return;
            }
            receive(ContentWire.READY, game.getPlayer(), new byte[]{1});
        } else if (value.equals("reoffer")) {
            Player player = game.getPlayer();
            UUID id = player.getUniqueId();
            Session session = sessions.get(id);
            long now = System.nanoTime();
            if (session == null || session.confirmed || session.nextOfferRequest - now > 0) return;
            session.nextOfferRequest = now + 2_000_000_000L;
            transfers.remove(id);
            session.requested = session.accepted = session.sent = session.revoked = false;
            session.offset = 0;
            receive(ContentWire.READY, player, new byte[]{1});
        } else if (value.equals("revoke")) {
            UUID id = game.getPlayer().getUniqueId();
            Session session = sessions.get(id);
            if (session == null || session.revoked) return;
            session.revoked = true;
            session.confirmed = false;
            session.sent = false;
            session.accepted = false;
            clearMenu(session);
            transfers.remove(id);
            remember("Content consent withdrawn by " + game.getPlayer().getName());
        } else if (value.startsWith("accept/")) {
            Player player = game.getPlayer();
            var session = sessions.get(player.getUniqueId());
            if (session == null || session.revoked || !session.requested || session.accepted ||
                !ContentWire.matchesOffer(value, "accept/", session.offer)) return;
            session.accepted = true;
            transfers.addLast(player.getUniqueId());
            remember("Download accepted by " + player.getName());
        } else if (value.startsWith("cancel/")) {
            Player player = game.getPlayer();
            UUID id = player.getUniqueId();
            Session session = sessions.get(id);
            if (session == null || !session.accepted || session.confirmed ||
                !ContentWire.matchesOffer(value, "cancel/", session.offer)) return;
            transfers.remove(id);
            session.sent = false;
            if (pack.required) {
                player.kick(net.kyori.adventure.text.Component.text("This server requires the ServerLayer download."));
                return;
            }
            remember("Download canceled by " + player.getName());
        } else if (value.startsWith("loaded/")) {
            Player player = game.getPlayer();
            var session = sessions.get(player.getUniqueId());
            if (session == null || session.revoked || !session.sent || session.confirmed
                || !ContentWire.matchesOffer(value, "loaded/", session.offer)) return;
            session.confirmed = true;
            remember("Client loaded " + pack.bytes.length + " bytes: " + player.getName());
            new io.github.realscripter.serverlayer.api.ServerLayerReadyEvent(player).callEvent();
            if (pack.allows(ContentWire.OPEN_ON_JOIN) && session.token == null) openPack(player);
        } else if (value.startsWith("opened/")) {
            Player player = game.getPlayer();
            Session session = sessions.get(player.getUniqueId());
            if (session == null || !session.confirmed || session.menuOpened || session.menuFrame != null ||
                !ContentWire.matchesOffer(value, "opened/", session.token)) return;
            session.menuOpened = true;
            new io.github.realscripter.serverlayer.api.ServerLayerMenuOpenedEvent(player, session.token).callEvent();
        } else if (value.startsWith("dismiss/")) {
            Player player = game.getPlayer();
            Session session = sessions.get(player.getUniqueId());
            if (session == null || !session.confirmed || !session.menuOpened || !ContentWire.matchesOffer(value, "dismiss/", session.token)) return;
            UUID handle = session.token;
            clearMenu(session);
            new io.github.realscripter.serverlayer.api.ServerLayerMenuDismissedEvent(player, handle).callEvent();
        } else if (value.startsWith("action/") && value.length() <= 50) {
            String[] parts = value.split("/", -1);
            if (parts.length != 3 || parts[1].length() != 36 || !parts[2].matches("[0-9]{1,5}")) return;
            try {
                int id = Integer.parseInt(parts[2]);
                if (id > 65535) return;
                var data = ByteBuffer.allocate(18);
                ContentWire.putToken(data, UUID.fromString(parts[1]));
                receive(ContentWire.ACTION, game.getPlayer(), data.putShort((short) id).array());
            } catch (IllegalArgumentException ignored) { }
        }
    }

    boolean motionBlur(Player player, int milliseconds, int strength) {
        var session = sessions.get(player.getUniqueId());
        if (session == null || !session.confirmed || !pack.allows(ContentWire.CAMERA)) return false;
        send(player, "serverlayer:motionblur",
            ByteBuffer.allocate(5).putInt(milliseconds).put((byte) strength).array());
        return true;
    }

    private void send(Player player, String channel, byte[] bytes) {
        String path = "content/" + channel.substring(channel.indexOf(':') + 1);
        sendFrame(player, path, bytes);
    }

    private void sendFrame(Player player, String path, byte[] bytes) {
        String frame = path + "/frame/" + java.util.HexFormat.of().formatHex(bytes);
        var key = new org.bukkit.NamespacedKey(Protocol.NAMESPACE, frame);
        player.getConnection().retrieveCookie(key).completeOnTimeout(null, 5, java.util.concurrent.TimeUnit.SECONDS);
    }

    private void receive(String channel, Player player, byte[] bytes) {
        var session = sessions.get(player.getUniqueId());
        if (session == null) return;
        if (channel.equals(ContentWire.READY)) {
            if (session.revoked || session.requested || !(bytes.length == 0 || (bytes.length == 1 && bytes[0] == 1))) return;
            session.requested = true;
            remember("Content requested by " + player.getName());
            byte flags = (byte) pack.flags;
            session.offer = UUID.randomUUID();
            var header = ByteBuffer.allocate(ContentWire.MANIFEST_SIZE)
                .put((byte) (pack.required ? ContentWire.REQUIRED_MANIFEST : 0)).putInt(pack.bytes.length).put(flags);
            ContentWire.putToken(header, session.offer);
            send(player, ContentWire.CONTENT, header.put(pack.digest).array());
            return;
        }
        if (!channel.equals(ContentWire.ACTION) || bytes.length != 18 || !session.menuOpened || session.token == null) return;
        long now = System.nanoTime();
        if (session.nextAction - now > 0) return;
        session.nextAction = now + 250_000_000L;
        var input = ByteBuffer.wrap(bytes);
        if (!session.token.equals(ContentWire.readToken(input))) return;
        int id = Short.toUnsignedInt(input.getShort());
        if (session.allowed.contains(id)) {
            try { session.action.accept(id); }
            catch (RuntimeException badAction) { note("A UI callback failed."); }
        }
    }

    private void tick() {
        long now = System.nanoTime();
        if (!approvals.isEmpty()) approvals.values().removeIf(approval -> approval.expires - now <= 0);
        for (var entry : sessions.entrySet()) {
            Session session = entry.getValue();
            if (session.confirmed && session.menuFrame == null && !session.progressUpdates.isEmpty()) {
                Player player = plugin.getServer().getPlayer(entry.getKey());
                if (player != null) {
                    var update = ByteBuffer.allocate(16 + session.progressUpdates.size() * 3);
                    ContentWire.putToken(update, session.token);
                    session.progressUpdates.forEach((index, value) -> update.put((byte) (int) index).putShort((short) (int) value));
                    send(player, "serverlayer:ui-progress", update.array());
                    session.progressUpdates.clear();
                }
            }
            if (session.confirmed && session.menuFrame == null && !session.labelUpdates.isEmpty()) {
                Player player = plugin.getServer().getPlayer(entry.getKey());
                if (player != null) {
                    var updates = session.labelUpdates.values().iterator();
                    send(player, "serverlayer:ui-label", updates.next().encode());
                    updates.remove();
                }
            }
            if (session.confirmed && session.hudDirty) {
                Player player = plugin.getServer().getPlayer(entry.getKey());
                if (player == null) continue;
                send(player, "serverlayer:hud", HudWire.encode(java.util.List.copyOf(session.hud.values())));
                session.hudDirty = false;
            }
        }
        // Up to four chunks per tick, round-robin, with at most one chunk per connection per tick.
        int chunks = Math.min(4, transfers.size());
        while (chunks-- > 0) {
            UUID id = transfers.removeFirst();
            var session = sessions.get(id);
            Player player = plugin.getServer().getPlayer(id);
            if (session == null || player == null) continue;
            if (session.confirmed) {
                if (sendMenuChunk(player, session)) transfers.addLast(id);
                continue;
            }
            if (!session.accepted || session.sent) continue;
            int size = Math.min(ContentWire.CHUNK, pack.bytes.length - session.offset);
            byte[] frame = ByteBuffer.allocate(1 + Integer.BYTES + size).put((byte) 1)
                .putInt(session.offset).put(pack.bytes, session.offset, size).array();
            session.offset += size;
            session.sent = session.offset == pack.bytes.length;
            if (!session.sent) transfers.addLast(id);
            send(player, ContentWire.CONTENT, frame);
            if (session.sent) {
                remember("Sent " + pack.bytes.length + " bytes to " + player.getName());
            }
        }
    }

    private boolean sendMenuChunk(Player player, Session session) {
        byte[] frame = session.menuFrame;
        if (frame == null) return false;
        int offset = session.menuOffset;
        int end = Math.min(offset + ContentWire.CHUNK, frame.length);
        sendFrame(player, "content/ui/" + offset + "/" + frame.length, java.util.Arrays.copyOfRange(frame, offset, end));
        session.menuOffset = end;
        if (end == frame.length) session.menuFrame = null;
        return session.menuFrame != null;
    }

    @Override public boolean playMusic(UUID id, String soundId, int seconds, int volumePercent, boolean loop) {
        if (!ContentWire.musicId(soundId) || seconds < 1 || seconds > 600 || volumePercent < 1 || volumePercent > 100)
            throw new IllegalArgumentException("Invalid music parameters");
        Player player = mediaPlayer(id, ContentWire.MUSIC);
        if (player == null) return false;
        Session session = sessions.get(id);
        long now = System.nanoTime();
        if (session.nextMusic - now > 0) return false;
        session.nextMusic = now + 1_000_000_000L;
        byte[] name = soundId.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        send(player, "serverlayer:music", ByteBuffer.allocate(4 + name.length)
            .putShort((short) seconds).put((byte) volumePercent).put((byte) (loop ? 1 : 0)).put(name).array());
        return true;
    }

    @Override public boolean playPlaylist(UUID id, java.util.List<Track> tracks, boolean repeat, int maxSeconds) {
        byte[] payload = PlaylistWire.encode(tracks, repeat, maxSeconds);
        Player player = mediaPlayer(id, ContentWire.MUSIC);
        if (player == null) return false;
        Session session = sessions.get(id);
        long now = System.nanoTime();
        if (session.nextMusic - now > 0) return false;
        session.nextMusic = now + 1_000_000_000L;
        send(player, "serverlayer:playlist", payload);
        return true;
    }

    @Override public boolean stopMusic(UUID id) {
        Player player = mediaPlayer(id, ContentWire.MUSIC);
        if (player == null) return false;
        send(player, "serverlayer:music", new byte[0]);
        return true;
    }

    @Override public boolean burst(UUID id, Burst effect, int count) {
        if (count < 1 || count > 32) throw new IllegalArgumentException("Particle count must be 1–32");
        Player player = mediaPlayer(id, ContentWire.PARTICLES);
        if (player == null) return false;
        Session session = sessions.get(id);
        long now = System.nanoTime();
        if (session.nextBurst - now > 0) return false;
        session.nextBurst = now + 500_000_000L;
        send(player, "serverlayer:particles", new byte[]{(byte) effect.ordinal(), (byte) count});
        return true;
    }

    @Override public boolean playSpatialCue(UUID id, org.bukkit.Location origin, SpatialCue cue, int volumePercent,
                                            int pitchPercent) {
        java.util.Objects.requireNonNull(origin);
        java.util.Objects.requireNonNull(cue);
        if (volumePercent < 1 || volumePercent > 100 || pitchPercent < 50 || pitchPercent > 150)
            throw new IllegalArgumentException("Invalid sound volume or pitch");
        if (!Double.isFinite(origin.getX()) || !Double.isFinite(origin.getY()) || !Double.isFinite(origin.getZ()))
            throw new IllegalArgumentException("Invalid sound origin");
        Player player = mediaPlayer(id, ContentWire.POSITIONAL_SOUND);
        if (player == null || !player.getWorld().equals(origin.getWorld()) ||
            player.getLocation().distanceSquared(origin) > 16 * 16) return false;
        var session = sessions.get(id);
        long now = System.nanoTime();
        if (session.nextSpatialCue - now > 0) return false;
        session.nextSpatialCue = now + 500_000_000L;
        byte[] payload = ByteBuffer.allocate(27).put((byte) cue.ordinal()).put((byte) volumePercent)
            .put((byte) pitchPercent).putDouble(origin.getX()).putDouble(origin.getY()).putDouble(origin.getZ()).array();
        send(player, "serverlayer:spatial-sound", payload);
        return true;
    }

    private Player mediaPlayer(UUID id, int capability) {
        if (!plugin.getServer().isPrimaryThread()) throw new IllegalStateException("Call the media API on the main thread");
        Session session = sessions.get(id);
        return session != null && session.confirmed && pack.allows(capability) ? plugin.getServer().getPlayer(id) : null;
    }

    @Override public boolean notify(UUID id, Placement placement, String text, Cue cue) {
        if (!plugin.getServer().isPrimaryThread()) throw new IllegalStateException("Call the feedback API on the main thread");
        if (text.isBlank() || text.length() > 72 || text.codePoints().anyMatch(c -> Character.isISOControl(c) || c == 167))
            throw new IllegalArgumentException("Invalid feedback text");
        Session session = sessions.get(id);
        Player player = plugin.getServer().getPlayer(id);
        long now = System.nanoTime();
        if (player == null || session == null || !session.confirmed || !pack.allows(ContentWire.FEEDBACK)
            || session.nextFeedback - now > 0) return false;
        session.nextFeedback = now + 1_000_000_000L;
        var message = net.kyori.adventure.text.Component.text(text);
        switch (placement) {
            case ACTION_BAR -> player.sendActionBar(message);
            case TITLE -> player.showTitle(net.kyori.adventure.title.Title.title(message,
                net.kyori.adventure.text.Component.empty()));
        }
        switch (cue) {
            case NONE -> { }
            case SUCCESS -> send(player, "serverlayer:notice-sound", new byte[]{0});
            case NOTICE -> send(player, "serverlayer:notice-sound", new byte[]{1});
        }
        return true;
    }

    @Override public boolean show(UUID id, String text) {
        return showRow(id, 0, text, -1);
    }

    @Override public boolean showRow(UUID id, int row, String text, int progress) {
        if (!plugin.getServer().isPrimaryThread()) throw new IllegalStateException("Call the HUD API on the main thread");
        if (row < 0 || row >= MAX_ROWS) throw new IllegalArgumentException("Invalid HUD row number");
        var update = new HudWire.Row(text, progress);
        var session = sessions.get(id);
        if (session == null || !session.confirmed || !pack.allows(ContentWire.HUD)) return false;
        var previous = text.isEmpty() ? session.hud.remove(row) : session.hud.put(row, update);
        session.hudDirty |= text.isEmpty() ? previous != null : !update.equals(previous);
        return true;
    }

    @Override public boolean isReady(UUID player) {
        var session = sessions.get(player);
        return session != null && session.confirmed;
    }

    private boolean openPack(Player player) {
        return open(player.getUniqueId(), pack.ui, id -> player.sendMessage("ServerLayer UI button " + id));
    }

    @Override public boolean open(UUID id, Ui ui, IntConsumer action) {
        return openTracked(id, ui, action).isPresent();
    }

    @Override public java.util.Optional<UUID> openTracked(UUID id, Ui ui, IntConsumer action) {
        java.util.Objects.requireNonNull(action);
        if (!plugin.getServer().isPrimaryThread()) throw new IllegalStateException("Call the UI API on the main thread");
        var session = sessions.get(id);
        Player player = plugin.getServer().getPlayer(id);
        long now = System.nanoTime();
        if (session == null || !session.confirmed || player == null || session.nextOpen - now > 0) return java.util.Optional.empty();
        byte[] data = ui == pack.ui ? new byte[0] : ContentWire.encode(ui);
        session.nextOpen = now + 500_000_000L;
        clearMenu(session);
        session.token = UUID.randomUUID();
        session.menu = ui;
        var ids = new java.util.HashSet<Integer>();
        for (var layer : ui.layers()) {
            if (layer instanceof Ui.Control control) ids.add(control.id());
            if (layer instanceof Ui.Choice choice) choice.options().forEach(option -> ids.add(option.id()));
        }
        session.allowed = java.util.Set.copyOf(ids);
        session.action = action;
        var frame = ByteBuffer.allocate(ContentWire.MENU_TOKEN_BYTES + data.length);
        ContentWire.putToken(frame, session.token);
        session.menuFrame = frame.put(data).array();
        transfers.remove(id);
        transfers.addLast(id);
        return java.util.Optional.of(session.token);
    }

    @Override public boolean close(UUID id, UUID handle) {
        java.util.Objects.requireNonNull(handle);
        if (!plugin.getServer().isPrimaryThread()) throw new IllegalStateException("Call the UI API on the main thread");
        var session = sessions.get(id);
        Player player = plugin.getServer().getPlayer(id);
        if (session == null || !session.confirmed || player == null || !handle.equals(session.token)) return false;
        clearMenu(session);
        var frame = ByteBuffer.allocate(16);
        ContentWire.putToken(frame, handle);
        send(player, "serverlayer:ui-close", frame.array());
        return true;
    }

    @Override public boolean updateProgress(UUID id, UUID handle, int layerIndex, int thousandths) {
        java.util.Objects.requireNonNull(handle);
        if (!plugin.getServer().isPrimaryThread()) throw new IllegalStateException("Call the UI API on the main thread");
        if (thousandths < 0 || thousandths > 1000) throw new IllegalArgumentException("Invalid progress value");
        Session session = sessions.get(id);
        if (session == null || !session.confirmed || !handle.equals(session.token) || session.menu == null
            || layerIndex < 0 || layerIndex >= session.menu.layers().size()
            || !(session.menu.layers().get(layerIndex) instanceof Ui.Progress)) return false;
        session.progressUpdates.put(layerIndex, thousandths);
        return true;
    }

    @Override public boolean updateLabel(UUID id, UUID handle, int layerIndex, String text) {
        java.util.Objects.requireNonNull(handle);
        if (!plugin.getServer().isPrimaryThread()) throw new IllegalStateException("Call the UI API on the main thread");
        var update = new MenuLabelWire(handle, layerIndex, text);
        Session session = sessions.get(id);
        if (session == null || !session.confirmed || !handle.equals(session.token) || session.menu == null
            || layerIndex >= session.menu.layers().size() || !(session.menu.layers().get(layerIndex) instanceof Ui.Label))
            return false;
        session.labelUpdates.put(layerIndex, update);
        return true;
    }

    private static void clearMenu(Session session) {
        session.token = null;
        session.menu = null;
        session.menuOpened = false;
        session.menuFrame = null;
        session.menuOffset = 0;
        session.progressUpdates.clear();
        session.labelUpdates.clear();
        session.action = null;
        session.allowed = java.util.Set.of();
    }

    private Pack prepare(org.bukkit.configuration.file.FileConfiguration config) throws Exception {
        var directory = Files.createDirectories(plugin.getDataFolder().toPath().resolve("packs"));
        Ui ui = UiArchive.read(directory, config.getString("ui.jar", ""));
        byte[] bytes = ContentWire.encode(ui);
        int flags = 0;
        if (config.getBoolean("ui.hide-vanilla-disconnect", false)) flags |= ContentWire.REPLACE_DISCONNECT;
        if (config.getBoolean("ui.open-on-join", false)) flags |= ContentWire.OPEN_ON_JOIN;
        if (config.getBoolean("features.hud", true)) flags |= ContentWire.HUD;
        if (config.getBoolean("features.camera-effects", true)) flags |= ContentWire.CAMERA;
        if (config.getBoolean("features.feedback", false)) flags |= ContentWire.FEEDBACK;
        if (config.getBoolean("features.music", false)) flags |= ContentWire.MUSIC;
        if (config.getBoolean("features.particles", false)) flags |= ContentWire.PARTICLES;
        if (config.getBoolean("features.positional-sound", false)) flags |= ContentWire.POSITIONAL_SOUND;
        var fingerprint = MessageDigest.getInstance("SHA-256");
        fingerprint.update((byte) flags);
        byte[] digest = fingerprint.digest(bytes);
        String resourcePack = config.getString("ui.resource-pack", "");
        byte[] fullBytes = null;
        byte[] fullDigest = null;
        byte[] archive = null;
        if (!resourcePack.isBlank()) {
            if (!resourcePack.matches("[a-zA-Z0-9_-][a-zA-Z0-9_.-]{0,80}[.]zip"))
                throw new IOException("Invalid resource pack filename");
            var file = directory.resolve(resourcePack);
            if (!Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                || Files.size(file) > ContentWire.ARCHIVE_MAX) throw new IOException("Missing or oversized resource pack");
            try (var zip = new java.util.zip.ZipFile(file.toFile())) {
                if (zip.getEntry("pack.mcmeta") == null) throw new IOException("Resource pack is missing pack.mcmeta");
            }
            archive = Files.readAllBytes(file);
        } else {
            String uiJar = config.getString("ui.jar", "");
            if (!uiJar.isBlank()) {
                var file = directory.resolve(uiJar);
                try (var zip = new java.util.zip.ZipFile(file.toFile())) {
                    var embedded = zip.getEntry("serverlayer/resource-pack.zip");
                    if (embedded != null) {
                        try (var input = zip.getInputStream(embedded)) {
                            archive = input.readNBytes(ContentWire.ARCHIVE_MAX + 1);
                        }
                        if (archive.length > ContentWire.ARCHIVE_MAX) throw new IOException("Resource pack exceeds 400 MB");
                        boolean metadata = false;
                        try (var nested = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(archive))) {
                            for (var entry = nested.getNextEntry(); entry != null; entry = nested.getNextEntry())
                                if (entry.getName().equals("pack.mcmeta")) metadata = true;
                        }
                        if (!metadata) throw new IOException("Resource pack is missing pack.mcmeta");
                    } else if (zip.getEntry("pack.mcmeta") != null) {
                        archive = Files.readAllBytes(file);
                    }
                }
            }
        }
        if (archive != null) {
            fullBytes = FullContentWire.encode(bytes, archive);
            fingerprint.reset();
            fingerprint.update((byte) flags);
            fullDigest = fingerprint.digest(fullBytes);
        }
        String packageName = config.getString("ui.package-name", "Server content");
        String description = config.getString("ui.package-description", "This package adds server content.");
        new OfferDetails(new UUID(0, 0), packageName, description).encode();
        return new Pack(ui, bytes, digest, flags, config.getBoolean("ui.require-download", false), fullBytes, fullDigest,
            packageName, description);
    }

    private void remember(String message) {
        if (history.size() >= 24) history.removeFirst();
        history.addLast(java.time.LocalTime.now().withNano(0) + " " + message);
    }

    private void note(String message) {
        remember(message);
        plugin.getLogger().info(message);
    }

    void log(org.bukkit.command.CommandSender sender) { history.forEach(sender::sendMessage); }

    void reload(org.bukkit.command.CommandSender sender) {
        if (reloading) { sender.sendMessage("ServerLayer reload already running."); return; }
        long now = System.nanoTime();
        if (reloadAllowedAt - now > 0) { sender.sendMessage("Wait two seconds before reloading again."); return; }
        reloadAllowedAt = now + 2_000_000_000L;
        reloading = true;
        note("Reading ServerLayer UI package...");
        var scheduler = plugin.getServer().getScheduler();
        scheduler.runTaskAsynchronously(plugin, () -> {
            Pack candidate;
            try {
                var config = new org.bukkit.configuration.file.YamlConfiguration();
                config.load(plugin.getDataFolder().toPath().resolve("config.yml").toFile());
                candidate = prepare(config);
            } catch (Exception problem) {
                scheduler.runTask(plugin, () -> {
                    reloading = false;
                    note("Reload rejected: " + problem.getMessage());
                    sender.sendMessage("ServerLayer reload rejected. Previous content is still active.");
                });
                return;
            }
            scheduler.runTask(plugin, () -> {
                reloading = false;
                if (pack.required == candidate.required && pack.name.equals(candidate.name)
                    && pack.description.equals(candidate.description) && java.util.Arrays.equals(pack.digest, candidate.digest)
                    && java.util.Arrays.equals(pack.fullDigest, candidate.fullDigest)) {
                    note("Reload finished. UI content is unchanged.");
                    sender.sendMessage("ServerLayer checked the package. No new content.");
                    return;
                }
                boolean onlyDetailsChanged = pack.required == candidate.required
                    && java.util.Arrays.equals(pack.digest, candidate.digest)
                    && java.util.Arrays.equals(pack.fullDigest, candidate.fullDigest);
                pack = candidate;
                if (onlyDetailsChanged) {
                    note("Package details updated for future connections.");
                    sender.sendMessage("ServerLayer updated the package name and description.");
                    return;
                }
                transfers.clear();
                if (candidate.required) {
                    for (UUID id : java.util.List.copyOf(sessions.keySet())) {
                        Player player = plugin.getServer().getPlayer(id);
                        if (player != null) player.kick(net.kyori.adventure.text.Component.text("Server content changed. Reconnect to download the required package."));
                    }
                }
                sessions.forEach((id, session) -> {
                    boolean hadRequested = session.requested;
                    session.offset = 0;
                    session.sent = false;
                    session.accepted = false;
                    session.hudDirty = pack.allows(ContentWire.HUD) && !session.hud.isEmpty();
                    session.confirmed = false;
                    session.requested = false;
                    session.offer = null;
                    clearMenu(session);
                    Player player = plugin.getServer().getPlayer(id);
                    if (hadRequested && !session.revoked && player != null)
                        send(player, ContentWire.REFRESH, new byte[0]);
                });
                note("Reloaded UI package (" + pack.bytes.length + " bytes).");
                sender.sendMessage("ServerLayer loaded the updated UI.");
            });
        });
    }

    void close() {
        ticker.cancel();
        approvals.clear();
        sessions.clear();
        transfers.clear();
    }
}
