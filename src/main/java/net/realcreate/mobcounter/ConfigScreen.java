package net.realcreate.mobcounter;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * All of Mob Counter's settings on one screen, laid out like Tweakeroo's: the title, a row of tabs (All first), a
 * search box, and one scrolling list with the name on the left and the control, key and RESET next to it.
 * What is in the list comes from {@link Settings}.
 */
public class ConfigScreen extends ModScreen {
	/** The tabs. {@link #ALL} shows everything, {@link #HOTKEYS} everything that has a key. */
	public enum Tab {
		ALL, GENERAL, MOBS, ESP, CHESTS, INFO, VISUALS, XRAY, INVENTORY, UTILITIES, HOTKEYS;

		Component label() {
			return Component.translatable("mobcounter.tab." + name().toLowerCase(Locale.ROOT));
		}
	}

	private static final int ROW_H = 22, WIDGET_H = 20, TAB_H = 18;
	private static final int GAP = 2, SCROLLBAR_W = 6;
	private static final int MAX_CONTROL_W = 260;

	/** Number settings shown as a slider instead of a text box, by id. */
	static final Set<String> SLIDERS = new HashSet<>();
	/** The tab and place in the list are remembered until the game closes. */
	private static Tab tab = Tab.ALL;
	private static int scroll;

	private final @Nullable Screen parent;
	private final KeyBinder keys = new KeyBinder();
	private final Map<Tab, Button> tabButtons = new java.util.EnumMap<>(Tab.class);
	private final List<Setting> filtered = new ArrayList<>();
	private final List<Row> rows = new ArrayList<>();
	private final List<MobScanner.Group> previewGroups = new ArrayList<>();
	private String query = "";
	private int left, searchY, listTop, rowsVisible, labelW, controlX, controlW, resetW;
	private boolean draggingScrollbar;

