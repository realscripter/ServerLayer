package io.github.realscripter.serverlayer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.Connection;

final class ContentCache {
    private ContentCache() {}

    static byte[] read(Connection connection, int size) throws IOException {
        Path file = file(connection);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) != size) return null;
        try (var stream = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = stream.readNBytes(size + 1);
            return bytes.length == size ? bytes : null;
        }
    }

    static void save(Connection connection, byte[] bytes) throws IOException {
        Path file = file(connection);
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "server-content-", ".part");
        try {
            Files.write(temporary, bytes);
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static Path file(Connection connection) {
        String address = connection.getRemoteAddress().toString();
        String key = UUID.nameUUIDFromBytes(address.getBytes(StandardCharsets.UTF_8)).toString();
        return FabricLoader.getInstance().getGameDir().resolve("serverlayer-content-cache").resolve(key + ".bin");
    }
}
