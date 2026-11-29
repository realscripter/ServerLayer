package io.github.realscripter.serverlayer.mixin;

import io.github.realscripter.serverlayer.ServerLayerClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelLoadingScreen.class)
abstract class VanillaLoadingMixin extends Screen {
    @Shadow @Final private LevelLoadTracker loadTracker;
    @Unique private Button serverlayer$disconnect;

    protected VanillaLoadingMixin(Component title) { super(title); }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void serverlayer$holdForContent(CallbackInfo callback) {
        if (loadTracker.isLevelReady() && ServerLayerClient.holdWorldScreen(minecraft)) callback.cancel();
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void serverlayer$renderContent(GuiGraphicsExtractor graphics, int x, int y, float tick, CallbackInfo callback) {
        if (!loadTracker.isLevelReady() || !ServerLayerClient.drawingWorldContent(minecraft)) return;
        if (serverlayer$disconnect == null || !children().contains(serverlayer$disconnect)) {
            serverlayer$disconnect = addRenderableWidget(Button.builder(Component.translatable("menu.disconnect"), button ->
                minecraft.disconnectFromWorld(Component.translatable("menu.disconnect")))
                .bounds((width - 148) / 2, height / 2 + 34, 148, 20).build());
        }
        ServerLayerClient.drawWorldContent(graphics, font, width, height / 2);
        super.extractRenderState(graphics, x, y, tick);
        callback.cancel();
    }
}
