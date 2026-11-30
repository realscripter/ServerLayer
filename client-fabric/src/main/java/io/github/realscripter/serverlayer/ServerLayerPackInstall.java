package io.github.realscripter.serverlayer;

import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.client.resources.server.DownloadedPackSource;

public final class ServerLayerPackInstall {
    private static final ThreadLocal<Boolean> INSTALLING = ThreadLocal.withInitial(() -> false);

    private ServerLayerPackInstall() {}

    public static boolean installing() { return INSTALLING.get(); }

    static void install(DownloadedPackSource source, UUID id, Path path) {
        INSTALLING.set(true);
        try { source.pushLocalPack(id, path); }
        finally { INSTALLING.remove(); }
    }
}
