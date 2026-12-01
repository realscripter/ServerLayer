package io.github.realscripter.serverlayer.api;

/**
 * Optional entrypoint for an independently installed Fabric mod.
 * Register under "serverlayer:client" in fabric.mod.json.
 * Callbacks run on the Minecraft client thread.
 */
public interface ClientExtension {
    /**
     * Starts features for the active server content. Return a cleanup callback
     * that removes those features when the content changes or the session ends.
     */
    Runnable activate(ClientSession session);
}
