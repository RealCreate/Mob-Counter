package net.realcreate.mobcounter.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.realcreate.mobcounter.Visuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clear water / lava / powder snow and no darkness: pushes that fog out to the normal view distance. */
@Mixin(FogRenderer.class)
public abstract class FogRendererMixin {
	@Inject(method = "setupFog", at = @At("RETURN"))
	private void mobcounter$clearFog(Camera camera, int renderDistanceInChunks, DeltaTracker deltaTracker, float darkenWorldAmount,
			ClientLevel level, CallbackInfoReturnable<FogData> cir) {
		if (!Visuals.clearFog(camera)) return;
		FogData fog = cir.getReturnValue();
		float far = renderDistanceInChunks * 16;
		fog.environmentalStart = far;
		fog.environmentalEnd = far + 16;
		fog.skyEnd = far;
		fog.cloudEnd = far;
	}
}
