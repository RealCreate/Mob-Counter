package net.realcreate.mobcounter.mixin;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.realcreate.mobcounter.QuickCraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Quickcraft: when the crafting grid changes (the recipe book filled it) while Ctrl is held, craft it. */
@Mixin({CraftingMenu.class, InventoryMenu.class})
public abstract class CraftingMenusMixin {
	@Inject(method = "slotsChanged", at = @At("RETURN"))
	private void mobcounter$quickcraft(Container container, CallbackInfo ci) {
		QuickCraft.onGridChanged();
	}
}
