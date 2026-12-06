package net.realcreate.mobcounter;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Chest tracker screen, with tabs down the left side (like the Chest Tracker mod):
 * <ul>
 * <li>Items: every item in all the remembered containers of this dimension, as a grid of icons with the total
 * count. Type to filter it; click an item (or press Enter for the first one) to highlight the containers that
 * hold it (boxes, a tracer line, Xaero waypoints).</li>
 * <li>Containers: the remembered containers, nearest first (filtered by the search too).</li>
 * <li>Settings: tracking on/off, how long highlights last, where the tracer points, the highlight colour,
 * Xaero waypoints, the key, forget all.</li>
 * </ul>
 * The grid and list scroll with the mouse wheel, by dragging the scrollbar, or by holding the mouse button on
 * the items and moving the mouse up or down (a click without moving still picks the item).
 */
public class ChestSearchScreen extends Screen {
	static final int TAB_ITEMS = 0, TAB_CONTAINERS = 1, TAB_SETTINGS = 2;
	private static final int SCROLLBAR_W = 5;
	/** How far (in GUI pixels) the mouse must move while held on the items before it scrolls instead of clicking. */
	private static final int DRAG_START = 4;
	private static final int TAB_SIZE = 22;
	private static final int ROW_H = 20;
	private static final int CELL = 18;
	private static final int MAX_W = 460;
	private static String lastQuery = "";
	private static int tab = TAB_ITEMS;
	/** Show the containers of every dimension (the whole database), not only the one you are in. */
	private static boolean allDimensions = false;

	private final @Nullable Screen parent;
	private final KeyBinder keys = new KeyBinder();
	private @Nullable EditBox search;
	/** The whole panel, and the part right of the tabs. */
	private int left, panelW, contentLeft, contentW, listTop, listBottom, scroll;
	private List<ChestTracker.ItemHit> hits = List.of();
	private List<ChestTracker.Record> containers = List.of();
	private int remembered;
	private long totalItems;
	/** Mouse dragging: nothing, the scrollbar handle, or the items themselves. */
	private enum Drag { NONE, BAR, CONTENT }
	private Drag drag = Drag.NONE;
	private double dragStartY, barGrab;
	private int dragStartScroll, pressedIndex = -1;
	private boolean dragMoved;

