package io.github.realscripter.serverlayer.api;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** Fires on Paper's main thread after the client acknowledges its current ServerLayer content. */
public final class ServerLayerReadyEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    public ServerLayerReadyEvent(Player player) { super(player); }
    @Override public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