	public ConfigScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.config.title", version()));
		this.parent = parent;
	}

	/** Opens on a tab. */
	public ConfigScreen(@Nullable Screen parent, Tab startTab) {
		this(parent, startTab, "");
	}

	/** Opens on a tab with something typed in the search box. */
	public ConfigScreen(@Nullable Screen parent, Tab startTab, String query) {
		this(parent);
		tab = startTab;
		scroll = 0;
		this.query = query;
	}

	private static String version() {
		return FabricLoader.getInstance().getModContainer(MobCounterClient.MOD_ID)
				.map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("?");
	}

	/** One setting in view: its widgets, and what to keep up to date in them. */
	final class Row {
		private final Setting setting;
		private final int y;
		private final List<AbstractWidget> widgets = new ArrayList<>();
		private final List<AbstractWidget> controls = new ArrayList<>();
		private final List<Runnable> updates = new ArrayList<>();
		private final Map<AbstractWidget, Runnable> rightClicks = new IdentityHashMap<>();

		private Row(Setting setting, int y) {
			this.setting = setting;
			this.y = y;
		}

		ConfigScreen screen() {
			return ConfigScreen.this;
		}

		/** Adds a widget of the setting's control (greyed out when the setting can't be used). */
		<T extends AbstractWidget> T add(T widget) {
			addRenderableWidget(widget);
			widgets.add(widget);
			controls.add(widget);
			Component tip = setting.tip();
			if (tip != null) widget.setTooltip(Tooltip.create(tip));
			return widget;
		}

		Button button(int x, int y, int w, int h, Runnable onPress) {
			return add(Button.builder(Component.empty(), b -> onPress.run()).bounds(x, y, w, h).build());
		}

		/** {@code value} gives the value in use now. */
		EditBox textBox(int x, int y, int w, int h, Supplier<String> value, int maxLength) {
			EditBox box = new ValueBox(font, x + 1, y + 1, w - 2, h - 2, setting.name(), value);
			box.setMaxLength(maxLength);
			box.setValue(value.get());
			return add(box);
		}

		/** Runs before every frame, to show the current value. */
		void eachFrame(Runnable update) {
			updates.add(update);
			update.run();
		}

		void onRightClick(AbstractWidget widget, Runnable action) {
			rightClicks.put(widget, action);
		}

		/** Makes the widgets again. */
		void rebuild() {
			refreshRows();
		}

		private void build() {
			KeyMapping key = setting.key();
			int x = controlX, w = controlW;
			if (key != null) {
				if (setting.hasControl()) {
					int valueW = Math.max(38, w * 28 / 100);
					setting.build(this, x, y, valueW, WIDGET_H);
					x += valueW + GAP;
					w -= valueW + GAP;
				}
				widgets.add(addRenderableWidget(keys.button(x, y, w - WIDGET_H - GAP, WIDGET_H, key, null)));
				Button order = addRenderableWidget(Button.builder(Component.empty(), b -> {
					KeyCombos.toggleOrdered(key);
					refreshRows();
				}).bounds(x + w - WIDGET_H, y, WIDGET_H, WIDGET_H).build());
				widgets.add(order);
				rightClicks.put(order, () -> {
					if (isOrdered(key)) KeyCombos.toggleOrdered(key);
					refreshRows();
				});
				order.setTooltip(Tooltip.create(orderTip(key)));
				eachFrame(() -> {
					order.active = KeyCombos.comboFor(key) != null;
					order.setMessage(Component.literal(isOrdered(key) ? "→" : "+"));
				});
			} else {
				setting.build(this, x, y, w, WIDGET_H);
			}
			if (setting.canReset()) {
				Button reset = addRenderableWidget(Button.builder(Component.translatable("mobcounter.config.reset"), b -> {
					setting.reset();
					refreshRows();
				}).bounds(controlX + controlW + GAP, y, resetW, WIDGET_H).build());
				widgets.add(reset);
				eachFrame(() -> reset.active = !setting.isDefault());
			}
			eachFrame(() -> {
				boolean usable = setting.usable();
				for (AbstractWidget c : controls) c.active = usable;
			});
		}
	}

	private static boolean isOrdered(KeyMapping key) {
		MobCounterConfig.KeyCombo combo = KeyCombos.comboFor(key);
		return combo != null && combo.ordered;
	}

	private static Component orderTip(KeyMapping key) {
		MobCounterConfig.KeyCombo combo = KeyCombos.comboFor(key);
		return Component.translatable("mobcounter.config.key_options").append("\n").append(Component.translatable(
				combo == null ? "mobcounter.config.key_options.single" : combo.ordered ? "mobcounter.keys.ordered" : "mobcounter.keys.any_order"));
	}

	// ---------------------------------------------------------------- layout

	@Override
	protected void init() {
		tabButtons.clear();
		previewGroups.clear();
		previewGroups.addAll(Ui.previewGroups());
		left = this.width < 400 ? 6 : 12;

		// Not in Tweakeroo's screen, but in every other screen of this mod: a way out for the mouse, and help with keys.
		int doneW = 50;
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(this.width - left - doneW, 3, doneW, 16).build());
		addRenderableWidget(KeyBinder.helpButton(this, this.width - left - doneW - 18, 3, 16));

		int x = left, y = 22;
		for (Tab t : Tab.values()) {
			int w = this.font.width(t.label()) + 10;
			if (x + w > this.width - left) {
				x = left;
				y += TAB_H + GAP;
			}
			Button b = addRenderableWidget(Button.builder(t.label(), btn -> setTab(t)).bounds(x, y, w, TAB_H).build());
			b.active = t != tab;
			tabButtons.put(t, b);
			x += w + GAP;
		}

		searchY = y + TAB_H + 4;
		EditBox search = new EditBox(this.font, left + 16, searchY, Math.min(200, this.width - 2 * left - 16), 16,
				Component.translatable("mobcounter.config.search"));
		search.setHint(Component.translatable("mobcounter.config.search"));
		search.setMaxLength(50);
		search.setValue(query);
		search.setResponder(v -> {
			query = v;
			scroll = 0;
			refreshRows();
		});
		addRenderableWidget(search);

		listTop = searchY + 22;
		rowsVisible = Math.max(1, (this.height - 4 - listTop) / ROW_H);
		refreshRows();
		setInitialFocus(search); // start typing to search straight away
	}

	private void setTab(Tab t) {
		tab = t;
		scroll = 0;
		tabButtons.forEach((other, b) -> b.active = other != t);
		refreshRows();
	}

	private static boolean inTab(Setting s) {
		return tab == Tab.ALL || s.tab == tab || (tab == Tab.HOTKEYS && s.key() != null);
	}

	private boolean matches(Setting s) {
		String text = (s.name().getString() + " " + s.tab.label().getString()).toLowerCase(Locale.ROOT);
		Component tip = s.tip();
		if (tip != null) text += " " + tip.getString().toLowerCase(Locale.ROOT);
		for (String word : query.toLowerCase(Locale.ROOT).trim().split("\\s+")) {
			if (!text.contains(word)) return false;
		}
		return true;
	}

	private int maxScroll() {
		return Math.max(0, filtered.size() - rowsVisible);
	}

	/** Works out which settings are in view and makes their widgets. */
	private void refreshRows() {
		for (Row r : rows) for (AbstractWidget w : r.widgets) removeWidget(w);
		rows.clear();
		keys.clear();

		filtered.clear();
		int widest = 0;
		for (Setting s : Settings.all()) {
			if (!s.shown() || !inTab(s)) continue;
			// As wide as the longest name in the tab, so nothing moves sideways while searching.
			widest = Math.max(widest, this.font.width(s.name()));
			if (matches(s)) filtered.add(s);
		}
		int room = this.width - 2 * left;
		resetW = this.font.width(Component.translatable("mobcounter.config.reset")) + 10;
		labelW = Math.min(widest + 12, room * 2 / 5);
		controlX = left + labelW;
		controlW = Math.min(MAX_CONTROL_W, room - labelW - GAP - resetW - 4 - SCROLLBAR_W);

		scroll = Math.clamp(scroll, 0, maxScroll());
		for (int i = scroll; i < Math.min(filtered.size(), scroll + rowsVisible); i++) {
			Row row = new Row(filtered.get(i), listTop + (i - scroll) * ROW_H);
			rows.add(row);
			row.build();
		}
		keys.refresh();
	}

	/** After switching profile almost any setting may be different: start the scanners afresh. */
	void afterProfileChange() {
		MobScanner.clear();
		SpawnSpots.clear();
		GameCompat.setScreen(this);
	}

	// ---------------------------------------------------------------- input

	private void scrollTo(int to) {
		int s = Math.clamp(to, 0, maxScroll());
		if (s == scroll) return;
		scroll = s;
		refreshRows();
	}

	private int scrollbarX() {
		return controlX + controlW + GAP + resetW + 4;
	}

	private void dragScrollbar(double mouseY) {
		double f = (mouseY - listTop) / (rowsVisible * ROW_H);
		scrollTo((int) Math.round(f * filtered.size() - rowsVisible / 2.0));
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (!keys.isListening() && scrollY != 0) scrollTo(scroll - (int) Math.signum(scrollY) * 2);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		return keys.keyPressed(event) || super.keyPressed(event);
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		boolean was = keys.isListening();
		if (keys.keyReleased(event)) {
			if (was && !keys.isListening()) refreshRows();
			return true;
		}
		return super.keyReleased(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (keys.mouseClicked(event)) {
			if (!keys.isListening()) refreshRows();
			return true;
		}
		if (Ui.isRightClick(event)) {
			for (Row r : rows) {
				for (var e : r.rightClicks.entrySet()) {
					if (e.getKey().active && e.getKey().isMouseOver(event.x(), event.y())) {
						e.getValue().run();
						return true;
					}
				}
			}
		}
		if (Ui.isLeftClick(event) && maxScroll() > 0 && event.x() >= scrollbarX() && event.x() < scrollbarX() + SCROLLBAR_W
				&& event.y() >= listTop && event.y() < listTop + rowsVisible * ROW_H) {
			draggingScrollbar = true;
			dragScrollbar(event.y());
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (draggingScrollbar) {
			dragScrollbar(event.y());
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		draggingScrollbar = false;
		boolean was = keys.isListening();
		if (keys.mouseReleased(event)) {
			if (was && !keys.isListening()) refreshRows();
			return true;
		}
		return super.mouseReleased(event);
	}

	// ---------------------------------------------------------------- drawing

	@Override
	protected void drawScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		for (Row r : rows) r.updates.forEach(Runnable::run);
		super.drawScreen(graphics, mouseX, mouseY, partialTick);

		int titleRoom = this.width - 2 * left - 50 - 18 - 6;
		graphics.text(this.font, Ui.fit(this.font, keys.isListening() ? keys.listeningTitle() : this.title, titleRoom), left, 7,
				keys.isListening() ? 0xFFFFFF55 : Ui.WHITE, true);
		Ui.sprite(graphics, Identifier.withDefaultNamespace("icon/search"), left, searchY + 2, 12, 12, 1f);

		Row hovered = null;
		for (Row r : rows) {
			boolean over = mouseY >= r.y && mouseY < r.y + ROW_H && mouseX >= left && mouseX < scrollbarX() - 2;
			if (over) hovered = r;
			graphics.text(this.font, Ui.fit(this.font, r.setting.name(), labelW - 6), left, r.y + 6, over ? 0xFFFFFFA0 : Ui.WHITE, true);
		}
		if (filtered.isEmpty()) {
			graphics.text(this.font, Component.translatable("mobcounter.config.no_match"), left, listTop + 6, Ui.GRAY, true);
		}
		drawScrollbar(graphics);
		if (tab == Tab.MOBS) drawPreview(graphics, partialTick);
		if (hovered != null && hovered.setting.id.equals("info_size")) InfoPanel.drawPreview(graphics, this.font, partialTick);

		if (hovered != null && mouseX < controlX - 4) {
			List<Component> lines = new ArrayList<>();
			lines.add(hovered.setting.name().copy().withColor(Ui.HEADER & 0xFFFFFF));
			Component tip = hovered.setting.tip();
			if (tip != null) lines.addAll(Ui.wrap(this.font, tip.getString(), 200));
			graphics.setComponentTooltipForNextFrame(this.font, lines, mouseX, mouseY);
		}
	}

	private void drawScrollbar(GuiGraphicsExtractor graphics) {
		if (maxScroll() <= 0) return;
		int x = scrollbarX(), h = rowsVisible * ROW_H;
		int thumbH = Math.max(12, h * rowsVisible / filtered.size());
		int thumbY = listTop + (h - thumbH) * scroll / maxScroll();
		graphics.fill(x, listTop, x + SCROLLBAR_W, listTop + h, 0x60000000);
		graphics.fill(x, thumbY, x + SCROLLBAR_W, thumbY + thumbH, 0xFFC0C0C0);
	}

	/** A live preview of the counter in the empty space beside the Mobs list, when the window is wide enough. */
	private void drawPreview(GuiGraphicsExtractor graphics, float partialTick) {
		List<MobScanner.Group> groups = Ui.rowsOrPreview(previewGroups);
		if (groups.size() > 6) groups = groups.subList(0, 6);
		MobListHud.Layout l = MobListHud.layout(this.font, this.width, this.height, groups, Ui.total(groups));
		int from = scrollbarX() + SCROLLBAR_W + 8;
		int room = this.width - left - from;
		if (room < l.width()) return;
		graphics.centeredText(this.font, Component.translatable("mobcounter.settings.preview"), from + room / 2, listTop, Ui.HEADER);
		MobListHud.draw(graphics, this.font, l.at(from + (room - l.width()) / 2, listTop + 14), partialTick);
	}

	@Override
	public void onClose() {
		MobCounterConfig.save();
		this.minecraft.options.save();
		GameCompat.setScreen(parent);
	}
}
