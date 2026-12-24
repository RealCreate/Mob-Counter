package net.realcreate.mobcounter.mixin;

import net.minecraft.client.player.LocalPlayer;
import net.realcreate.mobcounter.AutoRefill;
import net.realcreate.mobcounter.SlotLocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The drop key: does nothing in a locked hotbar slot, and auto refill doesn't replace what you drop. */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
	@Inject(method = "drop(Z)Z", at = @At("HEAD"), cancellable = true)
	private void mobcounter$drop(boolean wholeStack, CallbackInfoReturnable<Boolean> cir) {
		if (SlotLocks.blocksDrop()) cir.setReturnValue(false);
		else AutoRefill.onDrop();
	}
}
