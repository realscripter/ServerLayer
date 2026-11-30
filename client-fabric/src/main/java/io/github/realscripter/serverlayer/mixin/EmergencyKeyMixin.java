package io.github.realscripter.serverlayer.mixin;

import io.github.realscripter.serverlayer.ServerLayerClient;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class EmergencyKeyMixin {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void serverlayer$emergencyKey(long window, int action, KeyEvent key, CallbackInfo callback) {
        if (action == InputConstants.PRESS && window == minecraft.getWindow().handle()
            && ServerLayerClient.handleEmergencyKey(minecraft, key)) callback.cancel();
    }
}
