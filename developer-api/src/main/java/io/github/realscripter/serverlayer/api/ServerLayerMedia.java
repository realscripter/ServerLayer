package io.github.realscripter.serverlayer.api;

import java.util.UUID;

/** Session-scoped media for players who accepted the relevant capabilities. Use on Paper's main thread. */
public interface ServerLayerMedia {
    enum Burst { SPARKS, SMOKE, HEARTS, PORTAL }
    enum SpatialCue { DOOR_OPEN, DOOR_CLOSE, MACHINE_CLICK, CHIME, SPLASH, PORTAL }

    /** Starts one track from Minecraft or the active resource packs. Replaces the previous track. */
    boolean playMusic(UUID player, String soundId, int seconds, int volumePercent, boolean loop);

    record Track(String soundId, int seconds, int volumePercent) {}

    /** Plays up to eight tracks in order. Repeat is bounded by maxSeconds (up to 600). */
    boolean playPlaylist(UUID player, java.util.List<Track> tracks, boolean repeat, int maxSeconds);

    boolean stopMusic(UUID player);

    /** Sends a small cosmetic burst around this player, visible only to them. */
    boolean burst(UUID player, Burst effect, int count);

    /** Plays a short cue at a location within 16 blocks of the consenting player, using Minecraft's Blocks volume. */
    boolean playSpatialCue(UUID player, org.bukkit.Location origin, SpatialCue cue, int volumePercent, int pitchPercent);
}
