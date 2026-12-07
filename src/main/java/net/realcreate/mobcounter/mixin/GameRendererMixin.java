package net.realcreate.mobcounter.mixin;

import net.minecraft.client.renderer.GameRenderer;
import net.realcreate.mobcounter.MobEsp;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.realcreate.mobcounter.Freecam;

/**
 * Remembers the projection matrix the world is drawn with this frame. It already includes the
 * hurt tilt, view bobbing and the nausea/portal wobble, so ESP boxes and tracers drawn on the HUD
 * line up with the mobs (and their outlines) even while the camera shakes.
 *
 * <p>The call returns a different class in 26.2 and 26.3, so there is one hook per version; only
 * the matching one applies ({@code require = 0}). If neither applies, {@link MobEsp} falls back to
 * a plain field-of-view projection.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@ModifyArg(method = "renderLevel", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"))
	private Matrix4f mobcounter$captureProjection262(Matrix4f projection) {
		MobEsp.setWorldProjection(projection);
		return projection;
	}

	@ModifyArg(method = "renderLevel", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
	private Matrix4f mobcounter$captureProjection263(Matrix4f projection) {
		MobEsp.setWorldProjection(projection);
		return projection;
	}

	/** Freecam: no hand or held item in front of the free camera. */
	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true, require = 0)
	private void mobcounter$freecamHand(CallbackInfo ci) {
		if (Freecam.active()) ci.cancel();
	}
}
