package io.github.realscripter.serverlayer.mixin;

import io.github.realscripter.serverlayer.ServerLayerClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LoadingOverlay.class)
abstract class ServerLayerLoadingOverlayMixin {
    @Shadow @Final private boolean fadeIn;
    @Shadow private long fadeInStart;
    @Shadow @Final private net.minecraft.server.packs.resources.ReloadInstance reload;

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void serverlayer$showContentLoading(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                                 float tick, CallbackInfo callback) {
        if (!ServerLayerClient.installingServerContent()) return;
        // The vanilla renderer initializes this timestamp before the overlay tick can complete.
        if (fadeIn && fadeInStart == -1L) fadeInStart = net.minecraft.util.Util.getMillis();
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), 0xFF101010);
        var font = Minecraft.getInstance().font;
        int middle = graphics.guiWidth() / 2;
        int centerY = graphics.guiHeight() / 2;
        float progress = Math.clamp(reload.getActualProgress(), 0.0f, 1.0f);
        graphics.centeredText(font, net.minecraft.network.chat.Component.literal(
            ServerLayerClient.loadingText("Preparing server content…", "Serverinhoud voorbereiden…")),
            middle, centerY - 16, 0xFFFFFFFF);
        graphics.fill(middle - 100, centerY, middle + 100, centerY + 3, 0xFF343434);
        graphics.fill(middle - 100, centerY, middle - 100 + Math.round(200 * progress), centerY + 3, 0xFFB0E3F3);
        graphics.centeredText(font, Math.round(progress * 100) + "%", middle, centerY + 9, 0xFFD1D9E0);
        int buttonY = Math.min(graphics.guiHeight() - 24, centerY + 55);
        boolean hovered = mouseX >= middle - 74 && mouseX < middle + 74 && mouseY >= buttonY && mouseY < buttonY + 20;
        var sprite = net.minecraft.resources.Identifier.withDefaultNamespace(hovered ? "widget/button_highlighted" : "widget/button");
        graphics.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, sprite,
            middle - 74, buttonY, 148, 20);
        graphics.centeredText(font, net.minecraft.network.chat.Component.translatable("menu.disconnect"),
            middle, buttonY + 6, 0xFFFFFFFF);
        callback.cancel();
    }
}
