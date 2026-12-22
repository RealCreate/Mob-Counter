package net.realcreate.mobcounter.versions.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.realcreate.mobcounter.ChestHighlights;
import net.realcreate.mobcounter.InventoryTools;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Container screens: draws the sort and layout buttons (see {@link InventoryTools}), and marks the slots holding
 * the item you searched for in the chest tracker: a coloured square behind the item and a border on top of it.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerDrawMixin {
	@Inject(method = "extractContents", at = @At("TAIL"))
	private void mobcounter$invButtons(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		InventoryTools.extract((AbstractContainerScreen<?>) (Object) this, graphics, mouseX, mouseY);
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
