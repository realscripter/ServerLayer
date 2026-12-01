package io.github.realscripter.serverlayer;

import io.github.realscripter.serverlayer.api.ClientExtension;
import io.github.realscripter.serverlayer.api.ClientSession;
import java.util.ArrayList;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

final class ClientExtensions {
    private static final org.slf4j.Logger LOGGER = LoggerFactory.getLogger("ServerLayer/Extensions");
    private final ArrayList<Runnable> cleanups = new ArrayList<>();

    void activate(ClientSession session) {
        try {
            for (var entry : FabricLoader.getInstance().getEntrypointContainers("serverlayer:client", ClientExtension.class)) {
                try {
                    Runnable cleanup = entry.getEntrypoint().activate(session);
                    if (cleanup != null) cleanups.add(cleanup);
                } catch (RuntimeException | LinkageError failure) {
                    LOGGER.error("Could not activate extension {}", entry.getProvider().getMetadata().getId(), failure);
                }
            }
        } catch (RuntimeException | LinkageError failure) {
            LOGGER.error("Could not discover local extensions", failure);
        }
    }

    void stop() {
        while (!cleanups.isEmpty()) {
            try {
                cleanups.removeLast().run();
            } catch (RuntimeException | LinkageError failure) {
                LOGGER.error("Could not clean up local extension", failure);
            }
        }
    }
}
