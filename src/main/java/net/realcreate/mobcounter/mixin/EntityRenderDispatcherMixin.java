package net.realcreate.mobcounter.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.realcreate.mobcounter.MobCounterConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * "Entity rendering" off: the world skips drawing every entity (mobs, players, items, minecarts...),
 * except your own player so third person still shows you. Entities are only hidden, not removed:
 * the mob counter and ESP tracers/boxes keep working.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void mobcounter$hideEntities(Entity entity, Frustum frustum, double camX, double camY, double camZ,
			CallbackInfoReturnable<Boolean> cir) {
		if (!MobCounterConfig.get().renderEntities && entity != Minecraft.getInstance().player) {
			cir.setReturnValue(false);
		}
	}
}
