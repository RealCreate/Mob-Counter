package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Colour picker, like the ones in paint programs:
 * <ul>
 * <li>a big square: left to right goes from grey to full colour, top to bottom from bright to dark;</li>
 * <li>a hue bar next to it (red, yellow, green, cyan, blue, purple);</li>
 * <li>a transparency bar on a checkerboard: top is solid, bottom is invisible;</li>
 * <li>red/green/blue/transparency sliders, a hex box ("#RRGGBB", or "#RRGGBBAA" with transparency),
 * a preview of the old and new colour, and a palette of preset colours.</li>
 * </ul>
 * Calls {@code onDone} with the colour when you press Done, or with null for the reset button
 * ("Use type colour" for mobs, "Default" for the chest highlight). Cancel or Esc leaves the colour as it was.
 */
public class ColourPickerScreen extends ModScreen {
	/** Preset palette: the 16 Minecraft text colours plus some extra bright and soft colours. */
	private static final int[] PALETTE = {
			0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5555FF, 0xFF55FF, 0xFFFFFF,
			0xAA0000, 0xAA5500, 0xAAAA00, 0x00AA00, 0x00AAAA, 0x0000AA, 0xAA00AA, 0xAAAAAA,
			0xFF8080, 0xFFC080, 0xFFFFA0, 0xA0FFA0, 0xA0E0FF, 0xA0A0FF, 0xFFA0FF, 0x555555,
			0xFF0066, 0xFF6600, 0xCCFF00, 0x00FF99, 0x0099FF, 0x6600FF, 0xFF00CC, 0x000000};
	private static final int CELL = 14;
	private static final int BAR_W = 12;
	private static final int CHECKER = 4;
	private static final int CHECK_LIGHT = 0xFFCCCCCC, CHECK_DARK = 0xFF8C8C8C;

	private final @Nullable Screen parent;
	private final Consumer<@Nullable String> onDone;
	private final @Nullable Component resetLabel, resetTip;
	private final int original;
	/** The colour as 0xAARRGGBB, and the same as hue (0-1), saturation (0-1) and brightness (0-1). */
	private int argb;
	private float hue, sat, val;
	private ChannelSlider red, green, blue;
	private AlphaSlider alpha;
	private EditBox hexBox;
	private Button doneButton;
	private final List<Button> paletteButtons = new ArrayList<>();
	private boolean updating;
	private boolean hexValid = true;
	/** Layout: the square, the two bars and the preview. */
	private int sqX, sqY, sq, hueX, alphaX, previewX, previewY;

	private enum Drag { NONE, SQUARE, HUE, ALPHA }
	private Drag drag = Drag.NONE;

	/**
	 * @param allowTypeColour show a "Use type colour" button (for per-mob colours)
	 */
	public ColourPickerScreen(@Nullable Screen parent, Component title, String initial, boolean allowTypeColour, Consumer<@Nullable String> onDone) {
		this(parent, title, initial, allowTypeColour ? Component.translatable("mobcounter.colour.use_type") : null,
				Component.translatable("mobcounter.colour.use_type_tip"), onDone);
	}

	/**
	 * @param resetLabel text of a button that calls {@code onDone} with null (or null for no such button)
	 * @param resetTip   its tooltip
	 */
	public ColourPickerScreen(@Nullable Screen parent, Component title, String initial, @Nullable Component resetLabel,
			@Nullable Component resetTip, Consumer<@Nullable String> onDone) {
		super(title);
		this.parent = parent;
		this.onDone = onDone;
		this.resetLabel = resetLabel;
		this.resetTip = resetTip;
		Integer c = MobCounterConfig.parseColor(initial);
		this.argb = c != null ? c : 0xFFFFFFFF;
		this.original = argb;
		fromRgb();
	}

