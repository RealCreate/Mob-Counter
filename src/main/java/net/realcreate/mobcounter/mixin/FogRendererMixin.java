package net.realcreate.mobcounter.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Camera;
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
	private void mobcounter$clearFog(CallbackInfoReturnable<FogData> cir, @Local(argsOnly = true) Camera camera,
			@Local(argsOnly = true) int renderDistanceInChunks) {
		if (!Visuals.clearFog(camera)) return;
		FogData fog = cir.getReturnValue();
		float far = renderDistanceInChunks * 16;
		fog.environmentalStart = far;
		fog.environmentalEnd = far + 16;
		fog.skyEnd = far;
		fog.cloudEnd = far;
	}
}
