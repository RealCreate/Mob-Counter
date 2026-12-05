package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * ESP settings: on/off and style (outline, tracers, boxes), range and line width, which mob types get
 * ESP, and a searchable, scrolling list of every mob where each one can be switched on/off and given its own colour.
 */
public class EspSettingsScreen extends Screen {
	private static final int MAX_WIDTH = 330;
	private static final int ROW_H = 22;
	private static final int LIST_ROW_H = 20;
	private static final int SCROLLBAR_W = 6;

	/** One mob in the list. */
	private record MobEntry(EntityType<?> type, String id, Component name, MobKind kind, @Nullable ItemStack egg) {}

	private static @Nullable List<MobEntry> catalogue;
	private static @Nullable String catalogueLanguage;

	private final @Nullable Screen parent;
	private final List<AbstractWidget> rowWidgets = new ArrayList<>();
	private final List<Button> kindButtons = new ArrayList<>();
	private final List<MobEntry> filtered = new ArrayList<>();
	private final List<MobEntry> shown = new ArrayList<>();
	private String query = "";
	/** Index of the first mob shown in the list. */
	private int scroll = 0;
	private int rowsVisible;
	private int panelW, left, listTop, listBottom;
	private boolean draggingScrollbar;

	public EspSettingsScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.esp.title"));
		this.parent = parent;
	}

	/** Every mob in the game (anything with a spawn egg, plus non-misc creatures like the Wither), sorted by name. */
	private List<MobEntry> catalogue() {
		String language = this.minecraft.options.languageCode;
		if (catalogue == null || !language.equals(catalogueLanguage)) {
			// Before any world is joined, spawn eggs can't be looked up yet: list every non-misc mob with a
			// colour square instead, and build the full list again next time.
			boolean eggsReady = Ui.spawnEgg(EntityTypes.ZOMBIE) != null;
			List<MobEntry> list = new ArrayList<>();
			for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
				Optional<ItemStack> egg = eggsReady ? Ui.spawnEgg(type) : Optional.empty();
				if (egg == null) egg = Optional.empty();
				if (egg.isEmpty() && type.getCategory() == MobCategory.MISC) continue;
				list.add(new MobEntry(type, MobEsp.id(type), type.getDescription(), MobKind.of(type.getCategory()), egg.orElse(null)));
			}
			list.sort(Comparator.comparing(e -> e.name().getString()));
			catalogue = list;
			catalogueLanguage = eggsReady ? language : null;
		}
		return catalogue;
	}

	@Override
	protected void init() {
		MobCounterConfig cfg = MobCounterConfig.get();
		panelW = Math.min(MAX_WIDTH, this.width - 16);
		left = this.width / 2 - panelW / 2;
		int top = 22;
		int w3 = (panelW - 2 * 6) / 3;
		kindButtons.clear();

		// --- Style ---
		addRenderableWidget(CycleButton.onOffBuilder(cfg.espEnabled)
				.create(left, top, w3, 20, Component.translatable("mobcounter.esp.enabled"), (b, v) -> {
					cfg.espEnabled = v;
					MobScanner.forceRescan();
					changed();
				}));
		addRenderableWidget(CycleButton.onOffBuilder(cfg.espOutline)
				.create(left + w3 + 6, top, w3, 20, Component.translatable("mobcounter.esp.outline"), (b, v) -> { cfg.espOutline = v; changed(); }))
				.setTooltip(Tooltip.create(Component.translatable("mobcounter.esp.outline_tip")));
		addRenderableWidget(CycleButton.onOffBuilder(cfg.espTracers)
				.create(left + 2 * (w3 + 6), top, w3, 20, Component.translatable("mobcounter.esp.tracers"), (b, v) -> { cfg.espTracers = v; changed(); }))
				.setTooltip(Tooltip.create(Component.translatable("mobcounter.esp.tracers_tip")));
		addRenderableWidget(CycleButton.onOffBuilder(cfg.espBoxes)
				.create(left, top + ROW_H, w3, 20, Component.translatable("mobcounter.esp.boxes"), (b, v) -> { cfg.espBoxes = v; changed(); }))
				.setTooltip(Tooltip.create(Component.translatable("mobcounter.esp.boxes_tip")));
		Integer[] ranges = Arrays.stream(MobCounterConfig.ESP_RANGES).boxed().toArray(Integer[]::new);
		addRenderableWidget(CycleButton.<Integer>builder(r -> Component.translatable("mobcounter.settings.blocks", r), cfg.espRange)
				.withValues(ranges)
				.create(left + w3 + 6, top + ROW_H, w3, 20, Component.translatable("mobcounter.settings.range"), (b, v) -> {
					cfg.espRange = v;
					MobScanner.forceRescan();
					changed();
				}));
		addRenderableWidget(CycleButton.<Integer>builder(v -> Component.literal(String.valueOf(v)), cfg.espLineWidth)
				.withValues(1, 2, 3)
				.create(left + 2 * (w3 + 6), top + ROW_H, w3, 20, Component.translatable("mobcounter.esp.line_width"), (b, v) -> { cfg.espLineWidth = v; changed(); }))
				.setTooltip(Tooltip.create(Component.translatable("mobcounter.esp.line_width_tip")));

		// --- Mob types ---
		int ky = top + 2 * ROW_H + 2;
		int kw = (panelW - 4 * 4) / 5;
		MobKind[] kinds = MobKind.values();
		for (int i = 0; i < kinds.length; i++) {
			MobKind kind = kinds[i];
			Button b = Button.builder(kindLabel(kind), btn -> {
				cfg.setEspForKind(kind, !cfg.espForKind(kind));
				btn.setMessage(kindLabel(kind));
				MobScanner.forceRescan();
				changed();
				refreshRows(); // the "Type: On/Off" labels below follow the type
			}).bounds(left + i * (kw + 4), ky, kw, 20).build();
			b.setTooltip(Tooltip.create(Component.translatable("mobcounter.esp.kind_tip", kind.label(), kind.description())));
			addRenderableWidget(b);
			kindButtons.add(b);
		}

		// --- Individual mobs ---
		int sy = ky + ROW_H + 4;
		int searchW = Math.min(150, panelW / 2 - 10);
		EditBox search = new EditBox(this.font, left + panelW - searchW, sy, searchW, 16, Component.translatable("mobcounter.esp.search"));
		search.setHint(Component.translatable("mobcounter.esp.search_hint"));
		search.setValue(query);
		search.setResponder(v -> {
			query = v;
			scroll = 0;
			refreshRows();
		});
		addRenderableWidget(search);

		listTop = sy + 20;
		int bottom = this.height - 26;
		rowsVisible = Math.max(2, (bottom - 4 - listTop) / LIST_ROW_H);
		listBottom = listTop + rowsVisible * LIST_ROW_H;

		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
				.bounds(this.width / 2 - Ui.BOTTOM_BUTTON_W / 2, bottom, Ui.BOTTOM_BUTTON_W, 20).build());

		refreshRows();
		this.setInitialFocus(search); // start typing to search straight away
	}

	private void changed() {
		MobCounterConfig.save();
	}

	private Component kindLabel(MobKind kind) {
		boolean on = MobCounterConfig.get().espForKind(kind);
		return Component.literal(on ? "✔ " : "✖ ").append(kind.label())
				.withColor(on ? MobCounterConfig.get().color(kind) & 0xFFFFFF : 0x808080);
	}

	private int maxScroll() {
		return Math.max(0, filtered.size() - rowsVisible);
	}

	/** Rebuilds the widgets for the mobs currently scrolled into view. */
	private void refreshRows() {
		for (AbstractWidget w : rowWidgets) removeWidget(w);
		rowWidgets.clear();
		shown.clear();

		String q = query.trim().toLowerCase(Locale.ROOT);
		filtered.clear();
		for (MobEntry e : catalogue()) {
			if (q.isEmpty() || e.name().getString().toLowerCase(Locale.ROOT).contains(q) || e.id().contains(q)) {
				filtered.add(e);
			}
		}
		scroll = Math.clamp(scroll, 0, maxScroll());

		MobCounterConfig cfg = MobCounterConfig.get();
		int x = left + panelW - SCROLLBAR_W - 4; // right edge of the row buttons
		for (int i = scroll; i < Math.min(filtered.size(), scroll + rowsVisible); i++) {
			MobEntry e = filtered.get(i);
			shown.add(e);
			int y = listTop + (i - scroll) * LIST_ROW_H;

			Button reset = Button.builder(Component.translatable("mobcounter.esp.reset"), b -> {
				cfg.mobs.remove(e.id());
				MobScanner.forceRescan();
				changed();
				refreshRows();
			}).bounds(x - 36, y, 36, 18).tooltip(Tooltip.create(Component.translatable("mobcounter.esp.reset_mob"))).build();
			reset.active = cfg.mob(e.id()) != null;

			Button swatch = Button.builder(SettingsScreen.swatchText(MobCounterConfig.formatColor(cfg.colorFor(e.id(), e.kind()))), b ->
					this.minecraft.gui.setScreen(new ColourPickerScreen(this,
							Component.translatable("mobcounter.colour.title", e.name()),
							MobCounterConfig.formatColor(cfg.colorFor(e.id(), e.kind())), true,
							colour -> {
								cfg.mobForEdit(e.id()).color = colour;
								cfg.cleanMobs();
								changed();
							})))
					.bounds(x - 58, y, 18, 18).tooltip(Tooltip.create(Component.translatable("mobcounter.esp.colour_tip"))).build();

			Button espButton = Button.builder(espLabel(e), b -> {
				MobCounterConfig.MobSetting m = cfg.mobForEdit(e.id());
				// Cycle: follow type -> always on -> always off -> follow type
				m.esp = m.esp == null ? Boolean.TRUE : m.esp ? Boolean.FALSE : null;
				cfg.cleanMobs();
				MobScanner.forceRescan();
				changed();
				refreshRows();
			}).bounds(x - 62 - 84, y, 84, 18).tooltip(Tooltip.create(Component.translatable("mobcounter.esp.mob_tip"))).build();

			boolean alertOn = cfg.alertFor(e.id());
			Button alert = Button.builder(Component.literal("⚠").withColor(alertOn ? 0xFFAA00 : 0x555555), b -> {
				MobCounterConfig.MobSetting m = cfg.mobForEdit(e.id());
				m.alert = alertOn ? null : Boolean.TRUE;
				cfg.cleanMobs();
				MobScanner.forceRescan();
				changed();
				refreshRows();
			}).bounds(x - 62 - 84 - 22, y, 18, 18).tooltip(Tooltip.create(Component.translatable(
					alertOn ? "mobcounter.esp.alert_on_tip" : "mobcounter.esp.alert_off_tip", e.name()))).build();

			for (AbstractWidget w : List.of(alert, espButton, swatch, reset)) {
				addRenderableWidget(w);
				rowWidgets.add(w);
			}
		}
	}

	private Component espLabel(MobEntry e) {
		MobCounterConfig.MobSetting m = MobCounterConfig.get().mob(e.id());
		if (m == null || m.esp == null) {
			boolean on = MobCounterConfig.get().espForKind(e.kind());
			return Component.translatable(on ? "mobcounter.esp.auto_on" : "mobcounter.esp.auto_off").withColor(0xAAAAAA);
		}
		return m.esp
				? Component.translatable("mobcounter.esp.always_on").withColor(0x55FF55)
				: Component.translatable("mobcounter.esp.always_off").withColor(0xFF5555);
	}

	private void scrollTo(int newScroll) {
		int s = Math.clamp(newScroll, 0, maxScroll());
		if (s != scroll) {
			scroll = s;
			refreshRows();
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (mouseY >= listTop && mouseY < listBottom && scrollY != 0) {
			scrollTo(scroll - (int) Math.signum(scrollY) * 2);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	private int scrollbarX() {
		return left + panelW - SCROLLBAR_W;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (Ui.isLeftClick(event) && maxScroll() > 0 && event.x() >= scrollbarX() && event.x() < scrollbarX() + SCROLLBAR_W
				&& event.y() >= listTop && event.y() < listBottom) {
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
		return super.mouseReleased(event);
	}

	private void dragScrollbar(double mouseY) {
		double f = (mouseY - listTop) / (double) (listBottom - listTop);
		scrollTo((int) Math.round(f * filtered.size() - rowsVisible / 2.0));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		MobCounterConfig cfg = MobCounterConfig.get();
		graphics.centeredText(this.font, this.title, this.width / 2, 8, Ui.WHITE);
		graphics.text(this.font, Component.translatable("mobcounter.esp.mobs", filtered.size()), left, listTop - 15, Ui.HEADER, true);

		int nameRight = left + panelW - SCROLLBAR_W - 4 - 168 - 4;
		for (int i = 0; i < shown.size(); i++) {
			MobEntry e = shown.get(i);
			int y = listTop + i * LIST_ROW_H;
			if ((scroll + i) % 2 == 0) graphics.fill(left - 2, y - 1, left + panelW - SCROLLBAR_W - 2, y + LIST_ROW_H - 1, 0x30FFFFFF);
			if (e.egg() != null) {
				graphics.item(e.egg(), left, y + 1);
			} else {
				graphics.fill(left + 3, y + 4, left + 13, y + 14, 0xFF000000 | cfg.colorFor(e.id(), e.kind()));
			}
			// Long (modded) names are cut off with "..." instead of running under the buttons.
			Component name = e.name();
			int room = nameRight - (left + 20);
			if (this.font.width(name) > room) {
				name = Component.literal(this.font.plainSubstrByWidth(name.getString(), room - this.font.width("...")) + "...");
			}
			graphics.text(this.font, name, left + 20, y + 5, 0xFF000000 | cfg.colorFor(e.id(), e.kind()), true);
		}

		// Scrollbar
		if (maxScroll() > 0) {
			int x = scrollbarX();
			graphics.fill(x, listTop, x + SCROLLBAR_W, listBottom, 0x60000000);
			int h = listBottom - listTop;
			int thumbH = Math.max(12, h * rowsVisible / filtered.size());
			int thumbY = listTop + (h - thumbH) * scroll / maxScroll();
			graphics.fill(x, thumbY, x + SCROLLBAR_W, thumbY + thumbH, 0xFFC0C0C0);
		} else if (filtered.isEmpty()) {
			graphics.centeredText(this.font, Component.translatable("mobcounter.esp.no_match"), this.width / 2, listTop + 6, Ui.GRAY);
		}
	}

	@Override
	public void onClose() {
		MobCounterConfig.get().cleanMobs();
		MobCounterConfig.save();
		this.minecraft.gui.setScreen(parent);
	}
}
