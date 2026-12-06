package net.realcreate.mobcounter.mixin;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.realcreate.mobcounter.MobEsp;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Colours the glowing outline of ESP mobs (switched on by {@link MinecraftMixin}) in their Mob Counter colour. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void mobcounter$espOutline(Entity entity, EntityRenderState state, float partialTicks, CallbackInfo ci) {
		// A mob that really glows (Glowing effect, spectral arrow) keeps its vanilla/team colour. Other ESP mobs
		// get the outline from MinecraftMixin (in the team colour, usually white): give them their own colour.
		if (entity.isCurrentlyGlowing()) return;
		int color = MobEsp.outlineColor(entity);
		if (color != 0) {
			state.outlineColor = color;
		}
	}
}
