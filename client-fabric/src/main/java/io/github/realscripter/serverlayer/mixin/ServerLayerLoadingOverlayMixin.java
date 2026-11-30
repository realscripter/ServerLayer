package io.github.realscripter.serverlayer.mixin;

import io.github.realscripter.serverlayer.ServerLayerClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LoadingOverlay.class)
abstract class ServerLayerLoadingOverlayMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void serverlayer$showContentLoading(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                                 float tick, CallbackInfo callback) {
        if (!ServerLayerClient.installingServerContent()) return;
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), 0xFF101010);
        var font = Minecraft.getInstance().font;
        ServerLayerClient.drawServerContent(graphics, font, graphics.guiWidth(), graphics.guiHeight());
        int middle = graphics.guiWidth() / 2;
        int buttonY = Math.min(graphics.guiHeight() - 24, graphics.guiHeight() / 2 + 55);
        graphics.fill(middle - 74, buttonY, middle + 74, buttonY + 20, 0xFF707070);
        graphics.centeredText(font, net.minecraft.network.chat.Component.translatable("menu.disconnect"),
            middle, buttonY + 6, 0xFFFFFFFF);
        callback.cancel();
    }
}
