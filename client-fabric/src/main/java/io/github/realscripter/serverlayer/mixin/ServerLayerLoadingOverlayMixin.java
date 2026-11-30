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
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void serverlayer$showContentLoading(GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                                 float tick, CallbackInfo callback) {
        if (!ServerLayerClient.installingServerContent()) return;
        // The vanilla overlay already extracts the screen background and blur.
        // Add only a translucent tint, as a second blur in the same frame crashes Minecraft.
        graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), 0x990A101C);
        var font = Minecraft.getInstance().font;
        int middle = graphics.guiWidth() / 2;
        int centerY = graphics.guiHeight() / 2;
        graphics.centeredText(font, net.minecraft.network.chat.Component.literal(
            ServerLayerClient.loadingText("Preparing server content…", "Serverinhoud voorbereiden…")),
            middle, centerY - 16, 0xFFFFFFFF);
        graphics.fill(middle - 100, centerY, middle + 100, centerY + 3, 0xFF343434);
        int segment = 42;
        int range = 200 - segment;
        long phase = (net.minecraft.util.Util.getMillis() / 8) % (range * 2L);
        int position = (int) (phase <= range ? phase : range * 2L - phase);
        graphics.fill(middle - 100 + position, centerY, middle - 100 + position + segment, centerY + 3, 0xFFB0E3F3);
        int buttonY = Math.min(graphics.guiHeight() - 24, centerY + 55);
        boolean hovered = mouseX >= middle - 74 && mouseX < middle + 74 && mouseY >= buttonY && mouseY < buttonY + 20;
        var sprite = net.minecraft.resources.Identifier.withDefaultNamespace(hovered ? "widget/button_highlighted" : "widget/button");
        graphics.blitSprite(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, sprite,
            middle - 74, buttonY, 148, 20);
        graphics.centeredText(font, net.minecraft.network.chat.Component.translatable("menu.disconnect"),
            middle, buttonY + 6, 0xFFFFFFFF);
    }
}
