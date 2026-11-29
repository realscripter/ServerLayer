package io.github.realscripter.serverlayer.mixin;

import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import io.github.realscripter.serverlayer.ServerLayerClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class MotionBlurMixin {
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Final private CrossFrameResourcePool resourcePool;
    @Unique private boolean serverlayer$tracking;
    @Unique private float serverlayer$yaw;
    @Unique private float serverlayer$pitch;

    @Inject(method = "renderLevel", at = @At("TAIL"))
    private void serverlayer$blurOnCameraMotion(DeltaTracker tick, CallbackInfo callback) {
        int strength = ServerLayerClient.motionBlurStrength(minecraft);
        if (strength == 0 || minecraft.gui.screen() != null || minecraft.options.getMenuBackgroundBlurriness() == 0) {
            serverlayer$tracking = false;
            return;
        }

        GameRenderer renderer = (GameRenderer) (Object) this;
        var camera = renderer.mainCamera();
        float yaw = camera.yRot();
        float pitch = camera.xRot();
        float horizontal = Math.abs(Mth.wrapDegrees(yaw - serverlayer$yaw));
        float vertical = Math.abs(pitch - serverlayer$pitch);
        serverlayer$yaw = yaw;
        serverlayer$pitch = pitch;
        if (!serverlayer$tracking) {
            serverlayer$tracking = true;
            return;
        }

        float motion = Math.max(horizontal, vertical);
        if (motion < 0.15f) return;
        int radius = Math.min(strength, Math.max(1, Mth.ceil(strength * motion / 3f)));
        String direction = horizontal >= vertical ? "horizontal" : "vertical";
        var id = Identifier.fromNamespaceAndPath("serverlayer", "motionblur/" + direction + radius);
        var chain = minecraft.getShaderManager().getPostChain(id, LevelTargetBundle.MAIN_TARGETS);
        if (chain != null) chain.process(renderer.mainRenderTarget(), resourcePool);
    }
}
