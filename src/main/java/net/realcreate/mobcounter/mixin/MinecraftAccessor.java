package net.realcreate.mobcounter.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets the autoclicker click the way a real mouse click does (attack, use, keep mining). */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
	@Invoker("startAttack")
	boolean mobcounter$startAttack();

	@Invoker("startUseItem")
	void mobcounter$startUseItem();

	@Invoker("continueAttack")
	void mobcounter$continueAttack(boolean leftClick);
}
