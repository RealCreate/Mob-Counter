package net.realcreate.mobcounter.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;
import net.realcreate.mobcounter.CraftHelper;
import net.realcreate.mobcounter.GhostCursor;
import net.realcreate.mobcounter.QuickCraft;
import net.realcreate.mobcounter.SlotLocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Quickcraft: notices a click on a recipe in the recipe book (Ctrl-click crafts it, see {@link QuickCraft}).
 * Locked slots ({@link SlotLocks}) and continuous crafting ({@link CraftHelper}) watch the clicks on slots.
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
	@Inject(method = "handlePlaceRecipe", at = @At("HEAD"))
	private void mobcounter$recipeClicked(int containerId, RecipeDisplayId recipe, boolean useMaxItems, CallbackInfo ci) {
		QuickCraft.onRecipeClicked();
	}

	/** Every click on a slot of a container goes through here: locked slots can't be emptied by accident. */
	@Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
	private void mobcounter$lockedSlot(int containerId, int slotId, int button, ContainerInput input, Player player, CallbackInfo ci) {
		if (SlotLocks.blocks(containerId, slotId, input)) ci.cancel();
		else GhostCursor.onClick();
	}

	/** Continuous crafting: notices when the crafting result is taken. */
	@Inject(method = "handleContainerInput", at = @At("RETURN"))
	private void mobcounter$slotClicked(int containerId, int slotId, int button, ContainerInput input, Player player, CallbackInfo ci) {
		CraftHelper.onSlotClicked(containerId, slotId, input);
	}
}
