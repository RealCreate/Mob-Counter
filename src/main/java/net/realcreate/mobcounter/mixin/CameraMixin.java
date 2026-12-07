package net.realcreate.mobcounter.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.realcreate.mobcounter.Freecam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Freecam: puts the camera at the free camera's place instead of the player's eyes. "Detached" makes the game
 * draw your own player, like in third person.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow private boolean detached;

	@Shadow protected abstract void setRotation(float yRot, float xRot);

	@Shadow protected abstract void setPosition(double x, double y, double z);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void mobcounter$freecam(float partialTicks, CallbackInfo ci) {
		if (!Freecam.active()) return;
		setRotation(Freecam.yaw(), Freecam.pitch());
		setPosition(Freecam.x(partialTicks), Freecam.y(partialTicks), Freecam.z(partialTicks));
		this.detached = true;
	}

	/**
	 * Inside blocks the normal "hide what's behind walls" check would hide the world, like for spectators.
	 * The method takes a float in 26.2 and a DeltaTracker in 26.3: one hook each, only the matching one applies.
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
