package net.realcreate.mobcounter.mixin;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.world.item.ItemStack;
import net.realcreate.mobcounter.ShulkerPreview;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;
import java.util.function.Consumer;

/** Shulker box preview: shulker boxes get a picture (the item grid) in their tooltip. */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
	@Inject(method = "getTooltipImage", at = @At("HEAD"), cancellable = true)
	private void mobcounter$shulkerGrid(CallbackInfoReturnable<Optional<TooltipComponent>> cir) {
		ShulkerPreview.Data data = ShulkerPreview.data((ItemStack) (Object) this);
		if (data != null) cir.setReturnValue(Optional.of(data));
	}

	/** Shulker box preview: leaves out the list of item names, since the grid shows them. */
	@Inject(method = "addToTooltip(Lnet/minecraft/core/component/DataComponentType;Lnet/minecraft/world/item/Item$TooltipContext;Lnet/minecraft/world/item/component/TooltipDisplay;Ljava/util/function/Consumer;Lnet/minecraft/world/item/TooltipFlag;)V",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void mobcounter$noNameList(DataComponentType<?> type, Item.TooltipContext context, TooltipDisplay display,
			Consumer<Component> consumer, TooltipFlag flag, CallbackInfo ci) {
		if (type == DataComponents.CONTAINER && ShulkerPreview.data((ItemStack) (Object) this) != null) ci.cancel();
	}
}
