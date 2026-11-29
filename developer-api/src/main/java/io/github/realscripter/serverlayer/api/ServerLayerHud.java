package io.github.realscripter.serverlayer.api;

import java.util.UUID;

/** Client-owned HUD slot for a server plugin's plain-text status. Call on Paper's main thread. */
public interface ServerLayerHud {
    boolean show(UUID player, String text);
}
