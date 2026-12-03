package net.realcreate.mobcounter.mixin;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.realcreate.mobcounter.MobEsp;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives ESP mobs the vanilla glowing outline (seen through walls) in their Mob Counter colour. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void mobcounter$espOutline(Entity entity, EntityRenderState state, float partialTicks, CallbackInfo ci) {
		// A mob that already glows (Glowing effect, spectral arrow) keeps its vanilla/team colour.
		// 0 = no outline (EntityRenderState.NO_OUTLINE, not used directly: compile-time constants get baked in).
		if (state.outlineColor != 0) return;
		int color = MobEsp.outlineColor(entity);
		if (color != 0) {
			state.outlineColor = color;
		}
	}
}
