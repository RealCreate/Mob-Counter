package net.realcreate.mobcounter.versions.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.world.inventory.Slot;
import net.realcreate.mobcounter.ChestHighlights;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Marks the slots holding the item you searched for in the chest tracker: a coloured square behind the item and
 * a border on top of it. Since 26.4 each slot is a widget of its own, one pixel bigger than the item on every side.
 */
@Mixin(SlotWidget.class)
public abstract class SlotWidgetMixin {
	@Shadow @Final private Slot slot;

	@Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
	private void mobcounter$slotBack(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		SlotWidget me = (SlotWidget) (Object) this;
		if (ChestHighlights.slotMatches(slot)) ChestHighlights.drawSlotBack(graphics, me.getX() + 1, me.getY() + 1);
	}

	@Inject(method = "extractWidgetRenderState", at = @At("TAIL"))
	private void mobcounter$slotFront(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		SlotWidget me = (SlotWidget) (Object) this;
		if (ChestHighlights.slotMatches(slot)) ChestHighlights.drawSlotFront(graphics, me.getX() + 1, me.getY() + 1);
	}
}
