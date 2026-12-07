package net.realcreate.mobcounter.mixin;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import net.realcreate.mobcounter.Freecam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Freecam: moving the mouse turns the free camera instead of the player. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Redirect(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
	private void mobcounter$turn(LocalPlayer player, double xo, double yo) {
		if (Freecam.active()) Freecam.turn(xo, yo);
		else player.turn(xo, yo);
	}
}
