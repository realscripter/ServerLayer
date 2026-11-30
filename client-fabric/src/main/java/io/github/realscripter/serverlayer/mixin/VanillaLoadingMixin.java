package io.github.realscripter.serverlayer.mixin;

import io.github.realscripter.serverlayer.ServerLayerClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelLoadingScreen.class)
abstract class VanillaLoadingMixin extends Screen {
    @Shadow private LevelLoadTracker loadTracker;
    @Unique private Button serverlayer$disconnect;
    @Unique private Button serverlayer$accept;
    @Unique private Button serverlayer$skip;
    @Unique private Button serverlayer$cancel;

    protected VanillaLoadingMixin(Component title) { super(title); }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void serverlayer$holdForContent(CallbackInfo callback) {
        if (loadTracker.isLevelReady() && ServerLayerClient.holdWorldScreen(minecraft)) callback.cancel();
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void serverlayer$renderContent(GuiGraphicsExtractor graphics, int x, int y, float tick, CallbackInfo callback) {
        boolean show = loadTracker.isLevelReady() && ServerLayerClient.drawingWorldContent(minecraft);
        if (!show) return;

        int consentY = Math.max(0, Math.min(height - 46, height / 2 + 38));
        if (serverlayer$disconnect == null || !children().contains(serverlayer$disconnect)) {
            int middle = width / 2;
            int buttonWidth = Math.max(1, Math.min(126, (width - 24) / 2));
            int footerY = Math.min(height - 20, Math.max(height / 2 + 54, consentY + 23));
            serverlayer$accept = addRenderableWidget(Button.builder(Component.literal(
                ServerLayerClient.loadingText("Accept download", "Download toestaan")),
                button -> ServerLayerClient.acceptWorldContent())
                .bounds(middle - buttonWidth - 4, consentY, buttonWidth, 20).build());
            serverlayer$skip = addRenderableWidget(Button.builder(Component.literal(
                ServerLayerClient.loadingText("Skip", "Overslaan")),
                button -> ServerLayerClient.skipWorldContent())
                .bounds(middle + 4, consentY, buttonWidth, 20).build());
            serverlayer$cancel = addRenderableWidget(Button.builder(Component.literal(
                ServerLayerClient.loadingText("Cancel download", "Download annuleren")),
                button -> ServerLayerClient.cancelWorldDownload())
                .bounds(middle - 74, height / 2 + 25, 148, 20).build());
            serverlayer$disconnect = addRenderableWidget(Button.builder(Component.translatable("menu.disconnect"),
                button -> minecraft.disconnectFromWorld(Component.translatable("menu.disconnect")))
                .bounds(middle - 74, footerY, 148, 20).build());
        }

        boolean consent = ServerLayerClient.awaitingWorldConsent();
        serverlayer$accept.visible = serverlayer$accept.active = consent;
        serverlayer$skip.setMessage(Component.literal(ServerLayerClient.requiresWorldDownload()
            ? ServerLayerClient.loadingText("Decline and leave", "Weigeren en verlaten")
            : ServerLayerClient.loadingText("Skip", "Overslaan")));
        serverlayer$skip.visible = serverlayer$skip.active = consent;
        serverlayer$cancel.visible = serverlayer$cancel.active = ServerLayerClient.downloadingWorldContent();
        if (consent) ServerLayerClient.drawWorldConsent(graphics, font, width, consentY);
        else ServerLayerClient.drawWorldContent(graphics, font, width, height / 2);
        super.extractRenderState(graphics, x, y, tick);
        callback.cancel();
    }
}
