package net.realcreate.mobcounter.versions.ui;

import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;
import java.util.Set;

/** Mouse Tweaks: the slot widgets, clicking slots like the player does, and stopping vanilla's drag-split. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerSlotsAccessor {
	@Accessor("slotGroups")
	List<SlotGroup> mobcounter$slotGroups();

	@Invoker("slotClicked")
	void mobcounter$click(SlotWidget slot, int slotId, int button, ContainerInput input);

	@Invoker("setQuickCrafting")
	void mobcounter$setQuickCrafting(boolean value);

	@Accessor("quickCraftSlots")
	Set<SlotWidget> mobcounter$quickCraftSlots();
}
