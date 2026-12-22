package net.realcreate.mobcounter.versions.game;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Gui;
import net.minecraft.resources.Identifier;
import net.realcreate.mobcounter.MobCounterConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** "Hide screen overlays": no frozen frame around the screen in powder snow. */
@Mixin(Gui.class)
public abstract class HudMixin {
	@Inject(method = "extractTextureOverlay", at = @At("HEAD"), cancellable = true, require = 0)
	private void mobcounter$noFrozenFrame(GuiGraphicsExtractor graphics, Identifier texture, float alpha, CallbackInfo ci) {
		if (MobCounterConfig.get().hideOverlays && texture.getPath().contains("powder_snow_outline")) ci.cancel();
	}
}
