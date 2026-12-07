package net.realcreate.mobcounter;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * A settings screen made of headings and rows of buttons, laid out by itself: one column when it fits,
 * otherwise two columns (split at a heading), with smaller rows on small windows. Subclasses only list
 * their rows in {@link #build()}. Used by the Visuals, X-ray and Utilities screens.
 */
abstract class RowsScreen extends Screen {
	private static final int HEADER_H = 14;

	protected final @Nullable Screen parent;
	protected final KeyBinder keys = new KeyBinder();
	private final List<Item> items = new ArrayList<>();
	private final List<Label> labels = new ArrayList<>();
	/** Whether the next widget can be clicked (see {@link #onlyIf}). */
	private boolean nextActive = true;

	/** Makes one widget at the place the layout gives it. */
	protected interface Maker {
		AbstractWidget make(int x, int y, int w, int h);
	}

	/** A heading (text, maybe with a "?" key help button) or a widget row. */
	private record Item(@Nullable Component header, boolean keyHelp, @Nullable Maker maker) {}

	private record Label(Component text, int x, int y) {}

	protected RowsScreen(@Nullable Screen parent, Component title) {
		super(title);
		this.parent = parent;
	}

	/** List the rows with {@link #header}, {@link #onOff}, {@link #key}, {@link #button} and {@link #widget}. */
	protected abstract void build();

	protected void header(String key) {
		items.add(new Item(Component.translatable(key), false, null));
	}

	/** A heading for a group of keys, with the "?" button that explains keys. */
	protected void keysHeader() {
		items.add(new Item(Component.translatable("mobcounter.settings.keybinds"), true, null));
	}

	protected void widget(Maker maker) {
		boolean active = nextActive;
		nextActive = true;
		items.add(new Item(null, false, active ? maker : (x, y, w, h) -> {
			AbstractWidget widget = maker.make(x, y, w, h);
			widget.active = false;
			return widget;
		}));
	}

	/**
	 * The next widget can only be clicked if {@code active} (greyed out otherwise), e.g. "Throw again" only when
	 * Autofish is on. The setting it depends on should use {@link #onOffParent} so the screen updates.
	 */
	protected void onlyIf(boolean active) {
		nextActive = active;
	}

	/** An On/Off button; its tooltip is the translation of {@code key + ".tip"} if there is one. */
	protected void onOff(String key, boolean value, Consumer<Boolean> setter) {
		onOff(key, value, setter, false);
	}

	/** An On/Off button that other rows depend on: the screen is laid out again when it changes. */
	protected void onOffParent(String key, boolean value, Consumer<Boolean> setter) {
		onOff(key, value, setter, true);
	}

	private void onOff(String key, boolean value, Consumer<Boolean> setter, boolean rebuild) {
		widget((x, y, w, h) -> CycleButton.onOffBuilder(value)
				.withTooltip(v -> tip(key))
				.create(x, y, w, h, Component.translatable(key), (b, v) -> {
					setter.accept(v);
					MobCounterConfig.save();
					if (rebuild) this.minecraft.execute(this::rebuild);
				}));
	}

	protected void key(KeyMapping key, String label) {
		widget((x, y, w, h) -> keys.button(x, y, w, h, key, label));
	}

	protected void button(String key, Runnable action) {
		widget((x, y, w, h) -> Button.builder(Component.translatable(key), b -> action.run())
				.tooltip(tip(key)).bounds(x, y, w, h).build());
	}

	protected static @Nullable Tooltip tip(String key) {
		String tipKey = key + ".tip";
		return Language.getInstance().has(tipKey) ? Tooltip.create(Component.translatable(tipKey)) : null;
	}

	/** Builds the screen again (after a setting that changes which rows there are). */
	protected void rebuild() {
		clearWidgets();
		init();
	}

	@Override
	protected void init() {
		items.clear();
		labels.clear();
		keys.clear();
		nextActive = true;
		build();

		int widgets = (int) items.stream().filter(i -> i.maker() != null).count();
		int headers = items.size() - widgets;
		int avail = this.height - 24 - 30;
		// One column if it fits with rows of at least 18 pixels; else two columns.
		boolean twoCols = widgets * 18 + headers * HEADER_H > avail && this.width >= 300;
		int split = items.size();
		if (twoCols) split = splitIndex();
		int leftCount = countWidgets(0, split), rightCount = countWidgets(split, items.size());
		int leftHeaders = split - leftCount, rightHeaders = items.size() - split - rightCount;
		int maxWidgets = Math.max(leftCount, rightCount);
		int maxHeaders = Math.max(leftHeaders, rightHeaders);
		int rowH = Math.clamp((avail - maxHeaders * HEADER_H) / Math.max(1, maxWidgets), 14, 24);
		int bh = Math.min(20, rowH - 2);
		int colW, leftX, rightX;
		if (twoCols) {
			int gap = this.width >= 400 ? 16 : 8;
			colW = Math.min(180, (this.width - 16 - gap) / 2);
			leftX = this.width / 2 - colW - gap / 2;
			rightX = this.width / 2 + gap / 2;
		} else {
			colW = Math.min(260, this.width - 16);
			leftX = rightX = this.width / 2 - colW / 2;
		}
		int contentH = maxWidgets * rowH + maxHeaders * HEADER_H;
		int top = Math.max(22, (this.height - contentH - 30) / 2 + 6);
		int bottom = place(0, split, leftX, top, colW, rowH, bh);
		if (twoCols) bottom = Math.max(bottom, place(split, items.size(), rightX, top, colW, rowH, bh));
		keys.refresh();

		int doneY = Math.min(bottom + 4, this.height - bh - 2);
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(this.width / 2 - Ui.BOTTOM_BUTTON_W / 2, doneY, Ui.BOTTOM_BUTTON_W, bh).build());
	}

	private int countWidgets(int from, int to) {
		int n = 0;
		for (int i = from; i < to; i++) if (items.get(i).maker() != null) n++;
		return n;
	}

	/** The heading closest to the middle of the list (by height), so both columns are about as tall. */
	private int splitIndex() {
		int total = 0;
		for (Item i : items) total += i.maker() != null ? 20 : HEADER_H;
		int best = items.size(), bestDiff = Integer.MAX_VALUE, run = 0;
		for (int idx = 0; idx < items.size(); idx++) {
			Item i = items.get(idx);
			if (i.maker() == null && idx > 0) {
				int diff = Math.abs(total - 2 * run);
				if (diff < bestDiff) {
					bestDiff = diff;
					best = idx;
				}
			}
			run += i.maker() != null ? 20 : HEADER_H;
		}
		return best;
	}

	/** Places items [from, to) in a column; returns the y below the last one. */
	private int place(int from, int to, int x, int y, int w, int rowH, int bh) {
		for (int idx = from; idx < to; idx++) {
			Item item = items.get(idx);
			if (item.maker() == null) {
				if (idx > from) y += 2;
				labels.add(new Label(item.header(), x, y));
				if (item.keyHelp()) {
					addRenderableWidget(KeyBinder.helpButton(this, x + this.font.width(item.header()) + 6, y - 3, 12));
				}
				y += HEADER_H;
			} else {
				addRenderableWidget(item.maker().make(x, y, w, bh));
				y += rowH;
			}
		}
		return y;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		return keys.keyPressed(event) || super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		return keys.mouseClicked(event) || super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		return keys.keyReleased(event) || super.keyReleased(event);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		return keys.mouseReleased(event) || super.mouseReleased(event);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		if (keys.isListening()) {
			graphics.centeredText(this.font, keys.listeningTitle(), this.width / 2, 8, 0xFFFFFF55);
		} else {
			graphics.centeredText(this.font, this.title, this.width / 2, 8, Ui.WHITE);
		}
		for (Label l : labels) graphics.text(this.font, l.text(), l.x(), l.y(), Ui.HEADER, true);
	}

	@Override
	public void onClose() {
		MobCounterConfig.save();
		this.minecraft.options.save();
		this.minecraft.gui.setScreen(parent);
	}
}
