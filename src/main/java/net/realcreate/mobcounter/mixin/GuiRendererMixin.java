package net.realcreate.mobcounter.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.realcreate.mobcounter.SmoothFlag;
import net.realcreate.mobcounter.SmoothText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The info panel at an in-between size (see {@link SmoothText}). Text is turned into letters, and item icons
 * (drawn into a sheet at normal size) are copied to the screen, only when the frame is drawn: if the text or
 * item came from the panel, {@link SmoothText#active} is switched on again for that moment, so the letters and
 * the copy are drawn smoothly (GlyphRenderStateMixin, BlitRenderStateMixin).
 */
@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {
	@Inject(method = "lambda$prepareText$0", at = @At("HEAD"))
	private void mobcounter$textStart(GuiTextRenderState text, CallbackInfo ci) {
		SmoothText.active = ((SmoothFlag) (Object) text).mobcounter$smooth();
	}

	@Inject(method = "lambda$prepareText$0", at = @At("RETURN"))
	private void mobcounter$textEnd(GuiTextRenderState text, CallbackInfo ci) {
		SmoothText.active = false;
	}

	@Inject(method = "submitBlitFromItemAtlas", at = @At("HEAD"))
	private void mobcounter$itemStart(CallbackInfo ci, @Local(argsOnly = true) GuiItemRenderState item) {
		SmoothText.active = ((SmoothFlag) (Object) item).mobcounter$smooth();
	}

	@Inject(method = "submitBlitFromItemAtlas", at = @At("RETURN"))
	private void mobcounter$itemEnd(CallbackInfo ci) {
		SmoothText.active = false;
	}
}
