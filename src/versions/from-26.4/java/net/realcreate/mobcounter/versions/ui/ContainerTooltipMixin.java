package net.realcreate.mobcounter.versions.ui;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.realcreate.mobcounter.ShulkerPreview;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shulker box preview: leaves out the list of item names (26.4 has a second method that adds it). */
@Mixin(ItemStack.class)
public abstract class ContainerTooltipMixin {
	@Inject(method = "addToTooltip(Lnet/minecraft/core/component/DataComponentType;Lnet/minecraft/world/item/component/TooltipProvider$Getter;Lnet/minecraft/world/item/Item$TooltipContext;Lnet/minecraft/world/item/component/TooltipDisplay;Ljava/util/function/Consumer;Lnet/minecraft/world/item/TooltipFlag;)V",
			at = @At("HEAD"), cancellable = true)
	private void mobcounter$noNameList(CallbackInfo ci, @Local(argsOnly = true) DataComponentType<?> type) {
		if (type == DataComponents.CONTAINER && ShulkerPreview.data((ItemStack) (Object) this) != null) ci.cancel();
	}
}
