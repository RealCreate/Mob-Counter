package net.realcreate.mobcounter.mixin;

import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.realcreate.mobcounter.SmoothText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Info panel at an in-between size: its sprites (hearts) and item icons are drawn with smooth sampling
 * (see {@link SmoothText}).
 */
@Mixin(BlitRenderState.class)
public abstract class BlitRenderStateMixin {
	@Unique
	private boolean mobcounter$smooth;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void mobcounter$mark(CallbackInfo ci) {
		mobcounter$smooth = SmoothText.active;
	}

	@Inject(method = "textureSetup", at = @At("RETURN"), cancellable = true)
	private void mobcounter$smoothSprite(CallbackInfoReturnable<TextureSetup> cir) {
		if (mobcounter$smooth) cir.setReturnValue(SmoothText.linear(cir.getReturnValue()));
	}
}
