package io.github.realscripter.serverlayer;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

record ClientPreferences(boolean menusDisabled, boolean reducedMotion, boolean musicMuted, boolean particlesDisabled) {
    private static final int MAX_BYTES = 1024;
    private static final ClientPreferences DEFAULTS = new ClientPreferences(false, false, false, false);

    static ClientPreferences load() {
        Path file = file();
        if (Files.notExists(file)) return DEFAULTS;
        try (var input = Files.newInputStream(file)) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new IOException("Settings file is too large");
            var properties = new Properties();
            properties.load(new StringReader(new String(bytes, StandardCharsets.UTF_8)));
            return new ClientPreferences(
                Boolean.parseBoolean(properties.getProperty("menus-disabled")),
                Boolean.parseBoolean(properties.getProperty("reduced-motion")),
                Boolean.parseBoolean(properties.getProperty("music-muted")),
                Boolean.parseBoolean(properties.getProperty("particles-disabled")));
        } catch (IOException | IllegalArgumentException failure) {
            LoggerFactory.getLogger("ServerLayer").warn("Could not read local preferences.", failure);
            return DEFAULTS;
        }
    }

    void save() {
        Path file = file();
        Path temporary = null;
        try {
            Path folder = Files.createDirectories(file.getParent());
            temporary = Files.createTempFile(folder, "serverlayer-client-", ".tmp");
            Files.writeString(temporary, "menus-disabled=" + menusDisabled + "\n"
                + "reduced-motion=" + reducedMotion + "\n" + "music-muted=" + musicMuted + "\n"
                + "particles-disabled=" + particlesDisabled + "\n",
                StandardCharsets.UTF_8);
            try {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
            temporary = null;
        } catch (IOException failure) {
            LoggerFactory.getLogger("ServerLayer").warn("Could not save local preferences.", failure);
        } finally {
            if (temporary != null) {
                try { Files.deleteIfExists(temporary); }
                catch (IOException cleanup) {
                    LoggerFactory.getLogger("ServerLayer").debug("Could not clean up temporary preferences.", cleanup);
                }
            }
        }
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("serverlayer-client.properties");
    }
}
