package io.github.realscripter.serverlayer;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import org.slf4j.LoggerFactory;

final class ReleaseUpdates {
    private static final String REPOSITORY = "https://github.com/realscripter/ServerLayer";
    private static final URI LATEST = URI.create("https://api.github.com/repos/realscripter/ServerLayer/releases/latest");
    private static final int MAX_ASSET = 16 * 1024 * 1024;

    static void start() {
        if (Boolean.getBoolean("serverlayer.disableUpdateDownloads")) return;
        Thread.ofVirtual().name("ServerLayer release check").start(() -> {
            try { check(); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            catch (Exception failure) {
                LoggerFactory.getLogger("ServerLayer").debug("GitHub update check failed", failure);
            }
        });
    }

    private static void check() throws Exception {
        try (var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL).build()) {
            var release = JsonParser.parseString(new String(fetch(client, LATEST, 512 * 1024), StandardCharsets.UTF_8))
                .getAsJsonObject();
            String tag = release.get("tag_name").getAsString();
            if (release.get("draft").getAsBoolean() || release.get("prerelease").getAsBoolean()
                || !tag.matches("v[0-9]{1,6}[.][0-9]{1,6}[.][0-9]{1,6}")) return;
            var installed = FabricLoader.getInstance().getModContainer("serverlayer").orElseThrow().getMetadata().getVersion();
            if (Version.parse(tag.substring(1)).compareTo(installed) <= 0) return;
            String name = "serverlayer-fabric-" + Protocol.MINECRAFT + "-" + tag.substring(1) + ".jar";
            for (var entry : release.getAsJsonArray("assets")) {
                JsonObject asset = entry.getAsJsonObject();
                if (!name.equals(asset.get("name").getAsString()) || !asset.has("digest") || asset.get("digest").isJsonNull()) continue;
                String digest = asset.get("digest").getAsString();
                int length = asset.get("size").getAsInt();
                if (!digest.matches("sha256:[a-f0-9]{64}") || length < 1 || length > MAX_ASSET) return;
                Path directory = FabricLoader.getInstance().getGameDir().resolve("serverlayer-updates");
                Path destination = directory.resolve(name);
                if (!Files.isRegularFile(destination) || Files.size(destination) != length ||
                    !matches(Files.readAllBytes(destination), digest)) {
                    byte[] bytes = fetch(client, URI.create(REPOSITORY + "/releases/download/" + tag + "/" + name), length);
                    if (bytes.length != length || !matches(bytes, digest)) throw new IOException("Release checksum mismatch");
                    Files.createDirectories(directory);
                    Path temporary = Files.createTempFile(directory, "serverlayer-", ".part");
                    try {
                        Files.write(temporary, bytes);
                        Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
                    } finally {
                        Files.deleteIfExists(temporary);
                    }
                }
                LoggerFactory.getLogger("ServerLayer").info("Update {} ready in {}. Update Paper and Fabric together.", tag, directory);
                Minecraft minecraft = Minecraft.getInstance();
                minecraft.execute(() -> SystemToast.add(minecraft.gui.toastManager(), new SystemToast.SystemToastId(),
                    Component.literal("ServerLayer " + tag + " downloaded"),
                    Component.literal("See serverlayer-updates. Update Paper too.")));
                return;
            }
        }
    }

    private static boolean matches(byte[] bytes, String digest) throws Exception {
        return ("sha256:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))).equals(digest);
    }

    private static byte[] fetch(HttpClient client, URI uri, int limit) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15))
            .header("User-Agent", "ServerLayer-ReleaseUpdater").GET().build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (var body = response.body()) {
            if (response.statusCode() != 200) throw new IOException("GitHub returned " + response.statusCode());
            byte[] bytes = body.readNBytes(limit + 1);
            if (bytes.length > limit) throw new IOException("GitHub response too large");
            return bytes;
        }
    }

    private ReleaseUpdates() {}
}
