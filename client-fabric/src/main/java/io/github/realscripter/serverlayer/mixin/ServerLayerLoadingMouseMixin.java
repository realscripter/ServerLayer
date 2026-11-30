package io.github.realscripter.serverlayer.mixin;

import io.github.realscripter.serverlayer.ServerLayerClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class ServerLayerLoadingMouseMixin {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void serverlayer$disconnectDuringLoad(long handle, MouseButtonInfo button, int action, CallbackInfo callback) {
        if (!ServerLayerClient.installingServerContent() || !(minecraft.gui.overlay() instanceof LoadingOverlay)
            || handle != minecraft.getWindow().handle() || button.button() != 0 || action != 1) return;
        var window = minecraft.getWindow();
        var mouse = (MouseHandler) (Object) this;
        double x = mouse.getScaledXPos(window);
        double y = mouse.getScaledYPos(window);
        int middle = window.getGuiScaledWidth() / 2;
        int buttonY = Math.min(window.getGuiScaledHeight() - 24, window.getGuiScaledHeight() / 2 + 55);
        if (x >= middle - 74 && x < middle + 74 && y >= buttonY && y < buttonY + 20) {
            ServerLayerClient.disconnectDuringContentLoad();
            callback.cancel();
        }
    }
}
