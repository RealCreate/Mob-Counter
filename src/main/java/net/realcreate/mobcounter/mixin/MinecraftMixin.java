package net.realcreate.mobcounter.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.realcreate.mobcounter.AutoClicker;
import net.realcreate.mobcounter.Freecam;
import net.realcreate.mobcounter.MobEsp;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Freecam: no clicks for the player while the camera is away (see below).
 *
 * <p>Tells the game that ESP mobs glow. This is the check vanilla uses for the outline, and the one that
 * performance mods (Sodium, Entity Culling) look at before hiding mobs behind walls, so the ESP outline
 * keeps showing through walls with them installed. The colour is set in {@link EntityRendererMixin}.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void mobcounter$espGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (MobEsp.outlineColor(entity) != 0) cir.setReturnValue(true);
	}

	/**
	 * Freecam: clicks don't reach the player standing back at its place. Otherwise left-click would mine and
	 * right-click would use whatever the (invisible to you) player happens to be looking at. The autoclicker's
	 * own clicks still go through (it attacks what the player was looking at when freecam started).
	 */
	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void mobcounter$freecamNoAttack(CallbackInfoReturnable<Boolean> cir) {
		if (Freecam.active() && !AutoClicker.clicking()) cir.setReturnValue(false);
	}

	/** Autoclicker "hold attack": keeps mining / attacking as if the attack button were held. */
	@ModifyVariable(method = "continueAttack", at = @At("HEAD"), argsOnly = true)
	private boolean mobcounter$autoclickHold(boolean leftClick) {
		return leftClick || AutoClicker.holdingAttack();
	}

	@Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
	private void mobcounter$freecamNoMining(boolean leftClick, CallbackInfo ci) {
		if (Freecam.active() && !AutoClicker.clicking()) ci.cancel();
	}

	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void mobcounter$freecamNoUse(CallbackInfo ci) {
		if (Freecam.active() && !AutoClicker.clicking()) ci.cancel();
	}

	@Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
	private void mobcounter$freecamNoPick(CallbackInfo ci) {
		if (Freecam.active()) ci.cancel();
	}
}
