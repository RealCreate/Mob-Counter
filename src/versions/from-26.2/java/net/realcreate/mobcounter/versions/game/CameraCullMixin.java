package net.realcreate.mobcounter.versions.game;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.realcreate.mobcounter.Freecam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freecam: keeps the world visible while the camera is inside blocks. */
@Mixin(Camera.class)
public abstract class CameraCullMixin {
	/**
	 * Inside blocks the normal "hide what's behind walls" check would hide the world, like for spectators.
	 * The method takes a float in 26.2 and a DeltaTracker since 26.3: one hook each, only the matching one applies.
	 */
	@Inject(method = "extractRenderState(Lnet/minecraft/client/renderer/state/level/CameraRenderState;F)V", at = @At("TAIL"), require = 0)
	private void mobcounter$freecamCull262(CameraRenderState cameraState, float partialTicks, CallbackInfo ci) {
		if (Freecam.active()) cameraState.smartCull = false;
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/DeltaTracker;)V",
			at = @At("TAIL"), require = 0)
	private void mobcounter$freecamCull263(CameraRenderState cameraState, DeltaTracker deltaTracker, CallbackInfo ci) {
		if (Freecam.active()) cameraState.smartCull = false;
	}
}
