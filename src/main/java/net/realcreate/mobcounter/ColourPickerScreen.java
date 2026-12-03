package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Colour picker: a preview, red/green/blue sliders, a hex box and a palette of preset colours.
 * Calls {@code onDone} with "#RRGGBB" when you press Done, or with null for "Use type colour".
 * Cancel or Esc leaves the colour as it was.
 */
public class ColourPickerScreen extends Screen {
	/** Preset palette: the 16 Minecraft text colours plus some extra bright and soft colours. */
	private static final int[] PALETTE = {
			0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5555FF, 0xFF55FF, 0xFFFFFF,
			0xAA0000, 0xAA5500, 0xAAAA00, 0x00AA00, 0x00AAAA, 0x0000AA, 0xAA00AA, 0xAAAAAA,
			0xFF8080, 0xFFC080, 0xFFFFA0, 0xA0FFA0, 0xA0E0FF, 0xA0A0FF, 0xFFA0FF, 0x555555,
			0xFF0066, 0xFF6600, 0xCCFF00, 0x00FF99, 0x0099FF, 0x6600FF, 0xFF00CC, 0x000000};
	private static final int CELL = 14;

	private final @Nullable Screen parent;
	private final Consumer<@Nullable String> onDone;
	private final boolean allowTypeColour;
	private int rgb;
	private ChannelSlider red, green, blue;
	private EditBox hexBox;
	private Button doneButton;
	private final List<Button> paletteButtons = new ArrayList<>();
	private boolean updating;
	private boolean hexValid = true;
	private int previewX, previewY;

	/**
	 * @param allowTypeColour show a "Use type colour" button (for per-mob colours)
	 */
	public ColourPickerScreen(@Nullable Screen parent, Component title, String initial, boolean allowTypeColour, Consumer<@Nullable String> onDone) {
		super(title);
		this.parent = parent;
		this.onDone = onDone;
		this.allowTypeColour = allowTypeColour;
		Integer c = MobCounterConfig.parseColor(initial);
		this.rgb = c != null ? c & 0xFFFFFF : 0xFFFFFF;
	}

