package io.github.realscripter.serverlayer;

import io.papermc.paper.connection.PlayerConfigurationConnection;
import io.papermc.paper.connection.PlayerConnection;
import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

public final class ServerLayerPlugin extends JavaPlugin implements Listener {
    private static final int MAX_PENDING = 32;
    private final Semaphore permits = new Semaphore(MAX_PENDING);
    private final Map<PlayerConfigurationConnection, Handshake> pending = new ConcurrentHashMap<>();
    private boolean required;
    private int timeout;
    private volatile boolean accepting;
    private volatile boolean directOnly;
    private Paper26Transport transport;

    @Override public void onEnable() {
        saveDefaultConfig();
        required = getConfig().getBoolean("required", true);
        timeout = Math.clamp(getConfig().getInt("timeout-seconds", 10), 1, 10);
        var proxies = YamlConfiguration.loadConfiguration(new java.io.File("config/paper-global.yml"));
        directOnly = Protocol.MINECRAFT.equals(getServer().getMinecraftVersion())
            && !proxies.getBoolean("proxies.velocity.enabled")
            && !YamlConfiguration.loadConfiguration(new java.io.File("spigot.yml")).getBoolean("settings.bungeecord")
            && !getServer().getPluginManager().isPluginEnabled("ViaVersion")
            && !getServer().getPluginManager().isPluginEnabled("ProtocolSupport");
        if (directOnly) {
            try {
                transport = new Paper26Transport();
            } catch (ReflectiveOperationException | RuntimeException failure) {
                directOnly = false;
                getLogger().log(java.util.logging.Level.SEVERE, "Paper 26.2 transport unavailable", failure);
            }
        }
        getServer().getMessenger().registerIncomingPluginChannel(this, Protocol.REPLY,
            new org.bukkit.plugin.messaging.PluginMessageListener() {
                @Override public void onPluginMessageReceived(String channel, Player player, byte[] bytes) {}
                @Override public void onPluginMessageReceived(String channel, PlayerConnection connection, byte[] bytes) {
                    var state = pending.get(connection);
                    if (state != null) state.accept(bytes, System.nanoTime());
                }
            });
        getServer().getPluginManager().registerEvents(this, this);
        accepting = true;
        getLogger().info("ServerLayer " + Protocol.VERSION + " ready. Direct 26.2 configuration: " + directOnly);
    }

    @EventHandler public void configure(AsyncPlayerConnectionConfigureEvent event) {
        var connection = event.getConnection();
        if (!accepting || !directOnly) {
            connection.disconnect(Component.text("ServerLayer requires a direct Minecraft 26.2 connection."));
            return;
        }
        if (!permits.tryAcquire()) {
            connection.disconnect(Component.text("ServerLayer is busy. Please reconnect."));
            return;
        }
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeout);
        var handshake = new Handshake(until);
        try {
            pending.put(connection, handshake);
            transport.send(connection, handshake.challenge());
            Boolean valid = handshake.result().completeOnTimeout(null, timeout, TimeUnit.SECONDS).join();
            if (!Boolean.TRUE.equals(valid) && required && connection.isConnected())
                connection.disconnect(compatibilityMessage(valid == null));
        } catch (RuntimeException error) {
            if (connection.isConnected()) connection.disconnect(Component.text("ServerLayer handshake failed."));
        } finally {
            handshake.abort();
            pending.remove(connection, handshake);
            permits.release();
        }
    }

    private static Component compatibilityMessage(boolean missing) {
        return Component.text("ServerLayer", NamedTextColor.AQUA, TextDecoration.BOLD)
            .append(Component.text("\n\n"))
            .append(Component.text(missing ? "ServerLayer is required to join this server."
                : "This ServerLayer version is incompatible.", NamedTextColor.RED))
            .append(Component.text("\n\nMinecraft  ", NamedTextColor.GRAY))
            .append(Component.text(Protocol.MINECRAFT, NamedTextColor.WHITE))
            .append(Component.text("\nServerLayer  ", NamedTextColor.GRAY))
            .append(Component.text(Protocol.VERSION, NamedTextColor.WHITE))
            .append(Component.text("\n\nInstall the matching client mod and reconnect.", NamedTextColor.GRAY))
            .append(Component.text("\ngithub.com/realscripter/ServerLayer/releases", NamedTextColor.AQUA));
    }

    @Override public void onDisable() {
        accepting = false;
        pending.values().forEach(Handshake::abort);
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 1 || (args.length == 1 && !args[0].equals("status") && !args[0].equals("version"))) return false;
        sender.sendMessage("ServerLayer " + Protocol.VERSION + " · Minecraft " + Protocol.MINECRAFT
            + " · Required: " + required + " · Direct: " + directOnly + " · Pending: " + pending.size());
        return true;
    }
}
