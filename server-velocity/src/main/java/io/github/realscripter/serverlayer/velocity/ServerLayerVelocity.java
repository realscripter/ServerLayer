package io.github.realscripter.serverlayer.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import java.io.IOException;
import io.github.realscripter.serverlayer.NetworkModPackage;
import io.github.realscripter.serverlayer.NetworkModWire;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import org.slf4j.Logger;

public final class ServerLayerVelocity {
    private static final MinecraftChannelIdentifier CHANNEL =
        MinecraftChannelIdentifier.from(NetworkModWire.CHANNEL);

    private final ProxyServer proxy;
    private final Logger logger;
    private final Path directory;
    private static final long MIN_REPLY_INTERVAL_NANOS = 20_000_000L;
    private volatile NetworkPackage networkPackage;
    private final java.util.concurrent.ConcurrentMap<Player, Long> nextReply = new java.util.concurrent.ConcurrentHashMap<>();

    @Inject
    public ServerLayerVelocity(ProxyServer proxy, Logger logger, @DataDirectory Path directory) {
        this.proxy = proxy;
        this.logger = logger;
        this.directory = directory;
    }

    @Subscribe
    public void initialize(ProxyInitializeEvent event) {
        proxy.getChannelRegistrar().register(CHANNEL);
        Path path = directory.resolve("network-mod.jar");
        try {
            Files.createDirectories(directory);
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) return;
            try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
                byte[] bytes = input.readNBytes(NetworkModWire.MAX_PACKAGE_BYTES + 1);
                if (bytes.length == 0 || bytes.length > NetworkModWire.MAX_PACKAGE_BYTES) {
                    logger.warn("Network mod package must contain between 1 and {} bytes", NetworkModWire.MAX_PACKAGE_BYTES);
                    return;
                }
                NetworkModPackage.read(bytes);
                byte[] digest = NetworkModWire.digest(bytes);
                networkPackage = new NetworkPackage(bytes, digest);
                logger.info("Network mod package ready ({} bytes)", bytes.length);
            }
        } catch (IOException failure) {
            logger.error("Could not load the ServerLayer network package", failure);
        }
    }

    private final java.util.concurrent.ConcurrentMap<Player, VersionCheck> versionChecks =
        new java.util.concurrent.ConcurrentHashMap<>();

    @Subscribe
    public com.velocitypowered.api.event.EventTask verifyVersion(
            com.velocitypowered.api.event.player.configuration.PlayerConfigurationEvent event) {
        Player player = event.player();
        byte[] challenge = io.github.realscripter.serverlayer.Protocol.challenge();
        var key = net.kyori.adventure.key.Key.key("serverlayer", "proxy-handshake/"
            + java.util.HexFormat.of().formatHex(challenge));
        var accepted = new java.util.concurrent.CompletableFuture<Boolean>();
        var check = new VersionCheck(key, challenge, accepted);
        versionChecks.put(player, check);
        player.requestCookie(key);
        return com.velocitypowered.api.event.EventTask.resumeWhenComplete(accepted.completeOnTimeout(
            false, 5, java.util.concurrent.TimeUnit.SECONDS).thenAccept(valid -> {
                versionChecks.remove(player, check);
                if (!valid && player.isActive()) player.disconnect(net.kyori.adventure.text.Component.text(
                    "Install ServerLayer " + io.github.realscripter.serverlayer.Protocol.VERSION + " to join this network."));
            }));
    }

    @Subscribe
    public void receiveVersion(com.velocitypowered.api.event.player.CookieReceiveEvent event) {
        var key = event.getOriginalKey();
        if (!key.namespace().equals("serverlayer") || !key.value().startsWith("proxy-handshake/")) return;
        event.setResult(com.velocitypowered.api.event.player.CookieReceiveEvent.ForwardResult.handled());
        var check = versionChecks.get(event.getPlayer());
        if (check != null && check.key().equals(key)) {
            byte[] reply = event.getOriginalData();
            check.accepted().complete(reply != null && io.github.realscripter.serverlayer.Protocol.matches(check.challenge(), reply));
        }
    }

    private record VersionCheck(net.kyori.adventure.key.Key key, byte[] challenge,
                                java.util.concurrent.CompletableFuture<Boolean> accepted) {}

    @Subscribe
    public void receive(PluginMessageEvent event) {
        if (!CHANNEL.equals(event.getIdentifier())) return;
        event.setResult(PluginMessageEvent.ForwardResult.handled());
        if (!(event.getSource() instanceof Player player)) return;
        NetworkPackage pack = networkPackage;
        if (pack == null) return;
        byte[] request = event.getData();
        boolean offer = NetworkModWire.isOfferRequest(request);
        int offset = offer ? -1 : NetworkModWire.requestedOffset(request, pack.digest, pack.bytes.length);
        if (!offer && offset < 0) return;
        if (!allowReply(player)) return;
        if (offer) {
            player.sendPluginMessage(CHANNEL, NetworkModWire.offer(pack.bytes.length, pack.digest));
            return;
        }
        if (offset >= 0) player.sendPluginMessage(CHANNEL, NetworkModWire.chunk(pack.bytes, pack.digest, offset));
    }

    @Subscribe
    public void disconnect(DisconnectEvent event) {
        nextReply.remove(event.getPlayer());
    }

    private boolean allowReply(Player player) {
        long now = System.nanoTime();
        long next = now + MIN_REPLY_INTERVAL_NANOS;
        return nextReply.compute(player, (ignored, previous) ->
            previous != null && previous - now > 0 ? previous : next) == next;
    }

    private record NetworkPackage(byte[] bytes, byte[] digest) {}
}