	@Override
	protected void init() {
		int left = this.width / 2 - 155;
		int top = Math.max(28, this.height / 2 - 100);
		previewX = left;
		previewY = top;

		int sx = left + 70;
		red = addRenderableWidget(new ChannelSlider(sx, top, 240, 16, "mobcounter.colour.red"));
		green = addRenderableWidget(new ChannelSlider(sx, top + 22, 240, 8, "mobcounter.colour.green"));
		blue = addRenderableWidget(new ChannelSlider(sx, top + 44, 240, 0, "mobcounter.colour.blue"));

		int hexLabelW = this.font.width(Component.translatable("mobcounter.colour.hex")) + 4;
		hexBox = new EditBox(this.font, sx + hexLabelW, top + 67, 80, 18, Component.translatable("mobcounter.colour.hex"));
		hexBox.setMaxLength(7);
		hexBox.setHint(Component.literal("#RRGGBB"));
		hexBox.setValue(MobCounterConfig.formatColor(rgb));
		hexBox.setResponder(value -> {
			if (updating) return;
			Integer parsed = MobCounterConfig.parseColor(value);
			hexValid = parsed != null;
			if (parsed != null) {
				hexBox.setTextColor(0xFFE0E0E0);
				setColour(parsed & 0xFFFFFF, false);
			} else {
				hexBox.setTextColor(0xFFFF5555);
			}
			updateDone();
		});
		addRenderableWidget(hexBox);

		// Palette: real buttons, so they work with Tab/Enter as well as the mouse.
		paletteButtons.clear();
		int perRow = PALETTE.length / 2;
		int paletteX = this.width / 2 - (perRow * (CELL + 2)) / 2;
		int paletteY = top + 98;
		for (int i = 0; i < PALETTE.length; i++) {
			int colour = PALETTE[i];
			Button b = Button.builder(SettingsScreen.swatchText(MobCounterConfig.formatColor(colour)), btn -> setColour(colour, true))
					.bounds(paletteX + (i % perRow) * (CELL + 2), paletteY + (i / perRow) * (CELL + 2), CELL, CELL)
					.tooltip(Tooltip.create(Component.literal(MobCounterConfig.formatColor(colour))))
					.build();
			paletteButtons.add(addRenderableWidget(b));
		}

		// Bottom row; Done is always the right-most button.
		int by = paletteY + 2 * (CELL + 2) + 12;
		if (allowTypeColour) {
			addRenderableWidget(Button.builder(Component.translatable("mobcounter.colour.use_type"), b -> finish(null))
					.tooltip(Tooltip.create(Component.translatable("mobcounter.colour.use_type_tip")))
					.bounds(this.width / 2 - 155, by, 100, 20).build());
			addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose())
					.bounds(this.width / 2 - 50, by, 100, 20).build());
			doneButton = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> finish(MobCounterConfig.formatColor(rgb)))
					.bounds(this.width / 2 + 55, by, 100, 20).build());
		} else {
			addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose())
					.bounds(this.width / 2 - 154, by, Ui.BOTTOM_BUTTON_W, 20).build());
			doneButton = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> finish(MobCounterConfig.formatColor(rgb)))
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

	private void setColour(int newRgb, boolean updateHex) {
		rgb = newRgb & 0xFFFFFF;
		updating = true;
		red.setChannel((rgb >> 16) & 0xFF);
		green.setChannel((rgb >> 8) & 0xFF);
		blue.setChannel(rgb & 0xFF);
		if (updateHex) {
			hexBox.setValue(MobCounterConfig.formatColor(rgb));
			hexBox.setTextColor(0xFFE0E0E0);
			hexValid = true;
			updateDone();
		}
		updating = false;
	}

	private void finish(@Nullable String colour) {
		onDone.accept(colour);
		this.minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		String name = InputConstants.getKey(event).getName();
		if (hexBox.isFocused() && (name.equals("key.keyboard.enter") || name.equals("key.keyboard.keypad.enter"))) {
			if (hexValid) finish(MobCounterConfig.formatColor(rgb));
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, this.title, this.width / 2, 10, Ui.WHITE);

		// Big preview square with a border.
		graphics.fill(previewX - 1, previewY - 1, previewX + 61, previewY + 86, Ui.WHITE);
		graphics.fill(previewX, previewY, previewX + 60, previewY + 85, 0xFF000000 | rgb);

		graphics.text(this.font, Component.translatable("mobcounter.colour.hex"), previewX + 70, previewY + 72, Ui.WHITE, true);

		// White frame around the palette colour that is currently picked.
		for (int i = 0; i < PALETTE.length; i++) {
			if ((PALETTE[i] & 0xFFFFFF) == rgb) {
				Button b = paletteButtons.get(i);
				int x0 = b.getX() - 1, y0 = b.getY() - 1, x1 = b.getX() + b.getWidth() + 1, y1 = b.getY() + b.getHeight() + 1;
				graphics.fill(x0, y0, x1, y0 + 1, Ui.WHITE);
				graphics.fill(x0, y1 - 1, x1, y1, Ui.WHITE);
				graphics.fill(x0, y0, x0 + 1, y1, Ui.WHITE);
				graphics.fill(x1 - 1, y0, x1, y1, Ui.WHITE);
			}
		}
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}

	/** Slider for one colour channel (0-255). */
	private class ChannelSlider extends AbstractSliderButton {
		private final int shift;
		private final String key;

		ChannelSlider(int x, int y, int width, int shift, String key) {
			super(x, y, width, 20, Component.empty(), ((rgb >> shift) & 0xFF) / 255.0);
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
			int newRgb = (rgb & ~(0xFF << shift)) | (channel() << shift);
			setColour(newRgb, true);
		}
	}
}
