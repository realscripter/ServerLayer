package io.github.realscripter.serverlayer.mixin;

import io.github.realscripter.serverlayer.ServerLayerClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundStartConfigurationPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class BackendSwitchMixin {
    @Inject(method = "handleConfigurationStart", at = @At("TAIL"))
    private void serverlayer$clearBackendState(ClientboundStartConfigurationPacket packet, CallbackInfo callback) {
        ServerLayerClient.backendConfigurationStarted(((ClientPacketListener) (Object) this).getConnection());
    }
}
