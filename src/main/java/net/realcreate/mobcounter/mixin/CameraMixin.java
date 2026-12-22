package net.realcreate.mobcounter.mixin;

import net.minecraft.client.Camera;
import net.realcreate.mobcounter.Freecam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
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
}
