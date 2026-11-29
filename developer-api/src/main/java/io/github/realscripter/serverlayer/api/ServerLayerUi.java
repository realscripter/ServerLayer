package io.github.realscripter.serverlayer.api;

import java.util.Optional;
import java.util.UUID;
import java.util.function.IntConsumer;

/** Get this service from Bukkit's ServicesManager. Call it on the Paper main thread. */
public interface ServerLayerUi {
    boolean isReady(UUID player);

    /** Opens or updates the player's canvas. The callback receives only IDs declared by this canvas. */
    boolean open(UUID player, Ui ui, IntConsumer action);

    /** Opens a canvas and returns the handle required to close that specific instance later. */
    Optional<UUID> openTracked(UUID player, Ui ui, IntConsumer action);

    /** Closes the matching canvas. A stale handle is ignored. */
    boolean close(UUID player, UUID handle);

    /** Updates one progress layer of a tracked menu. Layer indices follow the original canvas order. */
    boolean updateProgress(UUID player, UUID handle, int layerIndex, int thousandths);

    /** Replaces the plain text of a label in an open menu, preserving its position and color. */
    boolean updateLabel(UUID player, UUID handle, int layerIndex, String text);

    default Optional<UUID> openTracked(UUID player, UiScreen screen) {
        return openTracked(player, screen.canvas(), id -> screen.dispatch(player, id));
    }

    default boolean open(UUID player, UiScreen screen) {
        return open(player, screen.canvas(), id -> screen.dispatch(player, id));
    }
}
