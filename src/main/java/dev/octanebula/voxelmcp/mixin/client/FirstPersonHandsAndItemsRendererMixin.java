package dev.octanebula.voxelmcp.mixin.client;

import dev.octanebula.voxelmcp.client.VoxelMcpClient;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves the first-person hand out of the frame while a screenshot capture is in progress. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public class FirstPersonHandsAndItemsRendererMixin {
    @Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void voxelmcp$hideHandDuringCapture(CallbackInfo ci) {
        if (VoxelMcpClient.isCapturing()) ci.cancel();
    }
}
