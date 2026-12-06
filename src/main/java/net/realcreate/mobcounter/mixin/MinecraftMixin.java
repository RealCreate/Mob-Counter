package net.realcreate.mobcounter.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.realcreate.mobcounter.MobEsp;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tells the game that ESP mobs glow. This is the check vanilla uses for the outline, and the one that
 * performance mods (Sodium, Entity Culling) look at before hiding mobs behind walls, so the ESP outline
 * keeps showing through walls with them installed. The colour is set in {@link EntityRendererMixin}.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void mobcounter$espGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (MobEsp.outlineColor(entity) != 0) cir.setReturnValue(true);
	}
}
