package net.realcreate.mobcounter.mixin;

import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.realcreate.mobcounter.MobCounterConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** "Hide screen overlays": no underwater texture and no fire over the screen. (26.1 has the "render" names.) */
@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
	@Inject(method = {"submitWater", "renderWater"}, at = @At("HEAD"), cancellable = true, require = 0)
	private static void mobcounter$noWater(CallbackInfo ci) {
		if (MobCounterConfig.get().hideOverlays) ci.cancel();
	}

	@Inject(method = {"submitFire", "renderFire"}, at = @At("HEAD"), cancellable = true, require = 0)
	private static void mobcounter$noFire(CallbackInfo ci) {
		if (MobCounterConfig.get().hideOverlays) ci.cancel();
	}
}
