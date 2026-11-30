package io.github.realscripter.serverlayer;

import java.util.HexFormat;
import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

public final class ServerLayerPlugin extends JavaPlugin implements Listener {
    private static final int MAX_PENDING = 32;
    private final Semaphore permits = new Semaphore(MAX_PENDING);
    private volatile PlayContent content;
    private boolean required;
    private int timeout;
    private volatile boolean accepting;
    private volatile boolean supportedConnection;
    private String connectionMode;

    @Override public void onEnable() {
        saveDefaultConfig();
        required = getConfig().getBoolean("required", true);
        timeout = Math.clamp(getConfig().getInt("timeout-seconds", 10), 1, 10);
        var proxies = YamlConfiguration.loadConfiguration(new java.io.File("config/paper-global.yml"));
        connectionMode = getConfig().getString("connection-mode", "direct");
        boolean velocity = proxies.getBoolean("proxies.velocity.enabled");
        boolean legacy = YamlConfiguration.loadConfiguration(new java.io.File("spigot.yml")).getBoolean("settings.bungeecord");
        boolean supportedMode = switch (connectionMode) {
            case "direct" -> !velocity;
            case "velocity" -> velocity && proxies.getBoolean("proxies.velocity.online-mode")
                && !proxies.getString("proxies.velocity.secret", "").isBlank() && !getServer().getOnlineMode();
            default -> false;
        };
        supportedConnection = supportedMode && !legacy && Protocol.MINECRAFT.equals(getServer().getMinecraftVersion())
            && !getServer().getPluginManager().isPluginEnabled("ViaVersion")
            && !getServer().getPluginManager().isPluginEnabled("ProtocolSupport");
        getServer().getPluginManager().registerEvents(this, this);
        content = new PlayContent(this);
        accepting = true;
        getLogger().info("ServerLayer " + getPluginMeta().getVersion() + " ready. Connection mode: " + connectionMode + " (supported: " + supportedConnection + ")");
    }

    @EventHandler public void configure(AsyncPlayerConnectionConfigureEvent event) {
        var connection = event.getConnection();
        if (!supportedConnection && !required && !content.requiresDownload()) return;
        if (!accepting || !supportedConnection) {
            connection.disconnect(Component.text("ServerLayer requires Minecraft 26.3 with a direct connection or authenticated Velocity modern forwarding."));
            return;
        }
        if (!permits.tryAcquire()) {
            connection.disconnect(Component.text("ServerLayer is busy. Please reconnect."));
            return;
        }
        try {
            var handshake = new Handshake(System.nanoTime() + TimeUnit.SECONDS.toNanos(timeout));
            byte[] challenge = handshake.challenge();
            var key = new NamespacedKey(Protocol.NAMESPACE, Protocol.COOKIE_PREFIX + HexFormat.of().formatHex(challenge));
            byte[] reply = connection.retrieveCookie(key).completeOnTimeout(null, timeout, TimeUnit.SECONDS).join();
            if (reply == null) handshake.abort();
            else handshake.accept(reply, System.nanoTime());
            if (accepting && handshake.result().join())
                content.configure(connection);
            if ((required || content.requiresDownload()) && connection.isConnected() &&
                (!accepting || !handshake.result().join())) {
                connection.disconnect(compatibilityMessage(reply == null));
            }
        } catch (RuntimeException error) {
            if (connection.isConnected()) connection.disconnect(Component.text("ServerLayer handshake failed."));
        } finally {
            permits.release();
        }
    }

    private Component compatibilityMessage(boolean missing) {
        return Component.text("ServerLayer", NamedTextColor.AQUA)
            .append(Component.text("\n\n"))
            .append(Component.text(missing ? "ServerLayer is required to join this server."
                : "This ServerLayer version is incompatible.", NamedTextColor.RED))
            .append(Component.text("\n\nMinecraft  ", NamedTextColor.GRAY))
            .append(Component.text(Protocol.MINECRAFT, NamedTextColor.WHITE))
            .append(Component.text("\nServerLayer  ", NamedTextColor.GRAY))
            .append(Component.text(getPluginMeta().getVersion(), NamedTextColor.WHITE))
            .append(Component.text("\n\nInstall the matching client mod and reconnect.", NamedTextColor.GRAY))
            .append(Component.text("\ngithub.com/realscripter/ServerLayer/releases", NamedTextColor.AQUA));
    }

    @Override public void onDisable() {
        accepting = false;
        if (content != null) content.close();
    }

    @Override public java.util.List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("serverlayer.admin")) return java.util.List.of();
        if (command.getName().equals("customeffect")) {
            var choices = switch (args.length) {
                case 1 -> java.util.List.of("motionblur", "music", "stopmusic", "particles");
                case 2 -> java.util.List.of("1", "3", "5", "10");
                case 3 -> java.util.List.of("1", "2", "3", "4", "5");
                default -> java.util.List.<String>of();
            };
            return choices.stream().filter(word -> word.startsWith(args[args.length - 1])).toList();
        }
        if (args.length != 1) return java.util.List.of();
        String prefix = args[0].toLowerCase(java.util.Locale.ROOT);
        return java.util.List.of("status", "version", "reload", "log").stream()
            .filter(word -> word.startsWith(prefix)).toList();
    }

    private boolean customEffect(CommandSender sender, String[] args) {
        if (!(sender instanceof org.bukkit.entity.Player player)) {
            sender.sendMessage("Run this command in game.");
            return true;
        }
        if (args.length == 0) return false;
        var id = player.getUniqueId();
        switch (args[0]) {
            case "music" -> {
                if (args.length != 1) return false;
                if (!content.playMusic(id, "minecraft:music.game", 30, 60, false))
                    sender.sendMessage("Enable music in the config and accept the server content first.");
                return true;
            }
            case "stopmusic" -> {
                return args.length == 1 && content.stopMusic(id);
            }
            case "particles" -> {
                if (args.length != 1) return false;
                if (!content.burst(id, io.github.realscripter.serverlayer.api.ServerLayerMedia.Burst.SPARKS, 24))
                    sender.sendMessage("Enable particles in the config and accept the server content first.");
                return true;
            }
            default -> { }
        }
        if (args.length != 3 || !args[0].equalsIgnoreCase("motionblur")) return false;
        try {
            double seconds = Double.parseDouble(args[1]);
            int strength = Integer.parseInt(args[2]);
            if (!Double.isFinite(seconds) || seconds < 0.25 || seconds > 30 || strength < 1 || strength > 5) {
                sender.sendMessage("Duration must be 0.25–30 seconds and strength must be 1–5.");
                return true;
            }
            if (!content.motionBlur(player, (int) Math.round(seconds * 1000), strength))
                sender.sendMessage("Accept and load the server package first. Camera effects must also be enabled.");
        } catch (NumberFormatException invalid) {
            return false;
        }
        return true;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equals("customeffect")) return customEffect(sender, args);
        if (args.length == 1 && args[0].equals("reload")) { content.reload(sender); return true; }
        if (args.length == 1 && args[0].equals("log")) { content.log(sender); return true; }
        if (args.length > 1 || (args.length == 1 && !args[0].equals("status") && !args[0].equals("version"))) return false;
        sender.sendMessage("ServerLayer " + getPluginMeta().getVersion() + " · Minecraft " + Protocol.MINECRAFT
            + " · Required: " + required + " · Connection: " + connectionMode + " · Supported: " + supportedConnection + " · Pending: " + (MAX_PENDING - permits.availablePermits()));
        return true;
    }
}
