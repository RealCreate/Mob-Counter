package net.realcreate.mobcounter.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.item.crafting.display.RecipeDisplayId;
import net.realcreate.mobcounter.QuickCraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Quickcraft: notices a click on a recipe in the recipe book (Ctrl-click crafts it, see {@link QuickCraft}). */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
	@Inject(method = "handlePlaceRecipe", at = @At("HEAD"))
	private void mobcounter$recipeClicked(int containerId, RecipeDisplayId recipe, boolean useMaxItems, CallbackInfo ci) {
		QuickCraft.onRecipeClicked();
	}
}
