package dev.octanebula.voxelmcp.mixin.client;

import dev.octanebula.voxelmcp.client.VoxelMcpClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures an armed screenshot at the end of a full frame render, when the main render target
 * holds a finished frame. Frames rendered without the level (screen transitions) are skipped.
 */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void voxelmcp$captureAtFrameEnd(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        if (renderLevel) VoxelMcpClient.onFrameRendered();
    }
}
