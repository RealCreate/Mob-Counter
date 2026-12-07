package net.realcreate.mobcounter.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.realcreate.mobcounter.Visuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fullbright: lights the world like a white night vision, so even pitch-black caves are fully lit.
 * No darkness: undoes the Darkness effect's dimming and pulsing.
 */
@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightmapExtractorMixin {
	@Inject(method = "extract", at = @At("TAIL"))
	private void mobcounter$brightness(LightmapRenderState state, float partialTicks, CallbackInfo ci) {
		if (!state.needsUpdate) return;
		if (Visuals.noDarkness()) {
			state.darknessEffectScale = 0.0F;
			state.brightness = Minecraft.getInstance().options.gamma().get().floatValue();
		}
		if (Visuals.fullbright()) {
			state.nightVisionEffectIntensity = 1.0F;
			state.nightVisionColor = LightmapRenderStateExtractor.WHITE;
			state.darknessEffectScale = 0.0F;
		}
	}
}
