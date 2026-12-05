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
 *
 * <p>26.3 added a partial-tick argument to {@code shouldRender}, so there is one hook per version;
 * only the matching one applies ({@code require = 0}).
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
	@Inject(method = "shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDD)Z",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void mobcounter$hideEntities262(Entity entity, Frustum frustum, double camX, double camY, double camZ,
			CallbackInfoReturnable<Boolean> cir) {
		if (hide(entity)) cir.setReturnValue(false);
	}

	@Inject(method = "shouldRender(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/culling/Frustum;DDDF)Z",
			at = @At("HEAD"), cancellable = true, require = 0)
	private void mobcounter$hideEntities263(Entity entity, Frustum frustum, double camX, double camY, double camZ,
			float partialTick, CallbackInfoReturnable<Boolean> cir) {
		if (hide(entity)) cir.setReturnValue(false);
	}

	private static boolean hide(Entity entity) {
		return !MobCounterConfig.get().renderEntities && entity != Minecraft.getInstance().player;
	}
}
