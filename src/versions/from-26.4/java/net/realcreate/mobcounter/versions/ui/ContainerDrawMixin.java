package net.realcreate.mobcounter.versions.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.realcreate.mobcounter.InventoryTools;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Container screens: draws the sort and layout buttons (see {@link InventoryTools}). */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerDrawMixin {
	@Inject(method = "extractContents", at = @At("TAIL"))
	private void mobcounter$invButtons(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		InventoryTools.extract((AbstractContainerScreen<?>) (Object) this, graphics, graphics.mouseX(), graphics.mouseY());
	}
}
