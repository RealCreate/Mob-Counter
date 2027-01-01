package net.realcreate.mobcounter.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.realcreate.mobcounter.InventoryTools;
import net.realcreate.mobcounter.ItemMover;
import net.realcreate.mobcounter.MouseTweaks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mouse Tweaks and Item Scroller hooks (see {@link MouseTweaks}, {@link ItemMover}) and the clicks and keys of the sort and layout buttons (see
 * {@link InventoryTools}). Scrolling and drawing in container screens is in
 * {@code ContainerScreenMixin}, one per game version.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
	// ---- Mouse Tweaks (see MouseTweaks): it gets each click, drag and release first.

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void mobcounter$mtClick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		// A mouse button can be the sort key (or one of the others) too.
		if (mobcounter$ourKey(InputConstants.Type.MOUSE.getOrCreate(event.button()))) {
			ItemMover.swallowRelease();
			cir.setReturnValue(true);
			return;
		}
		// The sort / layout buttons first (see InventoryTools).
		if (InventoryTools.onClick(self(), event.x(), event.y(), MouseTweaks.slotButton(event))) {
			ItemMover.swallowRelease();
			cir.setReturnValue(true);
			return;
		}
		if (ItemMover.onClick(self(), event.x(), event.y(), MouseTweaks.slotButton(event))) {
			cir.setReturnValue(true);
			return;
		}
		if (MouseTweaks.onClick(self(), event.x(), event.y(), MouseTweaks.slotButton(event))) cir.setReturnValue(true);
	}

	@Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
	private void mobcounter$mtDrag(MouseButtonEvent event, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
		if (InventoryTools.onDrag(self(), event.x(), event.y()) || ItemMover.onDrag(self(), event.x(), event.y())) {
			cir.setReturnValue(true);
			return;
		}
		if (MouseTweaks.onDrag(self(), event.x(), event.y())) cir.setReturnValue(true);
	}

	@Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
	private void mobcounter$mtRelease(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
		InventoryTools.onRelease();
		if (ItemMover.onRelease()) {
			cir.setReturnValue(true);
			return;
		}
		if (MouseTweaks.onRelease(self(), MouseTweaks.slotButton(event))) cir.setReturnValue(true);
	}

	// ---- Sort, move, lock and layout keys (see InventoryTools).

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void mobcounter$invKeys(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (mobcounter$ourKey(InputConstants.getKey(event))) cir.setReturnValue(true);
	}

	private boolean mobcounter$ourKey(InputConstants.Key key) {
		return InventoryTools.onKey(self(), key) || ItemMover.onKey(key);
	}

	private AbstractContainerScreen<?> self() {
		return (AbstractContainerScreen<?>) (Object) this;
	}
}
