package net.realcreate.mobcounter.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.realcreate.mobcounter.InventoryTools;
import net.realcreate.mobcounter.MouseTweaks;
import net.realcreate.mobcounter.Ui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mouse Tweaks hooks (see {@link MouseTweaks}) and the clicks and keys of the sort and layout buttons (see
 * {@link InventoryTools}). Drawing in container screens is in {@code ContainerDrawMixin}, one per game version.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
	// ---- Mouse Tweaks (see MouseTweaks): it gets each click, drag, release and scroll first.

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void mobcounter$mtClick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		// The sort / layout buttons first (see InventoryTools).
		if (InventoryTools.onClick(self(), event.x(), event.y(), Ui.slotButton(event))) {
			cir.setReturnValue(true);
			return;
		}
		if (MouseTweaks.onClick(self(), event.x(), event.y(), Ui.slotButton(event))) cir.setReturnValue(true);
	}

	@Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
	private void mobcounter$mtDrag(MouseButtonEvent event, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
		if (MouseTweaks.onDrag(self(), event.x(), event.y())) cir.setReturnValue(true);
	}

	@Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
	private void mobcounter$mtRelease(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (MouseTweaks.onRelease(self(), Ui.slotButton(event))) cir.setReturnValue(true);
	}

	@Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
	private void mobcounter$mtScroll(double x, double y, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
		if (MouseTweaks.onScroll(self(), x, y, scrollY)) cir.setReturnValue(true);
	}

	// ---- Sort and layout keys (see InventoryTools).

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void mobcounter$invKeys(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (InventoryTools.onKey(self(), event)) cir.setReturnValue(true);
	}

	private AbstractContainerScreen<?> self() {
		return (AbstractContainerScreen<?>) (Object) this;
	}
}
