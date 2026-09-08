package dev.octanebula.voxelmcp.mixin.client;

import dev.octanebula.voxelmcp.client.VoxelMcpClient;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skips the first-person hand while a screenshot capture is in progress. */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void voxelmcp$hideHandDuringCapture(CallbackInfo ci) {
        if (VoxelMcpClient.isCapturing()) ci.cancel();
    }
}
