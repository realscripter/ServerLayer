package io.github.realscripter.serverlayer.mixin;

import io.github.realscripter.serverlayer.ServerLayerPackInstall;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.client.resources.server.ServerPackManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPackManager.class)
abstract class ServerLayerResourcePackMixin {
    @Shadow private ServerPackManager.PackPromptStatus packPromptStatus;
    @Unique private ServerPackManager.PackPromptStatus serverlayer$previousPrompt;

    @Inject(method = "pushLocalPack", at = @At("HEAD"))
    private void serverlayer$acceptApprovedPack(UUID id, Path path, CallbackInfo callback) {
        if (!ServerLayerPackInstall.installing()) return;
        serverlayer$previousPrompt = packPromptStatus;
        packPromptStatus = ServerPackManager.PackPromptStatus.ALLOWED;
    }

    @Inject(method = "pushLocalPack", at = @At("RETURN"))
    private void serverlayer$restorePackPrompt(UUID id, Path path, CallbackInfo callback) {
        if (!ServerLayerPackInstall.installing()) return;
        packPromptStatus = serverlayer$previousPrompt;
        serverlayer$previousPrompt = null;
    }
}
