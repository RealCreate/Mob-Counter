package net.realcreate.mobcounter.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.realcreate.mobcounter.KeyCombos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Minecraft tells KeyMapping about every key and mouse button that goes down or up while playing. Key
 * combinations ({@link KeyCombos}) listen in here, so they see every key, in the order it was pressed,
 * the same way on 26.2 (GLFW) and 26.3 (SDL).
 */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
	@Inject(method = "set", at = @At("HEAD"))
	private static void mobcounter$keyChanged(InputConstants.Key key, boolean down, CallbackInfo ci) {
		KeyCombos.onKey(key, down);
	}
}
