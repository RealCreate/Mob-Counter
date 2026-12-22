package net.realcreate.mobcounter.versions.ui;

import net.minecraft.world.level.biome.BiomeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * The world's hashed seed (sent by every server up to 26.3, the same each time you join). The chest tracker uses it to
 * tell worlds apart, e.g. the servers behind one proxy address.
 */
@Mixin(BiomeManager.class)
public interface BiomeManagerAccessor {
	@Accessor("biomeZoomSeed")
	long mobcounter$seed();
}
