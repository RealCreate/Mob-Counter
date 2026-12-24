package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The look of Mob Counter's screens. {@link #MINECRAFT} leaves the game's own buttons alone, so they follow your
 * resource packs (like Minecraft's High Contrast pack); the others draw plain buttons in their own colours over them.
 */
enum Theme {
	MINECRAFT(0, 0, 0, 0, 0, 0),
	DARK(0xB0101010, 0xFF242424, 0xFF3A3A3A, 0xFF5A5A5A, 0xFF303030, 0xFF4C8DFF),
	MIDNIGHT(0xC00A0F1E, 0xFF16203A, 0xFF22305A, 0xFF3D5599, 0xFF1D2744, 0xFFB48CFF),
	HIGH_CONTRAST(0xE0000000, 0xFF000000, 0xFF1E1E1E, 0xFF57FFE1, 0xFFC36CFF, 0xFFFFFFFF);

	/** Behind the screen, a button, a button under the mouse, its outline, the outline when greyed out, and slider fill. */
	private final int background, button, hover, outline, outlineOff, accent;

	Theme(int background, int button, int hover, int outline, int outlineOff, int accent) {
		this.background = background;
		this.button = button;
		this.hover = hover;
		this.outline = outline;
		this.outlineOff = outlineOff;
		this.accent = accent;
	}

	static Theme current() {
		return values()[Math.clamp(MobCounterConfig.get().settingsTheme, 0, values().length - 1)];
	}

	Component label() {
		return Component.translatable("mobcounter.theme." + ordinal());
	}

	/** Called by {@link ModScreen} after the game's own background. */
	static void drawBackground(Screen screen, GuiGraphicsExtractor graphics) {
		Theme t = current();
		if (t != MINECRAFT) graphics.fill(0, 0, screen.width, screen.height, t.background);
	}

	/** Called by {@link ModScreen} after the game drew the widgets. */
	static void drawWidgets(Screen screen, GuiGraphicsExtractor graphics) {
		Theme t = current();
		if (t == MINECRAFT) return;
		for (GuiEventListener child : screen.children()) {
			if (child instanceof AbstractWidget w && UiCompat.isVisible(w)
					&& (w instanceof Button || w instanceof CycleButton<?> || w instanceof Setting.Slider)) {
				t.draw(graphics, w);
			}
		}
	}

	private void draw(GuiGraphicsExtractor graphics, AbstractWidget w) {
		int x = w.getX(), y = w.getY(), width = w.getWidth(), height = w.getHeight();
		boolean lit = w.active && UiCompat.isHighlighted(w);
		graphics.fill(x, y, x + width, y + height, lit ? hover : button);
		if (w instanceof Setting.Slider s) {
			int knob = x + 1 + (int) Math.round(s.position() * (width - 5));
			graphics.fill(x + 1, y + height - 3, knob, y + height - 1, accent);
			graphics.fill(knob, y + 1, knob + 3, y + height - 1, accent);
		}
		graphics.outline(x, y, width, height, lit ? accent : w.active ? outline : outlineOff);
		Font font = Minecraft.getInstance().font;
		Component text = Ui.fit(font, w.getMessage(), width - 4);
		graphics.centeredText(font, text, x + width / 2, y + (height - 8) / 2, w.active ? Ui.WHITE : 0xFF909090);
	}
}
