package net.realcreate.mobcounter.versions.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.realcreate.mobcounter.InventoryTools;
import net.realcreate.mobcounter.ItemMover;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Container screens: the mouse wheel (see {@link ItemMover}) and drawing the sort and layout buttons (see
 * {@link InventoryTools}). Marking slots is in {@link SlotWidgetMixin}.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin extends Screen {
	private ContainerScreenMixin(Component title) {
		super(title);
	}

	/** Container screens have no scroll method of their own since 26.4, so this adds one. */
	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		return ItemMover.onScroll((AbstractContainerScreen<?>) (Object) this, x, y, scrollX, scrollY)
				|| super.mouseScrolled(x, y, scrollX, scrollY);
	}

	@Inject(method = "extractContents", at = @At("TAIL"))
	private void mobcounter$invButtons(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		InventoryTools.extract((AbstractContainerScreen<?>) (Object) this, graphics, graphics.mouseX(), graphics.mouseY());
	}
}
