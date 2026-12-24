package net.realcreate.mobcounter.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The presses of a key the game hasn't handled yet (for the drop key and locked slots). */
@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
	@Accessor("clickCount")
	int mobcounter$clickCount();

	@Accessor("clickCount")
	void mobcounter$setClickCount(int count);
}