	@Override
	protected void init() {
		int left = this.width / 2 - 155;
		// The square shrinks on short windows: title, square, hint line, palette (2 rows) and buttons.
		sq = Math.clamp(this.height - 28 - 18 - 2 * (CELL + 2) - 36, 56, 104);
		sqX = left;
		sqY = Math.max(24, (this.height - (sq + 18 + 2 * (CELL + 2) + 36)) / 2 + 12);
		hueX = sqX + sq + 6;
		alphaX = hueX + BAR_W + 6;
		int rx = alphaX + BAR_W + 10;
		int rw = left + 310 - rx;

		int sh = Math.clamp((sq - 24) / 4, 14, 20);
		int step = (sq - 20) / 4;
		red = addRenderableWidget(new ChannelSlider(rx, sqY, rw, sh, 16, "mobcounter.colour.red"));
		green = addRenderableWidget(new ChannelSlider(rx, sqY + step, rw, sh, 8, "mobcounter.colour.green"));
		blue = addRenderableWidget(new ChannelSlider(rx, sqY + 2 * step, rw, sh, 0, "mobcounter.colour.blue"));
		alpha = addRenderableWidget(new AlphaSlider(rx, sqY + 3 * step, rw, sh));
		alpha.setTooltip(Tooltip.create(Component.translatable("mobcounter.colour.transparency.tip")));

		// Hex row at the bottom of the square: old/new preview, "Hex:" and the box.
		int rowY = sqY + sq - 18;
		previewX = rx;
		previewY = rowY;
		int labelX = rx + 34;
		int boxX = labelX + this.font.width(Component.translatable("mobcounter.colour.hex")) + 4;
		hexBox = new ValueBox(this.font, boxX, rowY, rx + rw - boxX, 18, Component.translatable("mobcounter.colour.hex"),
				() -> MobCounterConfig.formatArgb(argb));
		hexBox.setMaxLength(9);
		hexBox.setHint(Component.literal("#RRGGBBAA"));
		hexBox.setValue(MobCounterConfig.formatArgb(argb));
		hexBox.setTooltip(Tooltip.create(Component.translatable("mobcounter.colour.hex.tip")));
		hexBox.setResponder(value -> {
			if (updating) return;
			Integer parsed = MobCounterConfig.parseColor(value);
			hexValid = parsed != null;
			if (parsed != null) {
				hexBox.setTextColor(0xFFE0E0E0);
				argb = parsed;
				fromRgb();
				syncWidgets(false);
			} else {
				hexBox.setTextColor(0xFFFF5555);
			}
			updateDone();
		});
		addRenderableWidget(hexBox);

		// Palette: real buttons, so they work with Tab/Enter as well as the mouse. They keep the transparency.
		paletteButtons.clear();
		int perRow = PALETTE.length / 2;
		int paletteX = this.width / 2 - (perRow * (CELL + 2)) / 2;
		int paletteY = sqY + sq + 18;
		for (int i = 0; i < PALETTE.length; i++) {
			int colour = PALETTE[i];
			Button b = Button.builder(Ui.swatchText(MobCounterConfig.formatColor(colour)), btn -> {
						argb = (argb & 0xFF000000) | colour;
						fromRgb();
						syncWidgets(true);
					})
					.bounds(paletteX + (i % perRow) * (CELL + 2), paletteY + (i / perRow) * (CELL + 2), CELL, CELL)
					.tooltip(Tooltip.create(Component.literal(MobCounterConfig.formatColor(colour))))
					.build();
			paletteButtons.add(addRenderableWidget(b));
		}

		// Bottom row; Done is always the right-most button.
		int by = Math.min(paletteY + 2 * (CELL + 2) + 6, this.height - 24);
		if (resetLabel != null) {
			addRenderableWidget(Button.builder(resetLabel, b -> finish(null))
					.tooltip(resetTip == null ? null : Tooltip.create(resetTip))
					.bounds(this.width / 2 - 155, by, 100, 20).build());
			addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose())
					.bounds(this.width / 2 - 50, by, 100, 20).build());
			doneButton = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> finish(MobCounterConfig.formatArgb(argb)))
					.bounds(this.width / 2 + 55, by, 100, 20).build());
		} else {
			addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose())
					.bounds(this.width / 2 - 154, by, Ui.BOTTOM_BUTTON_W, 20).build());
			doneButton = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> finish(MobCounterConfig.formatArgb(argb)))
					.bounds(this.width / 2 + 4, by, Ui.BOTTOM_BUTTON_W, 20).build());
		}
		updateDone();
	}

	/** Done is greyed out (with a reason) while the hex box holds something that isn't a colour. */
	private void updateDone() {
		if (doneButton == null) return;
		doneButton.active = hexValid;
		doneButton.setTooltip(hexValid ? null : Tooltip.create(Component.translatable("mobcounter.colour.invalid")));
	}

	// ---------------------------------------------------------------- colour maths

	/** Works out hue/saturation/brightness from {@link #argb}; keeps the hue for greys so the square doesn't jump. */
	private void fromRgb() {
		float r = ((argb >> 16) & 0xFF) / 255f, g = ((argb >> 8) & 0xFF) / 255f, b = (argb & 0xFF) / 255f;
		float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
		float d = max - min;
		val = max;
		sat = max == 0 ? 0 : d / max;
		if (d > 0) {
			float h;
			if (max == r) h = ((g - b) / d) % 6;
			else if (max == g) h = (b - r) / d + 2;
			else h = (r - g) / d + 4;
			h /= 6;
			hue = h < 0 ? h + 1 : h;
		}
	}

	/** Sets {@link #argb} from hue/saturation/brightness, keeping the transparency. */
	private void fromHsv() {
		argb = (argb & 0xFF000000) | (hsv(hue, sat, val) & 0xFFFFFF);
	}

	/** Opaque colour for hue, saturation and brightness (each 0-1). */
	private static int hsv(float h, float s, float v) {
		float hh = (h >= 1 ? 0 : h) * 6;
		int i = (int) hh;
		float f = hh - i;
		float p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
		float r, g, b;
		switch (i) {
			case 0 -> { r = v; g = t; b = p; }
			case 1 -> { r = q; g = v; b = p; }
			case 2 -> { r = p; g = v; b = t; }
			case 3 -> { r = p; g = q; b = v; }
			case 4 -> { r = t; g = p; b = v; }
			default -> { r = v; g = p; b = q; }
		}
		return 0xFF000000 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
	}

	private int alphaValue() {
		return argb >>> 24;
	}

	/** Moves the sliders (and the hex box if asked) to the current colour. */
	private void syncWidgets(boolean updateHex) {
		updating = true;
		red.setChannel((argb >> 16) & 0xFF);
		green.setChannel((argb >> 8) & 0xFF);
		blue.setChannel(argb & 0xFF);
		alpha.setAlpha(alphaValue());
		if (updateHex) {
			hexBox.setValue(MobCounterConfig.formatArgb(argb));
			hexBox.setTextColor(0xFFE0E0E0);
			hexValid = true;
			updateDone();
		}
		updating = false;
	}

	private void finish(@Nullable String colour) {
		onDone.accept(colour);
		GameCompat.setScreen(parent);
	}

	// ---------------------------------------------------------------- mouse on the square and bars

	private boolean in(double mx, double my, int x, int w) {
		return mx >= x && mx < x + w && my >= sqY && my < sqY + sq;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (Ui.isLeftClick(event)) {
			if (in(event.x(), event.y(), sqX, sq)) drag = Drag.SQUARE;
			else if (in(event.x(), event.y(), hueX, BAR_W)) drag = Drag.HUE;
			else if (in(event.x(), event.y(), alphaX, BAR_W)) drag = Drag.ALPHA;
			if (drag != Drag.NONE) {
				setFocused(null);
				dragTo(event.x(), event.y());
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (drag != Drag.NONE) {
			dragTo(event.x(), event.y());
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (drag != Drag.NONE) {
			drag = Drag.NONE;
			return true;
		}
		return super.mouseReleased(event);
	}

	private void dragTo(double mx, double my) {
		float fy = (float) Math.clamp((my - sqY) / (sq - 1), 0, 1);
		switch (drag) {
			case SQUARE -> {
				sat = (float) Math.clamp((mx - sqX) / (sq - 1), 0, 1);
				val = 1 - fy;
				fromHsv();
			}
			case HUE -> {
				hue = Math.min(fy, 0.9999f);
				fromHsv();
			}
			case ALPHA -> argb = (Math.round((1 - fy) * 255) << 24) | (argb & 0xFFFFFF);
			default -> {
				return;
			}
		}
		syncWidgets(true);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		String name = InputConstants.getKey(event).getName();
		if (hexBox.isFocused() && (name.equals("key.keyboard.enter") || name.equals("key.keyboard.keypad.enter"))) {
			if (hexValid) finish(MobCounterConfig.formatArgb(argb));
			return true;
		}
		return super.keyPressed(event);
	}

	// ---------------------------------------------------------------- drawing

	@Override
	protected void drawScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.drawScreen(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, this.title, this.width / 2, 10, Ui.WHITE);

		// The square: each column goes from the colour at full brightness (top) to black (bottom).
		graphics.fill(sqX - 1, sqY - 1, sqX + sq + 1, sqY + sq + 1, 0xFF000000);
		for (int x = 0; x < sq; x++) {
			int top = hsv(hue, x / (float) (sq - 1), 1);
			graphics.fillGradient(sqX + x, sqY, sqX + x + 1, sqY + sq, top, 0xFF000000);
		}
		int mx = sqX + Math.round(sat * (sq - 1)), my = sqY + Math.round((1 - val) * (sq - 1));
		ring(graphics, mx, my, val > 0.5f ? 0xFF000000 : Ui.WHITE);

		// Hue bar: red, yellow, green, cyan, blue, purple and back to red.
		graphics.fill(hueX - 1, sqY - 1, hueX + BAR_W + 1, sqY + sq + 1, 0xFF000000);
		for (int i = 0; i < 6; i++) {
			int y0 = sqY + sq * i / 6, y1 = sqY + sq * (i + 1) / 6;
			graphics.fillGradient(hueX, y0, hueX + BAR_W, y1, hsv(i / 6f, 1, 1), hsv((i + 1) / 6f, 1, 1));
		}
		barMarker(graphics, hueX, sqY + Math.round(hue * (sq - 1)));

		// Transparency bar on a checkerboard: solid at the top, invisible at the bottom.
		graphics.fill(alphaX - 1, sqY - 1, alphaX + BAR_W + 1, sqY + sq + 1, 0xFF000000);
		checker(graphics, alphaX, sqY, BAR_W, sq);
		graphics.fillGradient(alphaX, sqY, alphaX + BAR_W, sqY + sq, 0xFF000000 | argb, argb & 0xFFFFFF);
		barMarker(graphics, alphaX, sqY + Math.round((1 - alphaValue() / 255f) * (sq - 1)));

		// Preview: the colour before (left half) and now (right half), on a checkerboard to show transparency.
		graphics.fill(previewX - 1, previewY - 1, previewX + 31, previewY + 19, Ui.WHITE);
		checker(graphics, previewX, previewY, 30, 18);
		graphics.fill(previewX, previewY, previewX + 15, previewY + 18, original);
		graphics.fill(previewX + 15, previewY, previewX + 30, previewY + 18, argb);
		graphics.text(this.font, Component.translatable("mobcounter.colour.hex"), previewX + 34, previewY + 5, Ui.WHITE, true);

		// What the two last hex digits mean.
		graphics.centeredText(this.font, Component.translatable("mobcounter.colour.hex_hint"), this.width / 2, sqY + sq + 5, Ui.GRAY);

		// White frame around the palette colour that is currently picked.
		for (int i = 0; i < PALETTE.length; i++) {
			if ((PALETTE[i] & 0xFFFFFF) == (argb & 0xFFFFFF)) {
				Button b = paletteButtons.get(i);
				graphics.outline(b.getX() - 1, b.getY() - 1, b.getWidth() + 2, b.getHeight() + 2, Ui.WHITE);
			}
		}

		if (drag == Drag.NONE) {
			if (in(mouseX, mouseY, sqX, sq)) {
				graphics.setTooltipForNextFrame(this.font, Component.translatable("mobcounter.colour.square.tip"), mouseX, mouseY);
			} else if (in(mouseX, mouseY, hueX, BAR_W)) {
				graphics.setTooltipForNextFrame(this.font, Component.translatable("mobcounter.colour.hue.tip"), mouseX, mouseY);
			} else if (in(mouseX, mouseY, alphaX, BAR_W)) {
				graphics.setTooltipForNextFrame(this.font, Component.translatable("mobcounter.colour.alpha_bar.tip",
						transparencyPercent(alphaValue())), mouseX, mouseY);
			} else if (mouseX >= previewX && mouseX < previewX + 30 && mouseY >= previewY && mouseY < previewY + 18) {
				graphics.setTooltipForNextFrame(this.font, Component.translatable("mobcounter.colour.preview.tip"), mouseX, mouseY);
			}
		}
	}

	private static void checker(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
		for (int cy = 0; cy < h; cy += CHECKER) {
			for (int cx = 0; cx < w; cx += CHECKER) {
				boolean light = ((cx / CHECKER) + (cy / CHECKER)) % 2 == 0;
				graphics.fill(x + cx, y + cy, x + Math.min(w, cx + CHECKER), y + Math.min(h, cy + CHECKER), light ? CHECK_LIGHT : CHECK_DARK);
			}
		}
	}

	/** A small square ring around the picked point in the big square. */
	private static void ring(GuiGraphicsExtractor graphics, int x, int y, int colour) {
		graphics.outline(x - 3, y - 3, 7, 7, colour);
		graphics.outline(x - 2, y - 2, 5, 5, colour == Ui.WHITE ? 0xFF000000 : Ui.WHITE);
	}

	/** Arrows on both sides of a bar, and a line across it. */
	private static void barMarker(GuiGraphicsExtractor graphics, int x, int y) {
		graphics.fill(x - 1, y - 1, x + BAR_W + 1, y + 2, 0xFF000000);
		graphics.fill(x, y, x + BAR_W, y + 1, Ui.WHITE);
		graphics.fill(x - 3, y - 2, x - 1, y + 3, Ui.WHITE);
		graphics.fill(x + BAR_W + 1, y - 2, x + BAR_W + 3, y + 3, Ui.WHITE);
	}

	/** 0% = solid, 100% = invisible. */
	static int transparencyPercent(int alpha) {
		return Math.round((255 - alpha) * 100 / 255f);
	}

	@Override
	public void onClose() {
		GameCompat.setScreen(parent);
	}

	/** Slider for one colour channel (0-255). */
	private class ChannelSlider extends AbstractSliderButton {
		private final int shift;
		private final String key;

		ChannelSlider(int x, int y, int width, int height, int shift, String key) {
			super(x, y, width, height, Component.empty(), ((argb >> shift) & 0xFF) / 255.0);
			this.shift = shift;
			this.key = key;
			updateMessage();
		}

		int channel() {
			return (int) Math.round(this.value * 255);
		}

		void setChannel(int v) {
			this.value = v / 255.0;
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.translatable(key, channel()));
		}

		@Override
		protected void applyValue() {
			if (updating) return;
			argb = (argb & ~(0xFF << shift)) | (channel() << shift);
			fromRgb();
			syncWidgets(true);
		}
	}

	/** Transparency slider: 0% (solid) on the left to 100% (invisible) on the right. */
	private class AlphaSlider extends AbstractSliderButton {
		AlphaSlider(int x, int y, int width, int height) {
			super(x, y, width, height, Component.empty(), (255 - (argb >>> 24)) / 255.0);
			updateMessage();
		}

		int alpha() {
			return 255 - (int) Math.round(this.value * 255);
		}

		void setAlpha(int a) {
			this.value = (255 - a) / 255.0;
			updateMessage();
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.translatable("mobcounter.colour.transparency", transparencyPercent(alpha())));
		}

		@Override
		protected void applyValue() {
			if (updating) return;
			argb = (alpha() << 24) | (argb & 0xFFFFFF);
			syncWidgets(true);
		}
	}
}
