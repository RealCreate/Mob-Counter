package net.realcreate.mobcounter;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.TextureSetup;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Smooth drawing for the info panel at sizes other than 100%.
 *
 * <p>Minecraft draws text, item icons and sprites (hearts) with "nearest pixel" sampling, which is sharp at
 * whole-number sizes but jagged at in-between sizes such as 85% or 115%: some pixels of a letter become two
 * screen pixels wide and others one. While {@link #active} is true, the text, items and sprites drawn are
 * marked, and the mixins (GlyphRenderStateMixin, BlitRenderStateMixin, GuiItemRenderStateMixin,
 * GuiRendererMixin) draw those with smooth (linear) sampling instead, so they scale evenly. At whole-number sizes
 * nothing changes and everything stays pixel-sharp.
 */
public final class SmoothText {
	/** Set while the info panel draws its contents at an in-between size. */
	public static boolean active;

	private SmoothText() {}

	// The texture classes moved to another package in 26.3, so they are only reached by reflection here:
	// one jar works on both.
	private static boolean broken;
	private static Constructor<?> setupMaker;
	private static Method[] getters;
	private static Method clampToEdge;
	private static Object linearMode;
	private static TextureSetup lastIn, lastOut;

	/** The same textures, but the first one sampled smoothly. Returns {@code setup} unchanged if that fails. */
	public static TextureSetup linear(TextureSetup setup) {
		if (broken || setup == null) return setup;
		if (setup.equals(lastIn)) return lastOut;
		try {
			if (setupMaker == null) {
				for (Constructor<?> c : TextureSetup.class.getDeclaredConstructors()) {
					if (c.getParameterCount() == 6) setupMaker = c;
				}
				getters = new Method[6];
				String[] names = {"texure0", "texure1", "texure2", "sampler0", "sampler1", "sampler2"};
				for (int i = 0; i < 6; i++) getters[i] = TextureSetup.class.getMethod(names[i]);
				Object cache = RenderSystem.class.getMethod("getSamplerCache").invoke(null);
				for (Method m : cache.getClass().getMethods()) {
					if (m.getName().equals("getClampToEdge") && m.getParameterCount() == 1) clampToEdge = m;
				}
				@SuppressWarnings({"unchecked", "rawtypes"})
				Object mode = Enum.valueOf((Class) clampToEdge.getParameterTypes()[0], "LINEAR");
				linearMode = mode;
			}
			Object[] parts = new Object[6];
			for (int i = 0; i < 6; i++) parts[i] = getters[i].invoke(setup);
			if (parts[0] == null) return setup;
			parts[3] = clampToEdge.invoke(RenderSystem.class.getMethod("getSamplerCache").invoke(null), linearMode);
			TextureSetup out = (TextureSetup) setupMaker.newInstance(parts);
			lastIn = setup;
			lastOut = out;
			return out;
		} catch (ReflectiveOperationException | RuntimeException e) {
			broken = true;
			MobCounterClient.LOGGER.warn("Info panel: smooth scaling isn't available, drawing it pixel-sharp instead", e);
			return setup;
		}
	}

	/** True if drawing at {@code scale} (on top of the GUI scale) doesn't land on whole screen pixels. */
	static boolean needed(float scale) {
		double px = scale * Minecraft.getInstance().getWindow().getGuiScale();
		return Math.abs(px - Math.round(px)) > 0.01;
	}
}
