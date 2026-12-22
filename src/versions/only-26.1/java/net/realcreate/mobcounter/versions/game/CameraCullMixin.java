package net.realcreate.mobcounter.versions.game;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.LevelRenderer;
import net.realcreate.mobcounter.Freecam;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Freecam: inside blocks the normal "hide what's behind walls" check would hide the world, so it is off while the
 * camera is away, like for spectators.
 */
@Mixin(LevelRenderer.class)
public abstract class CameraCullMixin {
	@ModifyExpressionValue(method = "cullTerrain", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;smartCull:Z"))
	private boolean mobcounter$freecamCull(boolean smartCull) {
		return smartCull && !Freecam.active();
	}
}
