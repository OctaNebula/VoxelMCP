package dev.octanebula.voxelmcp.mixin.client;

import dev.octanebula.voxelmcp.client.VoxelMcpClient;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leaves the HUD out of the frame while a screenshot capture is in progress. */
@Mixin(Gui.class)
public class GuiMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void voxelmcp$hideHudDuringCapture(CallbackInfo ci) {
        if (VoxelMcpClient.isCapturing()) ci.cancel();
    }
}
