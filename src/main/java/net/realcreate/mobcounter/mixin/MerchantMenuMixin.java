package net.realcreate.mobcounter.mixin;

import net.minecraft.world.inventory.MerchantMenu;
import net.realcreate.mobcounter.TradeHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Quick trading: notices which trade you click (see {@link TradeHelper}). */
@Mixin(MerchantMenu.class)
public abstract class MerchantMenuMixin {
	@Inject(method = "setSelectionHint", at = @At("HEAD"))
	private void mobcounter$tradeSelected(int index, CallbackInfo ci) {
		TradeHelper.onSelected((MerchantMenu) (Object) this, index);
	}
}
