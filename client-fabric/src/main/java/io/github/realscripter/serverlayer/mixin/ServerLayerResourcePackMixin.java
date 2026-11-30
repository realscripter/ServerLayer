package io.github.realscripter.serverlayer.mixin;

import io.github.realscripter.serverlayer.ServerLayerPackInstall;
import net.minecraft.client.resources.server.ServerPackManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ServerPackManager.class)
abstract class ServerLayerResourcePackMixin {
    @Shadow private ServerPackManager.PackPromptStatus packPromptStatus;

    @Redirect(method = {"pushLocalPack", "pushNewPack"}, at = @At(value = "FIELD",
        target = "Lnet/minecraft/client/resources/server/ServerPackManager;packPromptStatus:Lnet/minecraft/client/resources/server/ServerPackManager$PackPromptStatus;"),
        require = 2)
    private ServerPackManager.PackPromptStatus serverlayer$acceptApprovedPack(ServerPackManager manager) {
        return ServerLayerPackInstall.installing() ? ServerPackManager.PackPromptStatus.ALLOWED : packPromptStatus;
    }
}
