package dev.octanebula.voxelmcp.mixin;

import dev.octanebula.voxelmcp.VoxelMcp;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Starts the MCP endpoint once the world is loaded and stops it when the server shuts down. */
@Mixin(MinecraftServer.class)
public class MinecraftServerMixin {
    @Inject(method = "loadLevel", at = @At("TAIL"))
    private void voxelmcp$onLevelLoaded(CallbackInfo ci) {
        VoxelMcp.onServerStarted((MinecraftServer) (Object) this);
    }

    @Inject(method = "stopServer", at = @At("HEAD"))
    private void voxelmcp$onStopping(CallbackInfo ci) {
        VoxelMcp.onServerStopping();
    }
}
