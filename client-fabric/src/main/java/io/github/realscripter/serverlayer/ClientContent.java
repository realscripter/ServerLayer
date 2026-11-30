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
    private static final long DOWNLOAD_IDLE_NANOS = 20_000_000_000L;
    private static final long DOWNLOAD_MAX_NANOS = 120_000_000_000L;
    private final java.util.function.Supplier<Connection> active;
    private Connection session;
    private boolean requested, complete, hideVanilla;
    private byte[] data, hash;
    private int received, waitTicks;
    private long shownAt, lastChunkAt;
    private LoadingScreen loading;
    private boolean reloading;
    private boolean consentRevoked;
    private long nextOfferRequest;
    private Ui packedUi;
    private Ui pendingUi;
    private UUID pendingToken;
    private final java.util.Map<Integer, String> pendingLabels = new java.util.HashMap<>();
    private final java.util.Map<Integer, Integer> pendingProgress = new java.util.HashMap<>();
    private long lastAutomaticOpen, resumeUiAt, lastRefresh;
    private byte[] uiFrame;
    private long lastMenuChunkAt;
    private java.util.List<HudWire.Row> hud = java.util.List.of();
    private int uiOffset;
    private int offeredSize, offeredFlags;
    private UUID offer;
    private ConsentScreen consent;
    private ServerMusicTrack music, outgoingMusic;
    private long nextMusic;
    private boolean musicMuted;
    private final java.util.List<net.minecraft.client.resources.sounds.SoundInstance> shortSounds = new java.util.ArrayList<>();
    private long nextShortSound;
    private boolean menusDisabled;
    private boolean reducedMotion;
    private boolean particlesDisabled;
    private long nextParticles;

    boolean particlesDisabled() { return particlesDisabled; }

    void toggleParticles() {
        particlesDisabled = !particlesDisabled;
        savePreferences();
    }

    private void receiveParticles(Minecraft minecraft, byte[] bytes) {
        if (particlesDisabled || !allows(ContentWire.PARTICLES) || bytes.length != 2 ||
            minecraft.level == null || minecraft.player == null) return;
        long now = System.nanoTime();
        if (nextParticles - now > 0) return;
        var particle = switch (Byte.toUnsignedInt(bytes[0])) {
            case 0 -> net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK;
            case 1 -> net.minecraft.core.particles.ParticleTypes.SMOKE;
            case 2 -> net.minecraft.core.particles.ParticleTypes.HEART;
            case 3 -> net.minecraft.core.particles.ParticleTypes.PORTAL;
            default -> null;
        };
        int count = Byte.toUnsignedInt(bytes[1]);
        if (particle == null || count < 1 || count > 32) return;
        nextParticles = now + 500_000_000L;
        var random = minecraft.player.getRandom();
        var origin = minecraft.player.position();
        for (int i = 0; i < count; i++) {
            minecraft.level.addParticle(particle,
                origin.x + (random.nextDouble() - 0.5) * 0.9,
                origin.y + 1 + (random.nextDouble() - 0.5) * 1.1,
                origin.z + (random.nextDouble() - 0.5) * 0.9, 0, 0.06, 0);
        }
    }

    boolean menusDisabled() { return menusDisabled; }
    boolean reducedMotion() { return reducedMotion; }

    void toggleMenus() {
        menusDisabled = !menusDisabled;
        savePreferences();
        if (!menusDisabled) return;
        uiFrame = null;
        uiOffset = 0;
        pendingUi = null;
        pendingToken = null;
        pendingProgress.clear();
        pendingLabels.clear();
    }

    void toggleReducedMotion() {
        reducedMotion = !reducedMotion;
        if (reducedMotion) motionBlurUntil = 0;
        savePreferences();
    }
    private PlaylistWire.Playlist playlist;
    private int trackIndex;
    private long playlistUntil;

    boolean canPlayMusic() { return allows(ContentWire.MUSIC); }
    boolean musicMuted() { return musicMuted; }

    void toggleMusicMute() {
        musicMuted = !musicMuted;
        if (musicMuted) stopAudio();
        savePreferences();
    }

    private void savePreferences() {
        new ClientPreferences(menusDisabled, reducedMotion, musicMuted, particlesDisabled).save();
    }

    private void stopAudio() {
        stopMusic();
        var manager = Minecraft.getInstance().getSoundManager();
        shortSounds.forEach(manager::stop);
        shortSounds.clear();
    }

    private void receiveShortSound(Minecraft minecraft, boolean positional, byte[] bytes) {
        if (musicMuted || !allows(positional ? ContentWire.POSITIONAL_SOUND : ContentWire.FEEDBACK)
            || bytes.length != (positional ? 27 : 1)) return;
        long now = System.nanoTime();
        if (nextShortSound - now > 0) return;
        int cue = Byte.toUnsignedInt(bytes[0]);
        String sound;
        int volume = 60, pitch = 100;
        double x = 0, y = 0, z = 0;
        if (positional) {
            sound = switch (cue) {
                case 0 -> "block.wooden_door.open";
                case 1 -> "block.wooden_door.close";
                case 2 -> "block.dispenser.dispense";
                case 3 -> "block.amethyst_block.chime";
                case 4 -> "entity.generic.splash";
                case 5 -> "block.portal.trigger";
                default -> null;
            };
            var packet = ByteBuffer.wrap(bytes).position(1);
            volume = Byte.toUnsignedInt(packet.get());
            pitch = Byte.toUnsignedInt(packet.get());
            x = packet.getDouble();
            y = packet.getDouble();
            z = packet.getDouble();
            if (volume < 1 || volume > 100 || pitch < 50 || pitch > 150 ||
                !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) ||
                minecraft.player == null || minecraft.player.distanceToSqr(x, y, z) > 16 * 16) return;
        } else {
            sound = switch (cue) {
                case 0 -> "entity.experience_orb.pickup";
                case 1 -> "block.note_block.bell";
                default -> null;
            };
            if (cue == 0) pitch = 110;
        }
        if (sound == null) return;
        var manager = minecraft.getSoundManager();
        shortSounds.removeIf(instance -> !manager.isActive(instance));
        if (shortSounds.size() >= 8) return;
        var instance = new net.minecraft.client.resources.sounds.SimpleSoundInstance(
            Identifier.withDefaultNamespace(sound),
            positional ? net.minecraft.sounds.SoundSource.BLOCKS : net.minecraft.sounds.SoundSource.PLAYERS,
            volume / 100f, pitch / 100f, net.minecraft.util.RandomSource.create(), false, 0,
            positional ? net.minecraft.client.resources.sounds.SoundInstance.Attenuation.LINEAR
                       : net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE,
            x, y, z, !positional);
        manager.play(instance);
        shortSounds.add(instance);
        nextShortSound = now + 150_000_000L;
    }

    private void stopMusic() {
        playlist = null;
        stopTrack();
    }

    private void stopTrack() {
        var sound = Minecraft.getInstance().getSoundManager();
        if (music != null) sound.stop(music);
        if (outgoingMusic != null) sound.stop(outgoingMusic);
        music = outgoingMusic = null;
    }

    private void receiveMusic(Minecraft minecraft, byte[] bytes) {
        if (bytes.length == 0) {
            stopMusic();
            return;
        }
        long now = System.nanoTime();
        if (musicMuted || nextMusic - now > 0 || bytes.length < 5 || bytes.length > 100) return;
        var payload = ByteBuffer.wrap(bytes);
        int seconds = Short.toUnsignedInt(payload.getShort());
        int volume = Byte.toUnsignedInt(payload.get());
        int loop = Byte.toUnsignedInt(payload.get());
        String id = new String(bytes, 4, bytes.length - 4, java.nio.charset.StandardCharsets.US_ASCII);
        if (seconds < 1 || seconds > 600 || volume < 1 || volume > 100 || loop > 1 || !ContentWire.musicId(id)) return;
        nextMusic = now + 1_000_000_000L;
        stopMusic();
        startTrack(minecraft, id, volume, loop == 1, now, now + seconds * 1_000_000_000L);
    }

    private void startTrack(Minecraft minecraft, String id, int volume, boolean loop, long now, long until) {
        music = new ServerMusicTrack(id, volume, loop, now, until);
        minecraft.getSoundManager().play(music);
    }

    private void receivePlaylist(Minecraft minecraft, byte[] bytes) {
        long now = System.nanoTime();
        if (musicMuted || nextMusic - now > 0) return;
        PlaylistWire.Playlist candidate;
        try { candidate = PlaylistWire.decode(bytes); }
        catch (IllegalArgumentException invalid) { return; }
        stopMusic();
        nextMusic = now + 1_000_000_000L;
        playlist = candidate;
        trackIndex = 0;
        playlistUntil = now + playlist.maxSeconds() * 1_000_000_000L;
        advancePlaylist(minecraft, now);
    }

    private void advancePlaylist(Minecraft minecraft, long now) {
        if (playlist == null || playlistUntil - now <= 0) {
            playlist = null;
            return;
        }
        if (trackIndex == playlist.tracks().size()) {
            if (!playlist.repeat()) {
                playlist = null;
                return;
            }
            trackIndex = 0;
        }
        var track = playlist.tracks().get(trackIndex++);
        long remaining = Math.min(track.seconds() * 1_000_000_000L, playlistUntil - now);
        startTrack(minecraft, track.soundId(), track.volumePercent(), false, now, now + remaining);
    }

    private void tickMusic(Minecraft minecraft, long now) {
        var sound = minecraft.getSoundManager();
        if (outgoingMusic != null && outgoingMusic.endsAt() - now <= 0) {
            sound.stop(outgoingMusic);
            outgoingMusic = null;
        }
        if (music == null) return;
        if (music.endsAt() - now <= 0) {
            sound.stop(music);
            music = null;
            advancePlaylist(minecraft, now);
        } else if (outgoingMusic == null && playlist != null && playlistUntil > music.endsAt()
            && (trackIndex < playlist.tracks().size() || playlist.repeat()) && music.fadeStartsAt() - now <= 0) {
            outgoingMusic = music;
            advancePlaylist(minecraft, now);
        }
    }

    private boolean allows(int feature) {
        return complete && packedUi != null && (offeredFlags & feature) != 0;
    }
    private long motionBlurUntil;
    private int motionBlurStrength;

    int motionBlurStrength(Minecraft minecraft) {
        return !reducedMotion && System.nanoTime() < motionBlurUntil && connected(minecraft) ? motionBlurStrength : 0;
    }

    ClientContent(java.util.function.Supplier<Connection> active) {
        this.active = active;
        var preferences = ClientPreferences.load();
        menusDisabled = preferences.menusDisabled();
        reducedMotion = preferences.reducedMotion();
        musicMuted = preferences.musicMuted();
        particlesDisabled = preferences.particlesDisabled();
        ProtectedControls.install(this);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
            Identifier.fromNamespaceAndPath(Protocol.NAMESPACE, "plugin_status"), (graphics, tick) -> {
                Minecraft minecraft = Minecraft.getInstance();
                if (hud.isEmpty() || minecraft.gui.screen() != null || !connected(minecraft)) return;
                int right = graphics.guiWidth() - 9;
                int y = 8;
                for (HudWire.Row row : hud) {
                    if (y + 21 > graphics.guiHeight() / 2) break;
                    String label = minecraft.font.plainSubstrByWidth(row.text(), Math.max(1, right - 20));
                    int left = right - minecraft.font.width(label);
                    int bottom = y + (row.progress() < 0 ? 17 : 21);
                    graphics.fill(left - 6, y, right + 5, bottom, 0xB5152129);
                    graphics.fill(left - 6, y, left - 4, bottom, 0xFF67D69E);
                    graphics.text(minecraft.font, label, left, y + 4, 0xFFE3FFEA);
                    if (row.progress() >= 0) {
                        int end = left + (right - left + 2) * row.progress() / 1000;
                        graphics.fill(left, bottom - 5, right + 2, bottom - 3, 0xFF42524D);
                        if (end > left) graphics.fill(left, bottom - 5, end, bottom - 3, 0xFF67D69E);
                    }
                    y = bottom + 3;
                }
            });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    void receive(Minecraft minecraft, Connection connection, String path, byte[] bytes) {
        if (consentRevoked || session != connection || !connected(minecraft)) return;
        if (path.equals("content/ui-label")) {
            try {
                var update = MenuLabelWire.decode(bytes);
                if (minecraft.gui.screen() instanceof CanvasScreen canvas && canvas.matches(update.handle()))
                    canvas.updateLabel(update.index(), update.text());
                else if (update.handle().equals(pendingToken)) pendingLabels.put(update.index(), update.text());
            } catch (java.nio.charset.CharacterCodingException | IllegalArgumentException invalid) { }
            return;
        }
        if (path.equals("content/ui-progress")) {
            if (bytes.length < 19 || bytes.length > 400 || (bytes.length - 16) % 3 != 0) return;
            var packet = ByteBuffer.wrap(bytes);
            UUID handle = ContentWire.readToken(packet);
            CanvasScreen canvas = minecraft.gui.screen() instanceof CanvasScreen current && current.matches(handle) ? current : null;
            if (canvas == null && !handle.equals(pendingToken)) return;
            var updates = new java.util.HashMap<Integer, Integer>();
            while (packet.hasRemaining()) {
                int index = Byte.toUnsignedInt(packet.get());
                int value = Short.toUnsignedInt(packet.getShort());
                if (index >= 128 || value > 1000 || updates.put(index, value) != null) return;
            }
            if (canvas != null) canvas.updateProgress(updates);
            else pendingProgress.putAll(updates);
            return;
        }
        if (path.equals("content/ui-close")) {
            if (bytes.length != 16) return;
            UUID handle = ContentWire.readToken(ByteBuffer.wrap(bytes));
            if (handle.equals(pendingToken)) {
                pendingUi = null;
                pendingToken = null;
                pendingProgress.clear();
                pendingLabels.clear();
            }
            if (minecraft.gui.screen() instanceof CanvasScreen canvas && canvas.matches(handle))
                minecraft.gui.setScreen(null);
            return;
        }
        if (path.equals("content/particles")) {
            receiveParticles(minecraft, bytes);
            return;
        }
        boolean positional = path.equals("content/spatial-sound");
        if (positional || path.equals("content/notice-sound")) {
            receiveShortSound(minecraft, positional, bytes);
            return;
        }
        if (path.equals("content/playlist")) {
            if (canPlayMusic()) receivePlaylist(minecraft, bytes);
            return;
        }
        if (path.equals("content/music")) {
            if (canPlayMusic()) receiveMusic(minecraft, bytes);
            return;
        }
        if (path.equals("content/motionblur")) {
            if (reducedMotion || !allows(ContentWire.CAMERA) || bytes.length != 5) return;
            var payload = ByteBuffer.wrap(bytes);
            int milliseconds = payload.getInt();
            int strength = payload.get();
            if (milliseconds < 250 || milliseconds > 30_000 || strength < 1 || strength > 5) return;
            motionBlurStrength = strength;
            motionBlurUntil = System.nanoTime() + milliseconds * 1_000_000L;
            return;
        }
        if (path.equals("content/hud")) {
            if (!allows(ContentWire.HUD)) return;
            try { hud = HudWire.decode(bytes); }
            catch (IOException | IllegalArgumentException invalid) { }
            return;
        }
        if (path.equals("content/content")) {
            accept(minecraft, bytes);
        } else if (path.equals("content/refresh")) {
            long now = System.nanoTime();
            if (bytes.length != 0 || !requested || (lastRefresh != 0 && now - lastRefresh < 1_000_000_000L)) return;
            lastRefresh = now;
            if (minecraft.gui.screen() instanceof CanvasScreen || minecraft.gui.screen() == consent ||
                minecraft.gui.screen() == loading) minecraft.gui.setScreen(null);
            resetTransfer();
            reloading = true;
        } else if (!menusDisabled && complete && packedUi != null && path.startsWith("content/ui/") && path.length() <= 24) {
            String[] parts = path.split("/", -1);
            if (parts.length != 4) return;
            try {
                int offset = Integer.parseInt(parts[2]);
                int total = Integer.parseInt(parts[3]);
                if (total < ContentWire.MENU_TOKEN_BYTES || total > ContentWire.MENU_FRAME_MAX ||
                    offset < 0 || offset >= total || offset % ContentWire.CHUNK != 0 ||
                    bytes.length != Math.min(ContentWire.CHUNK, total - offset)) return;
                if (offset == 0) {
                    uiFrame = new byte[total];
                    uiOffset = 0;
                }
                if (uiFrame == null || uiFrame.length != total || uiOffset != offset) return;
                System.arraycopy(bytes, 0, uiFrame, offset, bytes.length);
                uiOffset += bytes.length;
                lastMenuChunkAt = System.nanoTime();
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
    void pauseOpened() { pendingUi = null; pendingToken = null; pendingProgress.clear(); pendingLabels.clear(); resumeUiAt = System.nanoTime() + 10_000_000_000L; }

    private void resetTransfer() {
        stopAudio();
        nextMusic = nextShortSound = nextParticles = 0;
        requested = complete = hideVanilla = false;
        offeredSize = offeredFlags = 0;
        offer = null;
        consent = null;
        data = hash = uiFrame = null;
        uiOffset = 0;
        hud = java.util.List.of();
        motionBlurUntil = 0;
        packedUi = pendingUi = null;
        pendingToken = null;
        pendingProgress.clear();
        pendingLabels.clear();
        received = waitTicks = 0;
        lastChunkAt = 0;
        loading = null;
        reloading = false;
    }

    boolean holdWorldScreen(Minecraft minecraft) {
        if (!connected(minecraft) || minecraft.player == null || minecraft.level == null) return false;
        if (session != active.get()) {
            consentRevoked = false;
            resetTransfer();
            session = active.get();
            hideVanilla = false;
        }
        if (consentRevoked || reloading) return false;
        if (!requested) {
            requested = true;
            send("ready");
        }
        return !complete && offeredSize == 0 && waitTicks < 40;
    }

    boolean drawingWorldContent(Minecraft minecraft) {
        return connected(minecraft) && requested && !complete && offeredSize == 0 && !reloading && waitTicks < 40;
    }

    private void tick(Minecraft minecraft) {
        long now = System.nanoTime();
        if (uiFrame != null && now - lastMenuChunkAt >= DOWNLOAD_IDLE_NANOS) {
            uiFrame = null;
            uiOffset = 0;
        }
        if ((music != null || outgoingMusic != null) && connected(minecraft)) tickMusic(minecraft, now);
        if (!connected(minecraft)) {
            if (session != null) {
                resetTransfer();
                session = null;
                hideVanilla = false;
                lastAutomaticOpen = resumeUiAt = lastRefresh = nextOfferRequest = 0;
            }
            return;
        }
        Connection current = active.get();
        if (session != current) {
            consentRevoked = false;
            resetTransfer();
            session = current;
            hideVanilla = false;
        }
        if (consentRevoked) return;
        var screen = minecraft.gui.screen();
        if (!requested && minecraft.player != null && minecraft.level != null && screen == null) {
            requested = true;
            send("ready");
        }
        if (!complete && offeredSize > 0 && data == null) {
            if (screen == null && consent == null) {
                consent = new ConsentScreen();
                minecraft.gui.setScreen(consent);
            }
            return;
        }
        if (requested && !complete && data == null && waitTicks > 0 && waitTicks % 10 == 0)
            send("ready");
        if (requested && !complete) {
            boolean timedOut = data == null ? ++waitTicks > 400 :
                now - lastChunkAt >= DOWNLOAD_IDLE_NANOS || now - shownAt >= DOWNLOAD_MAX_NANOS;
            if (timedOut) {
                cancelDownload();
                if (minecraft.gui.screen() == loading) minecraft.gui.setScreen(null);
                if (minecraft.player != null) minecraft.player.sendOverlayMessage(Component.literal(promptText("ServerLayer download timed out", "De ServerLayer-download duurde te lang")));
                return;
            }
        }
        if (complete && minecraft.gui.screen() == loading && System.nanoTime() - shownAt >= 450_000_000L)
            minecraft.gui.setScreen(null);
        if (complete && (minecraft.gui.screen() == null || minecraft.gui.screen() instanceof CanvasScreen) && pendingUi != null) {
            if (System.nanoTime() - lastAutomaticOpen < 500_000_000L) { pendingUi = null; return; }
            UUID token = pendingToken;
            var canvas = new CanvasScreen(pendingUi, token, token == null ? null : id -> action(token, id), () -> {
                if (token != null) send("dismiss/" + token);
            }, this::reducedMotion);
            canvas.updateProgress(pendingProgress);
            pendingLabels.forEach(canvas::updateLabel);
            minecraft.gui.setScreen(canvas);
            if (token != null && minecraft.gui.screen() == canvas) send("opened/" + token);
            lastAutomaticOpen = System.nanoTime();
            pendingUi = null;
            pendingToken = null;
            pendingProgress.clear();
            pendingLabels.clear();
        }
    }

    boolean hasContentConsent() {
        return packedUi != null && !consentRevoked;
    }

    java.util.List<String> activeContentDetails() {
        if (consentRevoked) return java.util.List.of("Permission withdrawn. You can request content again.");
        if (!hasContentConsent()) return java.util.List.of("No server content is active.");
        var lines = new java.util.ArrayList<String>();
        lines.add(String.format(Locale.ROOT, "Package downloaded: %.1f KB", offeredSize / 1000.0));
        lines.add(menusDisabled ? "Server menus (blocked locally)" : "Custom menus and images");
        if (allows(ContentWire.OPEN_ON_JOIN) && !menusDisabled) lines.add("Can open a menu after the download");
        if (allows(ContentWire.HUD)) lines.add("On-screen HUD information");
        if (allows(ContentWire.CAMERA)) lines.add(reducedMotion ? "Camera effects (blocked locally)" : "Camera effects");
        if (allows(ContentWire.MUSIC)) lines.add(musicMuted ? "Server music (muted locally)" : "Background music");
        if (allows(ContentWire.FEEDBACK)) lines.add("Notices and notification sounds");
        if (allows(ContentWire.PARTICLES))
            lines.add(particlesDisabled ? "ServerLayer particles (blocked locally)" : "Particles around your character");
        if (allows(ContentWire.POSITIONAL_SOUND)) lines.add("Short sounds in the world");
        if (hideVanilla) lines.add("ServerLayer disconnect button");
        return lines;
    }

    boolean canRequestContent() {
        return (consentRevoked || complete && packedUi == null) && nextOfferRequest - System.nanoTime() <= 0;
    }

    boolean requestContent(Minecraft minecraft) {
        if (!canRequestContent() || !connected(minecraft)) return false;
        nextOfferRequest = System.nanoTime() + 2_000_000_000L;
        resetTransfer();
        consentRevoked = false;
        requested = true;
        reloading = true;
        send("reoffer");
        return true;
    }

    void revokeConsent() {
        if (!hasContentConsent()) return;
        send("revoke");
        resetTransfer();
        consentRevoked = true;
    }

    void clearBackendState() {
        resetTransfer();
        session = null;
        consentRevoked = false;
        lastAutomaticOpen = resumeUiAt = lastRefresh = nextOfferRequest = 0;
    }

    void terminateSession() {
        cancelDownload();
        resetTransfer();
        session = null;
        lastAutomaticOpen = resumeUiAt = lastRefresh = nextOfferRequest = 0;
    }

    private void cancelDownload() {
        if (complete) return;
        if (data != null && offer != null) send("cancel/" + offer);
        complete = true;
        data = hash = null;
    }

    private void accept(Minecraft minecraft, byte[] bytes) {
        if (!requested || complete || bytes.length < 5) return;
        try {
            ByteBuffer packet = ByteBuffer.wrap(bytes);
            int type = packet.get();
            if (type == 0) {
                if (offeredSize != 0 || bytes.length != ContentWire.MANIFEST_SIZE) throw new IOException("Invalid manifest");
                int size = packet.getInt();
                int flags = Byte.toUnsignedInt(packet.get());
                if (size <= 0 || size > ContentWire.MAX || (flags & ~ContentWire.KNOWN_FLAGS) != 0)
                    throw new IOException("Invalid manifest");
                offeredSize = size;
                offeredFlags = flags;
                offer = ContentWire.readToken(packet);
                hash = new byte[32];
                packet.get(hash);
                return;
            }
            if (data == null) return;
            if (type != 1 || packet.getInt() != received || !packet.hasRemaining()
                || packet.remaining() > ContentWire.CHUNK || packet.remaining() > data.length - received)
                throw new IOException("Invalid transfer");
            int length = packet.remaining();
            packet.get(data, received, length);
            received += length;
            lastChunkAt = System.nanoTime();
            if (received != data.length) return;
            MessageDigest fingerprint = MessageDigest.getInstance("SHA-256");
            fingerprint.update((byte) offeredFlags);
            if (!MessageDigest.isEqual(hash, fingerprint.digest(data)))
                throw new IOException("Invalid content hash");
            packedUi = ContentWire.decode(data);
            hideVanilla = (offeredFlags & ContentWire.REPLACE_DISCONNECT) != 0;
            complete = true;
            org.slf4j.LoggerFactory.getLogger("ServerLayer").info("Loaded {} bytes of server content", received);
            send("loaded/" + offer);
        } catch (IOException | IllegalArgumentException | NoSuchAlgorithmException invalid) {
            org.slf4j.LoggerFactory.getLogger("ServerLayer").warn("Rejected server content after {} bytes ({})", received, invalid.getClass().getSimpleName());
            cancelDownload();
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
            pendingProgress.clear();
            pendingLabels.clear();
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
        graphics.centeredText(font, complete && total > 0 ? promptText("Server content loaded", "Serverinhoud geladen") : promptText("Loading server content", "Serverinhoud laden"), width / 2, y - 12, 0xFFFFFFFF);
        graphics.fill(x, y, x + bar, y + 3, 0xFF343434);
        graphics.fill(x, y, x + filled, y + 3, 0xFFB0E3F3);
        String progress = total == 0 ? promptText("Requesting server content...", "Serverinhoud opvragen…") :
            String.format(Locale.ROOT, "%.4f MB / %.4f MB", received / 1_000_000.0, total / 1_000_000.0);
        graphics.centeredText(font, progress, width / 2, y + 8, 0xFFD1D9E0);
    }

    // Keep consent wording local to the mod, outside resource-pack language overrides.
    private static String promptText(String english, String dutch) {
        return "nl_nl".equals(Minecraft.getInstance().getLanguageManager().getSelected()) ? dutch : english;
    }

    private final class ConsentScreen extends net.minecraft.client.gui.screens.Screen {
        private final java.util.List<String> lines = explanation();
        private final String size = String.format(Locale.ROOT, "%.1f KB", offeredSize / 1000.0);

        ConsentScreen() { super(Component.literal(promptText("Server content", "Serverinhoud"))); }

        @Override protected void init() {
            int buttonWidth = Math.max(1, Math.min(126, (width - 24) / 2));
            int middle = width / 2;
            addRenderableWidget(net.minecraft.client.gui.components.Button.builder(
                Component.literal(promptText("Accept download", "Download toestaan")), button -> acceptOffer())
                .bounds(middle - buttonWidth - 4, buttonsY(), buttonWidth, 20).build());
            addRenderableWidget(net.minecraft.client.gui.components.Button.builder(
                Component.literal(promptText("Skip", "Overslaan")), button -> onClose())
                .bounds(middle + 4, buttonsY(), buttonWidth, 20).build());
        }

        private int buttonsY() { return Math.max(0, Math.min(height - 24, height / 2 + 58)); }

        private java.util.List<String> explanation() {
            var lines = new java.util.ArrayList<String>();
            lines.add(promptText("Adds menus, buttons and images.", "Voegt menu’s, knoppen en afbeeldingen toe."));
            if ((offeredFlags & ContentWire.OPEN_ON_JOIN) != 0)
                lines.add(promptText("Can open a menu after the download.", "Kan na de download zelf een menu openen."));
            if ((offeredFlags & ContentWire.HUD) != 0) lines.add(promptText("Shows information on your screen.", "Toont informatie op je scherm."));
            if ((offeredFlags & ContentWire.CAMERA) != 0) lines.add(promptText("Can play visual effects like blur.", "Kan je beeld tijdelijk vervagen."));
            if ((offeredFlags & ContentWire.REPLACE_DISCONNECT) != 0) lines.add(promptText("Moves Disconnect to the bottom right.", "Verplaatst de knop Verbinding verbreken naar rechtsonder."));
            if ((offeredFlags & ContentWire.FEEDBACK) != 0) lines.add(promptText("Shows notices and plays alerts.", "Toont meldingen en speelt meldingsgeluiden af."));
            if ((offeredFlags & ContentWire.MUSIC) != 0) lines.add(promptText("Can play background music.", "Kan achtergrondmuziek afspelen."));
            if ((offeredFlags & ContentWire.PARTICLES) != 0) lines.add(promptText("Shows particles around your player.", "Toont deeltjeseffecten rond je speler."));
            if ((offeredFlags & ContentWire.POSITIONAL_SOUND) != 0) lines.add(promptText("Can play short sounds nearby.", "Kan korte geluiden in je buurt afspelen."));
            return lines;
        }

        private void acceptOffer() {
            if (consent != this || !connected(minecraft) || complete || offeredSize == 0) return;
            data = new byte[offeredSize];
            waitTicks = 0;
            loading = new LoadingScreen();
            shownAt = lastChunkAt = System.nanoTime();
            minecraft.gui.setScreen(loading);
            send("accept/" + offer);
        }

        @Override public void onClose() {
            complete = true;
            minecraft.gui.setScreen(null);
        }

        @Override public boolean isPauseScreen() { return false; }

        @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
            super.extractRenderState(graphics, mouseX, mouseY, tick);
            String heading = promptText("Download server content?", "Serverinhoud downloaden?");
            int textWidth = Math.max(font.width(heading), font.width(size));
            for (String line : lines) textWidth = Math.max(textWidth, font.width(line));
            int textHeight = 26 + lines.size() * 11;
            float scale = Math.min(1f, Math.min(Math.max(1, width - 12) / (float) textWidth,
                Math.max(1, buttonsY() - 12) / (float) textHeight));
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(width / 2f, Math.max(2f, (buttonsY() - textHeight * scale) / 2f));
            pose.scale(scale, scale);
            graphics.centeredText(font, heading, 0, 0, 0xFFFFFFFF);
            graphics.centeredText(font, size, 0, 12, 0xFFD1D9E0);
            int y = 26;
            for (String line : lines) {
                graphics.centeredText(font, line, 0, y, 0xFFE3EBEF);
                y += 11;
            }
            pose.popMatrix();
        }
    }

    private final class LoadingScreen extends ProtectedControls.ProtectedScreen {
        LoadingScreen() { super(Component.literal(promptText("Loading server content", "Serverinhoud laden"))); }

        @Override protected void init() {
            addRenderableWidget(net.minecraft.client.gui.components.Button.builder(Component.literal(promptText("Cancel download", "Download annuleren")),
                button -> onClose()).bounds(width / 2 - 65, height / 2 + 26, 130, 20).build());
        }

        @Override protected void beforeClose() {
            if (loading == this) cancelDownload();
        }

        @Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
            drawProgress(graphics, font, width, height / 2);
            super.extractRenderState(graphics, mouseX, mouseY, tick);
        }
    }

}
