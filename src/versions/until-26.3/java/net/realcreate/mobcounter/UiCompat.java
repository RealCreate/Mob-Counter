package net.realcreate.mobcounter;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.material.FogType;
import net.realcreate.mobcounter.versions.ui.BiomeManagerAccessor;

/** Game code that changed in 26.4: there is one of these for 26.1 to 26.3 and one for 26.4. */
final class UiCompat {
	private UiCompat() {}

	/** Something drawn on the HUD. */
	interface HudPart {
		void draw(GuiGraphicsExtractor graphics, DeltaTracker delta);
	}

	static HudElement hud(HudPart part) {
		return part::draw;
	}

	/** The drawing pipeline for GUI sprites (see {@link Ui#sprite}). */
	static Object texturedPipeline() throws ReflectiveOperationException {
		// By name: the class of this field moved to another package in 26.3.
		return Class.forName("net.minecraft.client.renderer.RenderPipelines").getField("GUI_TEXTURED").get(null);
	}

	static void playSound(Holder<SoundEvent> sound, float pitch) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch));
	}

	/** True if the mouse is on the widget or it has the keyboard focus. */
	static boolean isHighlighted(AbstractWidget widget) {
		return widget.isHoveredOrFocused();
	}

	static boolean isVisible(AbstractWidget widget) {
		return widget.visible;
	}

	/** What the camera is in: water, lava, powder snow... */
	static FogType fluidInCamera(Camera camera) {
		return camera.getFluidInCamera();
	}

	/** The world's hashed seed as sent by the server, or 0 if it isn't known. */
	static long worldSeed(Minecraft client) {
		if (client.level == null) return 0;
		return ((BiomeManagerAccessor) client.level.getBiomeManager()).mobcounter$seed();
	}
}
