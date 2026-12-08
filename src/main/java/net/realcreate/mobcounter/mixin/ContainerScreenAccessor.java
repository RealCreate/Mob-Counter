package net.realcreate.mobcounter.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Set;

/** Mouse Tweaks: find the slot under the mouse, click slots like the player does, and stop vanilla's drag-split. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
	@Invoker("getHoveredSlot")
	Slot mobcounter$slotAt(double x, double y);

	@Invoker("slotClicked")
	void mobcounter$click(Slot slot, int slotId, int button, ContainerInput input);

	@Accessor("isQuickCrafting")
	void mobcounter$setQuickCrafting(boolean value);

	@Accessor("leftPos")
	int mobcounter$left();

	@Accessor("topPos")
	int mobcounter$top();

	@Accessor("imageWidth")
	int mobcounter$imageWidth();

	@Accessor("quickCraftSlots")
	Set<Slot> mobcounter$quickCraftSlots();
}
