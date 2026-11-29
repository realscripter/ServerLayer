package io.github.realscripter.serverlayer.api;

import java.util.UUID;

/** Sends a plain-text notification to a consenting player. Call on Paper's main thread. */
public interface ServerLayerFeedback {
    enum Placement { ACTION_BAR, TITLE }
    enum Cue { NONE, NOTICE, SUCCESS }

    boolean notify(UUID player, Placement placement, String text, Cue cue);
}
