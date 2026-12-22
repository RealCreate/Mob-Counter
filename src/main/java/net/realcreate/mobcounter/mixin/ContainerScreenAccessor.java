package net.realcreate.mobcounter.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where a container screen is on the window. Slots are reached through {@code ContainerCompat}. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
	@Accessor("leftPos")
	int mobcounter$left();

	@Accessor("topPos")
	int mobcounter$top();

	@Accessor("imageWidth")
	int mobcounter$imageWidth();
}
