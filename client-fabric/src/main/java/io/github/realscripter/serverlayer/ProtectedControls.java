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
            boolean paper = content.connected(minecraft);
            var network = ServerLayerClient.networkMods();
            boolean networkActive = network != null && network.active(minecraft);
            if (!(screen instanceof PauseScreen || screen instanceof ProtectedScreen)) return;
            if (!paper && !networkActive) return;
            if (paper && screen instanceof PauseScreen) content.pauseOpened();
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
                ServerLayerClient.disconnect(minecraft);
            }).bounds(x, height - 30, 101, 20).build());
            if (screen instanceof PauseScreen && height >= 130 && network != null && network.canOpenMenu(minecraft)) {
                widgets.add(Button.builder(Component.translatable("key.serverlayer.network_menu"),
                    button -> network.openMenu(minecraft)).bounds(x, height - 69, 101, 20).build());
            }
            if (screen instanceof PauseScreen && networkActive) {
                int revokeWidth = 140;
                if (width >= 270) {
                    widgets.add(Button.builder(Component.translatable("serverlayer.network.stop"),
                        button -> network.revoke(minecraft)).bounds(8, height - 30, revokeWidth, 20).build());
                } else if (height >= 154) {
                    widgets.add(Button.builder(Component.translatable("serverlayer.network.stop"),
                        button -> network.revoke(minecraft)).bounds(x, height - 93, 101, 20).build());
                }
            }
            ScreenEvents.afterExtract(screen).register((current, graphics, mx, my, tick) -> {
                graphics.nextStratum();
                graphics.centeredText(Screens.getFont(screen), "ServerLayer", x + 50, height - 43, 0xFF8DDCF5);
            });
        });
    }

    static void openContentOverview(Minecraft minecraft, ClientContent content) {
        if (!(minecraft.gui.screen() instanceof ContentOverview)) {
            minecraft.gui.setScreen(new ContentOverview(minecraft.gui.screen(), content));
        }
    }

    private static final class ContentOverview extends ProtectedScreen {
        private final Screen parent;
        private final ClientContent content;
        private Button permission;

        ContentOverview(Screen parent, ClientContent content) {
            super(Component.literal("Server content"));
            this.parent = parent;
            this.content = content;
        }

        @Override protected void init() {
            int w = Math.min(200, width - 16);
            int x = (width - w) / 2;
            int y = actionsY();
            permission = addRenderableWidget(Button.builder(permissionLabel(), button -> {
                if (content.hasContentConsent()) {
                    content.revokeConsent();
                    button.setMessage(permissionLabel());
                    button.active = false;
                }
            }).bounds(x, y, w, 20).build());
            permission.active = content.hasContentConsent();
            addRenderableWidget(Button.builder(Component.translatable("gui.back"), button -> onClose())
                .bounds(x, y + 24, w, 20).build());
        }

        @Override public void tick() {
            super.tick();
            if (permission == null) return;
            permission.active = content.hasContentConsent();
            Component label = permissionLabel();
            if (!label.equals(permission.getMessage())) permission.setMessage(label);
        }

        private int actionsY() { return Math.max(0, Math.min(height / 2 + 38, height - FOOTER - 46)); }

        private Component permissionLabel() {
            return Component.literal(content.hasContentConsent() ? "Withdraw permission" : "Reconnect to request content");
        }

        @Override public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor graphics,
                int mouseX, int mouseY, float tick) {
            super.extractRenderState(graphics, mouseX, mouseY, tick);
            var lines = content.activeContentDetails();
            int maxWidth = font.width(title);
            for (String line : lines) maxWidth = Math.max(maxWidth, font.width(line));
            int textHeight = (lines.size() + 1) * 11;
            float scale = Math.min(1f, Math.min(Math.max(1, width - 12) / (float) maxWidth,
                Math.max(1, actionsY() - 12) / (float) textHeight));
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(width / 2f, Math.max(2f, (actionsY() - textHeight * scale) / 2f));
            pose.scale(scale, scale);
            graphics.centeredText(font, title, 0, 0, 0xFFFFFFFF);
            int y = 11;
            for (String line : lines) {
                graphics.centeredText(font, line, 0, y, 0xFFE3EBEF);
                y += 11;
            }
            pose.popMatrix();
        }

        @Override Screen closeTarget() { return parent; }
    }

    abstract static class ProtectedScreen extends Screen {
        protected ProtectedScreen(Component title) { super(title); }
        @Override public final boolean shouldCloseOnEsc() { return true; }
        protected void beforeClose() {}
        Screen closeTarget() { return null; }
        @Override public final void onClose() {
            beforeClose();
            Screen target = closeTarget();
            minecraft.gui.setScreen(target);
            if (target == null) minecraft.pauseGame(false);
        }
        @Override public final boolean isPauseScreen() { return false; }
    }
}
