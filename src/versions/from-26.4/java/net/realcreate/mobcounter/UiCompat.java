package net.realcreate.mobcounter;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.material.FogType;

/** Game code that changed in 26.4: there is one of these for 26.1 to 26.3 and one for 26.4. */
final class UiCompat {
	private UiCompat() {}

	/** Something drawn on the HUD. */
	interface HudPart {
		void draw(GuiGraphicsExtractor graphics, DeltaTracker delta);
	}

	static HudElement hud(HudPart part) {
		return graphics -> part.draw(graphics, graphics.deltaTracker());
	}

	/** The drawing pipeline for GUI sprites (see {@link Ui#sprite}). */
	static Object texturedPipeline() throws ReflectiveOperationException {
		return GuiPipeline.TEXTURED;
	}

	static void playSound(Holder<SoundEvent> sound, float pitch) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, 0.25f));
	}

	/** True if the mouse is on the widget or it has the keyboard focus. */
	static boolean isHighlighted(AbstractWidget widget) {
		return widget.isHighlighted();
	}

	static boolean isVisible(AbstractWidget widget) {
		return widget.isVisible();
	}

	/** What the camera is in: water, lava, powder snow... */
	static FogType fluidInCamera(Camera camera) {
		return camera.getFogType();
	}

	/** The world's hashed seed as sent by the server, or 0 if it isn't known. Servers stopped sending it in 26.4. */
	static long worldSeed(Minecraft client) {
		return 0;
	}
}
