package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Colour picker: a preview, red/green/blue sliders, a hex box and a palette of preset colours.
 * Calls {@code onDone} with "#RRGGBB" when you press Done, or with null for "Use type colour".
 */
public class ColourPickerScreen extends Screen {
	/** Preset palette: the 16 Minecraft text colours plus some extra bright and soft colours. */
	private static final int[] PALETTE = {
			0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5555FF, 0xFF55FF, 0xFFFFFF,
			0xAA0000, 0xAA5500, 0xAAAA00, 0x00AA00, 0x00AAAA, 0x0000AA, 0xAA00AA, 0xAAAAAA,
			0xFF8080, 0xFFC080, 0xFFFFA0, 0xA0FFA0, 0xA0E0FF, 0xA0A0FF, 0xFFA0FF, 0x555555,
			0xFF0066, 0xFF6600, 0xCCFF00, 0x00FF99, 0x0099FF, 0x6600FF, 0xFF00CC, 0x000000};

	private final @Nullable Screen parent;
	private final Consumer<@Nullable String> onDone;
	private final boolean allowTypeColour;
	private int rgb;
	private ChannelSlider red, green, blue;
	private EditBox hexBox;
	private boolean updating;
	private int previewX, previewY;
	private int paletteX, paletteY;
	private static final int CELL = 14;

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
		int top = Math.max(30, this.height / 2 - 95);

		previewX = left;
		previewY = top;

		int sx = left + 70;
		red = addRenderableWidget(new ChannelSlider(sx, top, 240, 16, "mobcounter.colour.red"));
		green = addRenderableWidget(new ChannelSlider(sx, top + 22, 240, 8, "mobcounter.colour.green"));
		blue = addRenderableWidget(new ChannelSlider(sx, top + 44, 240, 0, "mobcounter.colour.blue"));

		hexBox = new EditBox(this.font, sx, top + 67, 80, 18, Component.translatable("mobcounter.colour.hex"));
		hexBox.setMaxLength(7);
		hexBox.setValue(MobCounterConfig.formatColor(rgb));
		hexBox.setResponder(value -> {
			if (updating) return;
			Integer parsed = MobCounterConfig.parseColor(value);
			if (parsed != null) {
				hexBox.setTextColor(0xFFE0E0E0);
				setColour(parsed & 0xFFFFFF, false);
			} else {
				hexBox.setTextColor(0xFFFF5555);
			}
		});
		addRenderableWidget(hexBox);

		paletteX = this.width / 2 - (PALETTE.length / 2 * (CELL + 2)) / 2;
		paletteY = top + 98;

		int by = paletteY + 2 * (CELL + 2) + 12;
		if (allowTypeColour) {
			addRenderableWidget(Button.builder(Component.translatable("mobcounter.colour.use_type"), b -> finish(null))
					.bounds(this.width / 2 - 155, by, 100, 20).build());
			addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose())
					.bounds(this.width / 2 - 50, by, 100, 20).build());
			addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> finish(MobCounterConfig.formatColor(rgb)))
					.bounds(this.width / 2 + 55, by, 100, 20).build());
		} else {
			addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose())
					.bounds(this.width / 2 - 154, by, 150, 20).build());
			addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> finish(MobCounterConfig.formatColor(rgb)))
					.bounds(this.width / 2 + 4, by, 150, 20).build());
		}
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
		}
		updating = false;
	}

	private void finish(@Nullable String colour) {
		onDone.accept(colour);
		this.minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
		int perRow = PALETTE.length / 2;
		for (int i = 0; i < PALETTE.length; i++) {
			int x = paletteX + (i % perRow) * (CELL + 2);
			int y = paletteY + (i / perRow) * (CELL + 2);
			if (event.x() >= x && event.x() < x + CELL && event.y() >= y && event.y() < y + CELL) {
				setColour(PALETTE[i], true);
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);

		// Big preview square with a border.
		graphics.fill(previewX - 1, previewY - 1, previewX + 61, previewY + 86, 0xFFFFFFFF);
		graphics.fill(previewX, previewY, previewX + 60, previewY + 85, 0xFF000000 | rgb);

		int perRow = PALETTE.length / 2;
		for (int i = 0; i < PALETTE.length; i++) {
			int x = paletteX + (i % perRow) * (CELL + 2);
			int y = paletteY + (i / perRow) * (CELL + 2);
			boolean hovered = mouseX >= x && mouseX < x + CELL && mouseY >= y && mouseY < y + CELL;
			boolean selected = (PALETTE[i] & 0xFFFFFF) == rgb;
			graphics.fill(x - 1, y - 1, x + CELL + 1, y + CELL + 1, selected ? 0xFFFFFFFF : hovered ? 0xFFAAAAAA : 0xFF303030);
			graphics.fill(x, y, x + CELL, y + CELL, 0xFF000000 | PALETTE[i]);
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
