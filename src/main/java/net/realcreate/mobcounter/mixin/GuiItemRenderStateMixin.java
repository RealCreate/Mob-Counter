package net.realcreate.mobcounter.mixin;

import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.realcreate.mobcounter.SmoothText;
import net.realcreate.mobcounter.SmoothFlag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers that an item icon was drawn by the info panel at an in-between size (see GuiRendererMixin). */
@Mixin(GuiItemRenderState.class)
public abstract class GuiItemRenderStateMixin implements SmoothFlag {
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
