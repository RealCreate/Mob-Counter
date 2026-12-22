package net.realcreate.mobcounter;

import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.realcreate.mobcounter.versions.ui.ContainerSlotsAccessor;
import org.jspecify.annotations.Nullable;

/** The slots of a container screen. 26.4 made each slot a widget, so there is one of these per game version. */
final class ContainerCompat {
	private ContainerCompat() {}

	private static ContainerSlotsAccessor acc(AbstractContainerScreen<?> screen) {
		return (ContainerSlotsAccessor) screen;
	}

	/** The slot at this place on screen, or null. */
	static @Nullable Slot slotAt(AbstractContainerScreen<?> screen, double x, double y) {
		for (SlotGroup group : acc(screen).mobcounter$slotGroups()) {
			for (SlotWidget w : group.children()) {
				if (w.isMouseOver(x, y)) return w.slot();
			}
		}
		return null;
	}

	/** Clicks a slot the way the player does. */
	static void click(AbstractContainerScreen<?> screen, Slot slot, int button, ContainerInput input) {
		for (SlotGroup group : acc(screen).mobcounter$slotGroups()) {
			for (SlotWidget w : group.children()) {
				if (w.slot() == slot) {
					acc(screen).mobcounter$click(w, slot.index, button, input);
					return;
				}
			}
		}
	}

	/** Stops vanilla's "spread over the slots" drag. */
	static void stopQuickCraft(AbstractContainerScreen<?> screen) {
		acc(screen).mobcounter$setQuickCrafting(false);
		acc(screen).mobcounter$quickCraftSlots().clear();
	}
}
