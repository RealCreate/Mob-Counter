package net.realcreate.mobcounter.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.realcreate.mobcounter.ChestHighlights;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Inside a container, marks the slots holding the item you searched for in the chest tracker:
 * a coloured square behind the item and a border on top of it.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
	@Inject(method = "extractSlot", at = @At("HEAD"))
	private void mobcounter$slotBack(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		if (ChestHighlights.slotMatches(slot)) ChestHighlights.drawSlotBack(graphics, slot.x, slot.y);
	}

	@Inject(method = "extractSlot", at = @At("TAIL"))
	private void mobcounter$slotFront(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		if (ChestHighlights.slotMatches(slot)) ChestHighlights.drawSlotFront(graphics, slot.x, slot.y);
	}
}
