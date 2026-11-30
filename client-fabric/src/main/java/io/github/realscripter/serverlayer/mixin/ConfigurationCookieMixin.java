package io.github.realscripter.serverlayer.mixin;

import io.github.realscripter.serverlayer.ServerLayerClient;

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ClientConfigurationPacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.cookie.ClientboundCookieRequestPacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientCommonPacketListenerImpl.class)
abstract class ConfigurationCookieMixin {
    @Shadow @Final protected Connection connection;

    @Inject(method = "handleStoreCookie", at = @At("HEAD"), cancellable = true)
    private void serverlayer$readContent(net.minecraft.network.protocol.common.ClientboundStoreCookiePacket packet, CallbackInfo callback) {
        if ((Object) this instanceof ClientConfigurationPacketListenerImpl
            && ServerLayerClient.configurationFrame(packet.key(), packet.payload(), connection)) {
            callback.cancel();
            return;
        }
        if (ServerLayerClient.receive(packet.key(), packet.payload(), connection)) callback.cancel();
    }

    @Inject(method = "handleRequestCookie", at = @At("HEAD"), cancellable = true)
    private void serverlayer$answerChallenge(ClientboundCookieRequestPacket packet, CallbackInfo callback) {
        if (ServerLayerClient.answerContent(packet.key(), connection)) { callback.cancel(); return; }
        if ((Object) this instanceof ClientConfigurationPacketListenerImpl &&
            (ServerLayerClient.configurationRequest(packet.key(), connection)
                || ServerLayerClient.answer(packet.key(), connection))) callback.cancel();
    }
}
