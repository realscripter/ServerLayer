package io.github.realscripter.serverlayer;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** This control is never constructed from server-supplied text, coordinates or actions. */
final class ProtectedControls {
    static final int FOOTER = 50;
    private ProtectedControls() {}

    static void install(ClientContent content) {
        ScreenEvents.AFTER_INIT.register((minecraft, screen, width, height) -> {
            if (!content.connected(minecraft) || !(screen instanceof PauseScreen || screen instanceof ProtectedScreen)) return;
            if (screen instanceof PauseScreen) content.pauseOpened();
            var widgets = Screens.getWidgets(screen);
            if (screen instanceof PauseScreen && content.hideVanilla()) {
                for (var widget : widgets) {
                    if (widget instanceof Button && widget.getMessage().getContents() instanceof TranslatableContents translated
                        && (translated.getKey().equals("menu.disconnect") || translated.getKey().equals("menu.returnToMenu"))) {
                        widget.visible = false;
                        widget.active = false;
                    }
                }
            }
            int x = Math.max(4, width - 111);
            widgets.add(Button.builder(Component.literal("Disconnect"), button -> {
                minecraft.disconnectFromWorld(Component.literal("Disconnected from ServerLayer."));
            }).bounds(x, height - 30, 101, 20).build());
            if (screen instanceof PauseScreen && content.canPlayMusic()) {
                widgets.add(Button.builder(musicLabel(content), button -> {
                    content.toggleMusicMute();
                    button.setMessage(musicLabel(content));
                }).bounds(10, height - 30, 113, 20).build());
            }
            ScreenEvents.afterExtract(screen).register((current, graphics, mx, my, tick) -> {
                graphics.nextStratum();
                graphics.centeredText(Screens.getFont(screen), "ServerLayer", x + 50, height - 43, 0xFF8DDCF5);
            });
        });
    }

    private static Component musicLabel(ClientContent content) {
        return Component.literal(content.musicMuted() ? "Allow server music" : "Mute server music");
    }

    abstract static class ProtectedScreen extends Screen {
        protected ProtectedScreen(Component title) { super(title); }
        @Override public final boolean shouldCloseOnEsc() { return true; }
        protected void beforeClose() {}
        @Override public final void onClose() {
            beforeClose();
            minecraft.gui.setScreen(null);
            minecraft.pauseGame(false);
        }
        @Override public final boolean isPauseScreen() { return false; }
    }
}
