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
        ServerLayerClient.drawServerContent(graphics, Minecraft.getInstance().font,
            graphics.guiWidth(), graphics.guiHeight());
        callback.cancel();
    }
}
