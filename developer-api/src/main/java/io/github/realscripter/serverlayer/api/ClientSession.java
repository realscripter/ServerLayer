package io.github.realscripter.serverlayer.api;

import java.util.Set;

/** Read-only snapshot of the active, accepted ServerLayer package. */
public record ClientSession(String packageName, String description, long packageBytes,
                            Set<Capability> capabilities) {
    public ClientSession {
        capabilities = Set.copyOf(capabilities);
    }

    public enum Capability {
        MENUS, AUTO_OPEN_MENU, HUD, CAMERA_EFFECTS, MUSIC,
        FEEDBACK, PARTICLES, POSITIONAL_SOUND, RESOURCE_PACK
    }
}