	public ChestSearchScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.chests.title"));
		this.parent = parent;
	}

	/**
	 * For searching (the chest key): the last used tab, but never Settings, so you can type right away
	 * even after the settings menu opened the Settings tab.
	 */
	static ChestSearchScreen forSearching(@Nullable Screen parent) {
		return new ChestSearchScreen(parent, tab == TAB_SETTINGS ? TAB_ITEMS : tab);
	}

	/** Opens on a tab ({@link #TAB_SETTINGS} from the main menu). */
	public ChestSearchScreen(@Nullable Screen parent, int startTab) {
		this(parent);
		tab = Math.clamp(startTab, TAB_ITEMS, TAB_SETTINGS);
	}

	@Override
	protected void init() {
		keys.clear();
		search = null;
		panelW = Math.min(MAX_W, this.width - 16);
		left = this.width / 2 - panelW / 2;
		contentLeft = left + TAB_SIZE + 6;
		contentW = panelW - (contentLeft - left);
		int bh = 20;
		int bottom = this.height - bh - 4;
		listTop = 62;
		listBottom = bottom - 14;

		if (tab != TAB_SETTINGS) {
			search = new EditBox(this.font, contentLeft, 30, contentW - 64 - 50, 18, Component.translatable("mobcounter.chests.search"));
			search.setHint(Component.translatable("mobcounter.chests.search_hint"));
			search.setMaxLength(50);
			search.setValue(lastQuery);
			search.setResponder(v -> {
				lastQuery = v;
				scroll = 0;
				refresh();
			});
			addRenderableWidget(search);
			addRenderableWidget(Button.builder(scopeLabel(), b -> {
						allDimensions = !allDimensions;
						b.setMessage(scopeLabel());
						scroll = 0;
						refresh();
					}).tooltip(Tooltip.create(Component.translatable("mobcounter.chests.scope.tip")))
					.bounds(contentLeft + contentW - 60 - 50, 29, 46, 20).build());
			Button clear = addRenderableWidget(Button.builder(Component.translatable("mobcounter.chests.clear"), b -> {
						ChestHighlights.clear();
						b.active = false;
					}).tooltip(Tooltip.create(Component.translatable("mobcounter.chests.clear.tip")))
					.bounds(contentLeft + contentW - 60, 29, 60, 20).build());
			clear.active = !ChestHighlights.entries().isEmpty();
			setInitialFocus(search);
		} else {
			initSettings();
		}
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(contentLeft + contentW - Ui.BOTTOM_BUTTON_W, bottom, Ui.BOTTOM_BUTTON_W, bh).build());
		keys.refresh();
		refresh();
	}

	/** The Settings tab: one column of buttons. */
	private void initSettings() {
		MobCounterConfig cfg = MobCounterConfig.get();
		int w = Math.min(260, contentW);
		int x = contentLeft + (contentW - w) / 2;
		int y = 36;
		int bh = 20, gap = Math.clamp((listBottom + 14 - 36) / 7, 21, 24);
		addRenderableWidget(CycleButton.onOffBuilder(cfg.chestTracker)
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.chests.tracking.tip")))
				.create(x, y, w, bh, Component.translatable("mobcounter.chests.tracking"), (b, v) -> {
					cfg.chestTracker = v;
					MobCounterConfig.save();
				}));
		y += gap;
		HighlightSlider slider = addRenderableWidget(new HighlightSlider(x, y, w, bh));
		slider.setTooltip(Tooltip.create(Component.translatable("mobcounter.chests.highlight.tip")));
		y += gap;
		CycleButton<Integer> xaero = addRenderableWidget(CycleButton.<Integer>builder(
						v -> Component.translatable("mobcounter.chests.xaero." + v), cfg.chestXaero)
				.withValues(MobCounterConfig.XAERO_OFF, MobCounterConfig.XAERO_FOUND, MobCounterConfig.XAERO_ALL)
				.withTooltip(v -> Tooltip.create(Component.translatable(XaeroBridge.PRESENT
						? "mobcounter.chests.xaero.tip" : "mobcounter.chests.xaero.missing")))
				.create(x, y, w, bh, Component.translatable("mobcounter.chests.xaero"), (b, v) -> {
					cfg.chestXaero = v;
					MobCounterConfig.save();
					XaeroBridge.showFound(ChestHighlights.entries());
				}));
		xaero.active = XaeroBridge.PRESENT;
		y += gap;
		// Where the tracer line points, and the colour of everything that marks found containers.
		int tracerW = (w - 4) * 3 / 5;
		addRenderableWidget(CycleButton.<Integer>builder(
						v -> Component.translatable("mobcounter.chests.tracer." + v), cfg.chestTracerTarget)
				.withValues(MobCounterConfig.TRACER_NEAREST, MobCounterConfig.TRACER_FURTHEST,
						MobCounterConfig.TRACER_MOST, MobCounterConfig.TRACER_FEWEST)
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.chests.tracer.tip")))
				.create(x, y, tracerW, bh, Component.translatable("mobcounter.chests.tracer"), (b, v) -> {
					cfg.chestTracerTarget = v;
					MobCounterConfig.save();
					ChestHighlights.refreshTracer(this.minecraft);
				}));
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.chests.colour")
								.append(" ").append(SettingsScreen.swatchText(cfg.chestHighlightColor)),
						b -> this.minecraft.gui.setScreen(new ColourPickerScreen(this,
								Component.translatable("mobcounter.colour.title", Component.translatable("mobcounter.chests.colour")),
								cfg.chestHighlightColor, Component.translatable("mobcounter.colour.default"),
								Component.translatable("mobcounter.colour.default_tip"), colour -> {
									cfg.chestHighlightColor = colour != null ? colour : MobCounterConfig.DEFAULT_HIGHLIGHT_COLOR;
									MobCounterConfig.save();
									ChestHighlights.refreshTracer(this.minecraft);
								})))
				.tooltip(Tooltip.create(Component.translatable("mobcounter.chests.colour.tip")))
				.bounds(x + tracerW + 4, y, w - tracerW - 4, bh).build());
		y += gap;
		addRenderableWidget(keys.button(x, y, w - bh - 4, bh, MobCounterClient.chestKey, "mobcounter.chests.key"));
		addRenderableWidget(KeyBinder.helpButton(this, x + w - bh, y, bh));
		y += gap;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.chests.forget"), b -> confirmForget())
				.tooltip(Tooltip.create(Component.translatable("mobcounter.chests.forget.tip")))
				.bounds(x, y, w, bh).build());
		y += gap;
		// Lists saved by older versions under a server address (see ChestTracker.adoptLegacy).
		int old = this.minecraft.level != null && ChestTracker.worldKey(this.minecraft).startsWith(ChestTracker.WORLD_PREFIX)
				? ChestTracker.legacyCount(this.minecraft.level) : 0;
		if (old > 0) {
			int half = (w - 4) / 2;
			addRenderableWidget(Button.builder(Component.translatable("mobcounter.chests.import", old), b -> {
						int added = ChestTracker.adoptLegacy(this.minecraft.level, true);
						b.active = false;
						b.setMessage(Component.translatable("mobcounter.chests.import.done", added));
					}).tooltip(Tooltip.create(Component.translatable("mobcounter.chests.import.tip")))
					.bounds(x, y, half, bh).build());
			addRenderableWidget(Button.builder(Component.translatable("mobcounter.chests.folder"),
							b -> Ui.openFolder(ChestTracker.folder()))
					.tooltip(Tooltip.create(Component.translatable("mobcounter.chests.folder.tip")))
					.bounds(x + half + 4, y, w - half - 4, bh).build());
		} else {
			addRenderableWidget(Button.builder(Component.translatable("mobcounter.chests.folder"),
							b -> Ui.openFolder(ChestTracker.folder()))
					.tooltip(Tooltip.create(Component.translatable("mobcounter.chests.folder.tip")))
					.bounds(x, y, w, bh).build());
		}
	}

	private static Component scopeLabel() {
		return Component.translatable(allDimensions ? "mobcounter.chests.scope.all" : "mobcounter.chests.scope.here");
	}

	private boolean here(ChestTracker.Record r) {
		return this.minecraft.level != null && r.dim().equals(ChestTracker.dimId(this.minecraft.level));
	}

	private String query() {
		return search == null ? "" : search.getValue();
	}

	private void refresh() {
		if (this.minecraft.level == null || this.minecraft.player == null) {
			hits = List.of();
			containers = List.of();
			return;
		}
		var records = allDimensions ? ChestTracker.allRecords() : ChestTracker.records(this.minecraft.level);
		remembered = records.size();
		hits = ChestTracker.search(this.minecraft, query(), allDimensions);
		totalItems = 0;
		for (ChestTracker.ItemHit h : hits) totalItems += h.total();
		Vec3 me = this.minecraft.player.position();
		String q = query().trim().toLowerCase(Locale.ROOT);
		List<ChestTracker.Record> list = new ArrayList<>();
		if (q.isEmpty()) {
			list.addAll(records);
		} else {
			// Containers whose name matches, or that hold a matching item.
			java.util.Set<ChestTracker.Record> holding = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
			for (ChestTracker.ItemHit h : hits) holding.addAll(h.chests());
			for (ChestTracker.Record r : records) {
				if (holding.contains(r) || r.title().toLowerCase(Locale.ROOT).contains(q)) list.add(r);
			}
		}
		String dim = ChestTracker.dimId(this.minecraft.level);
		list.sort(Comparator.<ChestTracker.Record>comparingInt(r -> r.dim().equals(dim) ? 0 : 1)
				.thenComparing(ChestTracker.Record::dim)
				.thenComparingDouble(r -> r.center().distanceToSqr(me)));
		containers = list;
	}

	// ---------------------------------------------------------------- tabs

	private static ItemStack tabIcon(int t) {
		return new ItemStack(switch (t) {
			case TAB_ITEMS -> Items.CHEST;
			case TAB_CONTAINERS -> Items.BARREL;
			default -> Items.COMPARATOR;
		});
	}

	private static Component tabName(int t) {
		return Component.translatable(switch (t) {
			case TAB_ITEMS -> "mobcounter.chests.tab.items";
			case TAB_CONTAINERS -> "mobcounter.chests.tab.containers";
			default -> "mobcounter.chests.tab.settings";
		});
	}

	private int tabY(int t) {
		return 30 + t * (TAB_SIZE + 2);
	}

	private int tabAt(double x, double y) {
		if (x < left || x >= left + TAB_SIZE) return -1;
		for (int t = 0; t < 3; t++) {
			if (y >= tabY(t) && y < tabY(t) + TAB_SIZE) return t;
		}
		return -1;
	}

	private void setTab(int t) {
		if (t == tab) return;
		tab = t;
		scroll = 0;
		rebuildWidgets();
	}

	// ---------------------------------------------------------------- grid and list geometry

	private int columns() {
		return Math.max(1, (contentW - 6) / CELL);
	}

	private int gridLeft() {
		return contentLeft + (contentW - columns() * CELL) / 2;
	}

	private int visibleLines() {
		return Math.max(1, (listBottom - listTop) / (tab == TAB_ITEMS ? CELL : ROW_H));
	}

	/** Grid rows (items tab) or list rows (containers tab). */
	private int lineCount() {
		if (tab == TAB_ITEMS) return (hits.size() + columns() - 1) / columns();
		if (tab == TAB_CONTAINERS) return containers.size();
		return 0;
	}

	private int maxScroll() {
		return Math.max(0, lineCount() - visibleLines());
	}

	/** Index of the item (items tab) or container (containers tab) under the mouse, or -1. */
	private int indexAt(double x, double y) {
		if (y < listTop || y >= listTop + visibleLines() * (tab == TAB_ITEMS ? CELL : ROW_H)) return -1;
		if (tab == TAB_ITEMS) {
			int gx = gridLeft();
			if (x < gx || x >= gx + columns() * CELL) return -1;
			int i = (scroll + (int) ((y - listTop) / CELL)) * columns() + (int) ((x - gx) / CELL);
			return i < hits.size() ? i : -1;
		}
		if (tab == TAB_CONTAINERS) {
			if (x < contentLeft || x > contentLeft + contentW) return -1;
			int i = scroll + (int) ((y - listTop) / ROW_H);
			return i < containers.size() ? i : -1;
		}
		return -1;
	}

	// ---------------------------------------------------------------- picking

	/** Highlights every container holding this item and closes the screen so you can go there. */
	private void pickItem(ChestTracker.ItemHit hit) {
		List<ChestHighlights.Entry> entries = new ArrayList<>();
		String name = hit.item().getHoverName().getString();
		ChestTracker.Record elsewhere = null;
		int elsewhereCount = 0;
		for (ChestTracker.Record r : hit.chests()) {
			if (!here(r)) {
				// Only containers in this dimension can be shown in the world; say where the others are.
				if (elsewhere == null) elsewhere = r;
				elsewhereCount++;
				continue;
			}
			int n = r.count(hit.item());
			entries.add(new ChestHighlights.Entry(r, (n > 0 ? n + "× " : "") + name));
		}
		ChestHighlights.show(this.minecraft, entries, hit.item());
		this.minecraft.gui.setScreen(null);
		if (elsewhere != null && this.minecraft.player != null) {
			this.minecraft.player.sendOverlayMessage(entries.isEmpty()
					? Component.translatable("mobcounter.chests.only_in", hit.item().getHoverName(),
							ChestTracker.dimName(elsewhere.dim()), posText(elsewhere))
					: Component.translatable("mobcounter.chests.also_in", elsewhereCount));
		}
	}

	private void pickContainer(ChestTracker.Record r) {
		this.minecraft.gui.setScreen(null);
		if (!here(r)) {
			if (this.minecraft.player != null) {
				this.minecraft.player.sendOverlayMessage(Component.translatable("mobcounter.chests.container_in",
						r.displayTitle(), ChestTracker.dimName(r.dim()), posText(r)));
			}
			return;
		}
		ChestHighlights.show(this.minecraft, List.of(new ChestHighlights.Entry(r, r.displayTitle())));
	}

	private static String posText(ChestTracker.Record r) {
		return r.pos().getX() + " " + r.pos().getY() + " " + r.pos().getZ();
	}

	/** Search and pick the first item (used by the game test, like typing and pressing Enter). */
	void searchAndPick(String query) {
		if (search == null) setTab(TAB_ITEMS);
		if (search != null) search.setValue(query);
		else {
			lastQuery = query;
			refresh();
		}
		if (!hits.isEmpty()) pickItem(hits.getFirst());
	}

	/** Shows every dimension or only this one (game test). */
	void showAllDimensions(boolean all) {
		allDimensions = all;
		rebuildWidgets();
	}

	/** Switches tab (used by the game test for screenshots). */
	void showTab(int t) {
		setTab(Math.clamp(t, 0, 2));
	}

	/** Types into the search box (game test). */
	void searchFor(String query) {
		if (search != null) search.setValue(query);
		lastQuery = query;
		refresh();
	}

	/** Top-left corner of the first grid cell's item (game test, to hover over it). */
	int[] firstCell() {
		return new int[]{gridLeft() + 1, listTop + 1};
	}

	/** Back to the first tab and an empty search (game test). */
	static void resetForTest() {
		lastQuery = "";
		tab = TAB_ITEMS;
		allDimensions = false;
	}

	private void confirmForget() {
		this.minecraft.gui.setScreen(new ConfirmScreen(yes -> {
			if (yes) ChestTracker.forgetAll();
			this.minecraft.gui.setScreen(this);
		}, Component.translatable("mobcounter.chests.forget.title"), Component.translatable("mobcounter.chests.forget.message")));
	}

	// ---------------------------------------------------------------- input

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (keys.keyPressed(event)) return true;
		if (event.isConfirmation() && search != null && search.isFocused()) {
			if (tab == TAB_ITEMS && !hits.isEmpty()) {
				pickItem(hits.getFirst());
				return true;
			}
			if (tab == TAB_CONTAINERS && !containers.isEmpty()) {
				pickContainer(containers.getFirst());
				return true;
			}
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		return keys.keyReleased(event) || super.keyReleased(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (keys.mouseClicked(event)) return true;
		if (Ui.isLeftClick(event)) {
			int t = tabAt(event.x(), event.y());
			if (t >= 0) {
				setTab(t);
				return true;
			}
			if (onScrollbar(event.x(), event.y())) {
				// Grab the handle where it was clicked; a click above or below it jumps there first.
				int barY = barY(), barH = barH();
				if (event.y() < barY || event.y() >= barY + barH) {
					barGrab = barH / 2.0;
					dragBar(event.y());
				} else {
					barGrab = event.y() - barY;
				}
				drag = Drag.BAR;
				return true;
			}
			if (inList(event.x(), event.y())) {
				// Picking happens on release, so holding and moving the mouse can scroll instead.
				drag = Drag.CONTENT;
				dragStartY = event.y();
				dragStartScroll = scroll;
				dragMoved = false;
				pressedIndex = indexAt(event.x(), event.y());
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (drag == Drag.BAR) {
			dragBar(event.y());
			return true;
		}
		if (drag == Drag.CONTENT) {
			double moved = event.y() - dragStartY;
			if (Math.abs(moved) >= DRAG_START) dragMoved = true;
			// Like a touch screen: move the mouse up to see what is further down.
			if (dragMoved) scroll = Math.clamp(dragStartScroll - (int) Math.round(moved / lineHeight()), 0, maxScroll());
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (keys.mouseReleased(event)) return true;
		Drag was = drag;
		drag = Drag.NONE;
		if (was == Drag.CONTENT && !dragMoved && pressedIndex >= 0 && indexAt(event.x(), event.y()) == pressedIndex) {
			if (tab == TAB_ITEMS && pressedIndex < hits.size()) pickItem(hits.get(pressedIndex));
			else if (tab == TAB_CONTAINERS && pressedIndex < containers.size()) pickContainer(containers.get(pressedIndex));
			return true;
		}
		if (was != Drag.NONE) return true;
		return super.mouseReleased(event);
	}

	private int lineHeight() {
		return tab == TAB_ITEMS ? CELL : ROW_H;
	}

	/** The list or grid area (where holding the mouse and moving it scrolls). */
	private boolean inList(double x, double y) {
		if (tab == TAB_SETTINGS) return false;
		int h = visibleLines() * lineHeight();
		if (y < listTop || y >= listTop + h) return false;
		if (tab == TAB_ITEMS) return x >= gridLeft() && x < gridLeft() + columns() * CELL;
		return x >= contentLeft && x <= contentLeft + contentW;
	}

	private int scrollbarX() {
		return tab == TAB_ITEMS ? gridLeft() + columns() * CELL + 5 : contentLeft + contentW + 4;
	}

	private boolean onScrollbar(double x, double y) {
		if (tab == TAB_SETTINGS || maxScroll() <= 0) return false;
		int bx = scrollbarX();
		return x >= bx - 2 && x < bx + SCROLLBAR_W + 3 && y >= listTop && y < listTop + visibleLines() * lineHeight();
	}

	private int barH() {
		int h = visibleLines() * lineHeight();
		return Math.max(10, h * visibleLines() / Math.max(1, lineCount()));
	}

	private int barY() {
		int h = visibleLines() * lineHeight();
		return listTop + (maxScroll() <= 0 ? 0 : (h - barH()) * scroll / maxScroll());
	}

	private void dragBar(double mouseY) {
		int track = visibleLines() * lineHeight() - barH();
		if (track <= 0) return;
		double f = (mouseY - barGrab - listTop) / track;
		scroll = Math.clamp((int) Math.round(f * maxScroll()), 0, maxScroll());
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) return true;
		scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
		return true;
	}

	// ---------------------------------------------------------------- drawing

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, keys.isListening() ? keys.listeningTitle() : this.title,
				this.width / 2, 6, keys.isListening() ? 0xFFFFFF55 : Ui.WHITE);
		Component sub = !MobCounterConfig.get().chestTracker
				? Component.translatable("mobcounter.chests.off").withStyle(ChatFormatting.RED)
				: Component.translatable(allDimensions ? "mobcounter.chests.summary_all" : "mobcounter.chests.summary", remembered);
		graphics.centeredText(this.font, sub, this.width / 2, 18, Ui.GRAY);

		drawTabs(graphics, mouseX, mouseY);
		scroll = Math.clamp(scroll, 0, maxScroll());
		Vec3 me = this.minecraft.player != null ? this.minecraft.player.position() : Vec3.ZERO;
		if (tab == TAB_ITEMS) drawGrid(graphics, mouseX, mouseY, me);
		else if (tab == TAB_CONTAINERS) drawList(graphics, mouseX, mouseY, me);
	}

	private void drawTabs(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int hovered = tabAt(mouseX, mouseY);
		for (int t = 0; t < 3; t++) {
			int y = tabY(t);
			boolean on = t == tab;
			graphics.fill(left, y, left + TAB_SIZE, y + TAB_SIZE, on ? 0xC0303030 : t == hovered ? 0xA0262626 : 0x90141414);
			graphics.outline(left, y, TAB_SIZE, TAB_SIZE, on ? 0xFFA0A0A0 : 0xFF3A3A3A);
			// The selected tab joins the content area.
			if (on) graphics.fill(left + TAB_SIZE - 1, y + 1, left + TAB_SIZE + 3, y + TAB_SIZE - 1, 0xC0303030);
			if (Ui.itemsReady()) {
				graphics.item(tabIcon(t), left + (TAB_SIZE - 16) / 2, y + (TAB_SIZE - 16) / 2);
			} else {
				// On the title screen (from Mod Menu) items can't be made yet: a letter instead.
				graphics.centeredText(this.font, tabName(t).getString().substring(0, 1), left + TAB_SIZE / 2, y + 7, Ui.WHITE);
			}
		}
		if (hovered >= 0) graphics.setTooltipForNextFrame(this.font, tabName(hovered), mouseX, mouseY);
	}

	/** Message for an empty grid or list, or null if there is something to show. */
	private @Nullable Component emptyMessage(boolean empty) {
		if (!empty) return null;
		if (!query().isBlank()) return Component.translatable("mobcounter.chests.no_match");
		if (remembered == 0 && !allDimensions && !ChestTracker.allRecords().isEmpty()) return Component.translatable("mobcounter.chests.none_here");
		return Component.translatable(remembered == 0 ? "mobcounter.chests.none" : "mobcounter.chests.none_here");
	}

	private void drawEmpty(GuiGraphicsExtractor graphics, Component message) {
		int y = listTop + 8;
		for (var line : this.font.split(message, contentW - 20)) {
			graphics.centeredText(this.font, line, contentLeft + contentW / 2, y, Ui.GRAY);
			y += this.font.lineHeight + 2;
		}
	}

	private void drawGrid(GuiGraphicsExtractor graphics, int mouseX, int mouseY, Vec3 me) {
		Component empty = emptyMessage(hits.isEmpty());
		if (empty != null) {
			drawEmpty(graphics, empty);
			return;
		}
		int cols = columns();
		int gx = gridLeft();
		int rows = visibleLines();
		int shownRows = Math.min(rows, lineCount() - scroll);
		// Dark panel with a slot per item.
		graphics.fill(gx - 3, listTop - 3, gx + cols * CELL + 3, listTop + rows * CELL + 3, 0xB0101010);
		graphics.outline(gx - 3, listTop - 3, cols * CELL + 6, rows * CELL + 6, 0xFF383838);
		int hovered = drag == Drag.NONE ? indexAt(mouseX, mouseY) : -1;
		for (int r = 0; r < rows; r++) {
			for (int c = 0; c < cols; c++) {
				int x = gx + c * CELL, y = listTop + r * CELL;
				int i = (scroll + r) * cols + c;
				graphics.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, i == hovered ? 0x60FFFFFF : 0x30FFFFFF);
			}
		}
		for (int r = 0; r < shownRows; r++) {
			for (int c = 0; c < cols; c++) {
				int i = (scroll + r) * cols + c;
				if (i >= hits.size()) break;
				int x = gx + c * CELL + 1, y = listTop + r * CELL + 1;
				ChestTracker.ItemHit hit = hits.get(i);
				graphics.item(hit.item(), x, y);
				Ui.itemCount(graphics, this.font, Ui.shortCount(hit.total()), x, y, Ui.WHITE);
			}
		}
		drawScrollbar(graphics, mouseX, mouseY);
		Component footer = Component.translatable("mobcounter.chests.overview", hits.size(), Ui.shortCount(totalItems), remembered);
		graphics.text(this.font, footer, gx - 2, listTop + rows * CELL + 5, Ui.GRAY, true);
		if (hovered >= 0) graphics.setComponentTooltipForNextFrame(this.font, itemTooltip(hits.get(hovered), me), mouseX, mouseY);
	}

	private void drawScrollbar(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (maxScroll() <= 0) return;
		int x = scrollbarX();
		int h = visibleLines() * lineHeight();
		int barH = barH(), barY = barY();
		boolean hot = drag == Drag.BAR || onScrollbar(mouseX, mouseY);
		graphics.fill(x, listTop, x + SCROLLBAR_W, listTop + h, 0x40FFFFFF);
		graphics.fill(x, barY, x + SCROLLBAR_W, barY + barH, hot ? 0xFFE0E0E0 : 0xFFA0A0A0);
	}

	private void drawList(GuiGraphicsExtractor graphics, int mouseX, int mouseY, Vec3 me) {
		Component empty = emptyMessage(containers.isEmpty());
		if (empty != null) {
			drawEmpty(graphics, empty);
			return;
		}
		graphics.text(this.font, Component.translatable("mobcounter.chests.nearest"), contentLeft, listTop - 10, Ui.HEADER, true);
		int hovered = drag == Drag.NONE ? indexAt(mouseX, mouseY) : -1;
		int end = Math.min(containers.size(), scroll + visibleLines());
		for (int i = scroll; i < end; i++) {
			int y = listTop + (i - scroll) * ROW_H;
			if (i == hovered) graphics.fill(contentLeft - 2, y, contentLeft + contentW + 2, y + ROW_H - 1, 0x40FFFFFF);
			else if (i % 2 == 0) graphics.fill(contentLeft - 2, y, contentLeft + contentW + 2, y + ROW_H - 1, 0x20FFFFFF);
			drawRecord(graphics, containers.get(i), y, me);
		}
		drawScrollbar(graphics, mouseX, mouseY);
		if (hovered >= 0) graphics.setComponentTooltipForNextFrame(this.font, containerTooltip(containers.get(hovered)), mouseX, mouseY);
	}

	private void drawRecord(GuiGraphicsExtractor graphics, ChestTracker.Record r, int y, Vec3 me) {
		graphics.item(r.icon(), contentLeft, y + 1);
		double d = Math.sqrt(r.center().distanceToSqr(me));
		Component right = here(r)
				? Component.translatable("mobcounter.chests.record", r.merged().size(), Math.round(d), ChestTracker.ago(r.updated()))
				: Component.translatable("mobcounter.chests.record_other", r.merged().size(), ChestTracker.dimName(r.dim()), ChestTracker.ago(r.updated()));
		int rightX = contentLeft + contentW - this.font.width(right);
		graphics.text(this.font, right, rightX, y + 6, Ui.GRAY, true);
		// Name and position on the left, shortened with "..." so a long name never runs into the right part.
		String pos = posText(r);
		int room = rightX - 8 - (contentLeft + 20);
		Component left = Component.literal(r.displayTitle()).append(Component.literal("  " + pos).withStyle(ChatFormatting.DARK_GRAY));
		if (this.font.width(left) > room) {
			String title = r.displayTitle();
			int titleRoom = room - this.font.width("...  " + pos);
			left = titleRoom > 20
					? Component.literal(this.font.plainSubstrByWidth(title, titleRoom) + "...").append(Component.literal("  " + pos).withStyle(ChatFormatting.DARK_GRAY))
					: Component.literal(this.font.plainSubstrByWidth(title, Math.max(0, room - this.font.width("..."))) + "...");
		}
		graphics.text(this.font, left, contentLeft + 20, y + 6, Ui.WHITE, true);
	}

	private List<Component> itemTooltip(ChestTracker.ItemHit hit, Vec3 me) {
		List<Component> lines = new ArrayList<>();
		lines.add(hit.item().getHoverName().copy().withStyle(ChatFormatting.WHITE));
		lines.add(Component.translatable("mobcounter.chests.total", String.format(Locale.ROOT, "%,d", hit.total())).withStyle(ChatFormatting.GRAY));
		// Where it is: this dimension (with the distance), then each other dimension.
		java.util.Map<String, Integer> perDim = new java.util.LinkedHashMap<>();
		List<ChestTracker.Record> hereList = new ArrayList<>();
		for (ChestTracker.Record r : hit.chests()) {
			if (here(r)) hereList.add(r);
			else perDim.merge(r.dim(), 1, Integer::sum);
		}
		if (!hereList.isEmpty()) {
			double d = Math.sqrt(hereList.getFirst().center().distanceToSqr(me));
			lines.add(Component.translatable(hereList.size() == 1 ? "mobcounter.chests.in_one" : "mobcounter.chests.in_many",
					hereList.size(), Math.round(d)).withStyle(ChatFormatting.GRAY));
		}
		perDim.forEach((dim, n) -> lines.add(Component.translatable("mobcounter.chests.in_dim", ChestTracker.dimName(dim), n)
				.withStyle(ChatFormatting.DARK_AQUA)));
		if (hit.insideShulker()) lines.add(Component.translatable("mobcounter.chests.in_shulker").withStyle(ChatFormatting.LIGHT_PURPLE));
		lines.add(Component.translatable("mobcounter.chests.click").withStyle(ChatFormatting.GREEN));
		return lines;
	}

	private List<Component> containerTooltip(ChestTracker.Record r) {
		List<Component> lines = new ArrayList<>();
		lines.add(Component.literal(r.displayTitle()).withStyle(ChatFormatting.WHITE));
		if (!here(r)) lines.add(ChestTracker.dimName(r.dim()).copy().append(" · " + posText(r)).withStyle(ChatFormatting.DARK_AQUA));
		List<ItemStack> items = r.merged();
		if (items.isEmpty()) lines.add(Component.translatable("mobcounter.chests.empty").withStyle(ChatFormatting.GRAY));
		for (int i = 0; i < Math.min(10, items.size()); i++) {
			ItemStack s = items.get(i);
			lines.add(Component.literal(s.getCount() + "× ").append(s.getHoverName()).withStyle(ChatFormatting.GRAY));
		}
		if (items.size() > 10) lines.add(Component.literal("+" + (items.size() - 10) + "...").withStyle(ChatFormatting.GRAY));
		lines.add(Component.translatable("mobcounter.chests.click").withStyle(ChatFormatting.GREEN));
		return lines;
	}

	@Override
	public void onClose() {
		this.minecraft.options.save();
		this.minecraft.gui.setScreen(parent);
	}
}
