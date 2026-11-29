package io.github.realscripter.serverlayer.api;

import java.util.UUID;

/** Session-scoped media for players who accepted the relevant capabilities. Use on Paper's main thread. */
public interface ServerLayerMedia {
    enum Burst { SPARKS, SMOKE, HEARTS, PORTAL }

    /** Starts one track from Minecraft or the active resource packs. Replaces the previous track. */
    boolean playMusic(UUID player, String soundId, int seconds, int volumePercent, boolean loop);

    boolean stopMusic(UUID player);

    /** Sends a small cosmetic burst around this player, visible only to them. */
    boolean burst(UUID player, Burst effect, int count);
}
