package net.realcreate.mobcounter.mixin;

import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.realcreate.mobcounter.SmoothFlag;
import net.realcreate.mobcounter.SmoothText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Remembers that a piece of text was drawn by the info panel at an in-between size. Its letters are made later
 * (GuiRendererMixin turns {@link SmoothText#active} on again for them, and GlyphRenderStateMixin draws them smooth).
 */
@Mixin(GuiTextRenderState.class)
public abstract class GuiTextRenderStateMixin implements SmoothFlag {
	@Unique
	private boolean mobcounter$smooth;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void mobcounter$mark(CallbackInfo ci) {
		mobcounter$smooth = SmoothText.active;
	}

	@Override
	public boolean mobcounter$smooth() {
		return mobcounter$smooth;
	}
}
