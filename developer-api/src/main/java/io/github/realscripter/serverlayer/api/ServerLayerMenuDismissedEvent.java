package io.github.realscripter.serverlayer.api;

import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** Fires when a connected client dismisses its current canvas through its close control. */
public final class ServerLayerMenuDismissedEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final UUID handle;

    public ServerLayerMenuDismissedEvent(Player player, UUID handle) {
        super(player);
        this.handle = handle;
    }

    public UUID getHandle() { return handle; }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
