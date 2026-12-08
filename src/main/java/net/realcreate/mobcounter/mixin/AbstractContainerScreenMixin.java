package net.realcreate.mobcounter.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.realcreate.mobcounter.InventoryTools;
import net.realcreate.mobcounter.ChestHighlights;
import net.realcreate.mobcounter.MouseTweaks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mouse Tweaks hooks (see {@link MouseTweaks}), the sort and layout buttons (see {@link InventoryTools}), and: inside a container, marks the slots holding the item you searched for in the chest tracker:
 * a coloured square behind the item and a border on top of it.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
	// ---- Mouse Tweaks (see MouseTweaks): it gets each click, drag, release and scroll first.

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
	private void mobcounter$mtClick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		// The sort / layout buttons first (see InventoryTools).
		if (InventoryTools.onClick(self(), event.x(), event.y(), event.button())) {
			cir.setReturnValue(true);
			return;
		}
		if (MouseTweaks.onClick(self(), event.x(), event.y(), event.button())) cir.setReturnValue(true);
	}

	@Inject(method = "mouseDragged", at = @At("HEAD"), cancellable = true)
	private void mobcounter$mtDrag(MouseButtonEvent event, double dx, double dy, CallbackInfoReturnable<Boolean> cir) {
		if (MouseTweaks.onDrag(self(), event.x(), event.y())) cir.setReturnValue(true);
	}

	@Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
	private void mobcounter$mtRelease(MouseButtonEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (MouseTweaks.onRelease(self(), event.button())) cir.setReturnValue(true);
	}

	@Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
	private void mobcounter$mtScroll(double x, double y, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
		if (MouseTweaks.onScroll(self(), x, y, scrollY)) cir.setReturnValue(true);
	}

	// ---- Sort and layout buttons and keys (see InventoryTools).

	@Inject(method = "extractContents", at = @At("TAIL"))
	private void mobcounter$invButtons(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		InventoryTools.extract(self(), graphics, mouseX, mouseY);
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
	private void mobcounter$invKeys(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		if (InventoryTools.onKey(self(), event)) cir.setReturnValue(true);
	}

	private AbstractContainerScreen<?> self() {
		return (AbstractContainerScreen<?>) (Object) this;
	}

	@Inject(method = "extractSlot", at = @At("HEAD"))
	private void mobcounter$slotBack(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		if (ChestHighlights.slotMatches(slot)) ChestHighlights.drawSlotBack(graphics, slot.x, slot.y);
	}

	@Inject(method = "extractSlot", at = @At("TAIL"))
	private void mobcounter$slotFront(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		if (ChestHighlights.slotMatches(slot)) ChestHighlights.drawSlotFront(graphics, slot.x, slot.y);
	}
}
