package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * ESP settings: on/off and style (outline, tracers, boxes), range and line width, which mob types get
 * ESP, and a searchable list of every mob where each one can be switched on/off and given its own colour.
 */
public class EspSettingsScreen extends Screen {
	private static final int WIDTH = 330;
	private static final int ROW_H = 22;
	private static final int LIST_ROW_H = 20;

	/** One mob in the list. */
	private record MobEntry(EntityType<?> type, String id, Component name, MobKind kind, @Nullable ItemStack egg) {}

	private static @Nullable List<MobEntry> catalogue;

	private final @Nullable Screen parent;
	private final List<AbstractWidget> rowWidgets = new ArrayList<>();
	private final List<MobEntry> filtered = new ArrayList<>();
	private final List<MobEntry> shown = new ArrayList<>();
	private String query = "";
	private int page = 0;
	private int rowsPerPage;
	private int left, listTop;
	private EditBox search;
	private Button prevButton, nextButton;

	public EspSettingsScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.esp.title"));
		this.parent = parent;
	}

	/** Every mob in the game (anything with a spawn egg, plus non-misc creatures like the Wither). */
	private static List<MobEntry> catalogue() {
		if (catalogue == null) {
			List<MobEntry> list = new ArrayList<>();
			for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
				Optional<Holder<Item>> egg = SpawnEggItem.byId(type);
				if (egg.isEmpty() && type.getCategory() == MobCategory.MISC) continue;
				list.add(new MobEntry(type, MobEsp.id(type), type.getDescription(), MobKind.of(type.getCategory()),
						egg.map(ItemStack::new).orElse(null)));
			}
			list.sort(Comparator.comparing(e -> e.name().getString()));
			catalogue = list;
		}
		return catalogue;
	}

	@Override
	protected void init() {
		MobCounterConfig cfg = MobCounterConfig.get();
		left = this.width / 2 - WIDTH / 2;
		int top = 24;
		int w3 = (WIDTH - 2 * 6) / 3;

		// --- Style ---
		addRenderableWidget(CycleButton.onOffBuilder(cfg.espEnabled)
				.create(left, top, w3, 20, Component.translatable("mobcounter.esp.enabled"), (b, v) -> {
					cfg.espEnabled = v;
					MobScanner.forceRescan();
				}));
		addRenderableWidget(CycleButton.onOffBuilder(cfg.espOutline)
				.create(left + w3 + 6, top, w3, 20, Component.translatable("mobcounter.esp.outline"), (b, v) -> cfg.espOutline = v))
				.setTooltip(Tooltip.create(Component.translatable("mobcounter.esp.outline_tip")));
		addRenderableWidget(CycleButton.onOffBuilder(cfg.espTracers)
				.create(left + 2 * (w3 + 6), top, w3, 20, Component.translatable("mobcounter.esp.tracers"), (b, v) -> cfg.espTracers = v))
				.setTooltip(Tooltip.create(Component.translatable("mobcounter.esp.tracers_tip")));
		addRenderableWidget(CycleButton.onOffBuilder(cfg.espBoxes)
				.create(left, top + ROW_H, w3, 20, Component.translatable("mobcounter.esp.boxes"), (b, v) -> cfg.espBoxes = v))
				.setTooltip(Tooltip.create(Component.translatable("mobcounter.esp.boxes_tip")));
		Integer[] ranges = Arrays.stream(MobCounterConfig.ESP_RANGES).boxed().toArray(Integer[]::new);
		addRenderableWidget(CycleButton.<Integer>builder(r -> Component.translatable("mobcounter.settings.blocks", r), cfg.espRange)
				.withValues(ranges)
				.create(left + w3 + 6, top + ROW_H, w3, 20, Component.translatable("mobcounter.settings.range"), (b, v) -> {
					cfg.espRange = v;
					MobScanner.forceRescan();
				}));
		addRenderableWidget(CycleButton.<Integer>builder(v -> Component.literal(String.valueOf(v)), cfg.espLineWidth)
				.withValues(1, 2, 3)
				.create(left + 2 * (w3 + 6), top + ROW_H, w3, 20, Component.translatable("mobcounter.esp.line_width"), (b, v) -> cfg.espLineWidth = v));

		// --- Mob types ---
		int ky = top + 2 * ROW_H + 2;
		int kw = (WIDTH - 4 * 5) / 5;
		MobKind[] kinds = MobKind.values();
		for (int i = 0; i < kinds.length; i++) {
			MobKind kind = kinds[i];
			Button b = Button.builder(kindLabel(kind), btn -> {
				cfg.setEspForKind(kind, !cfg.espForKind(kind));
				btn.setMessage(kindLabel(kind));
				MobScanner.forceRescan();
			}).bounds(left + i * (kw + 5), ky, kw, 20).build();
			b.setTooltip(Tooltip.create(Component.translatable("mobcounter.esp.kind_tip", kind.label())));
			addRenderableWidget(b);
		}

		// --- Individual mobs ---
		int sy = ky + ROW_H + 4;
		search = new EditBox(this.font, left + WIDTH - 150, sy, 150, 16, Component.translatable("mobcounter.esp.search"));
		search.setHint(Component.translatable("mobcounter.esp.search"));
		search.setValue(query);
		search.setResponder(v -> {
			query = v;
			page = 0;
			refreshRows();
		});
		addRenderableWidget(search);

		listTop = sy + 20;
		int bottom = this.height - 24;
		rowsPerPage = Math.max(2, (bottom - 2 - listTop) / LIST_ROW_H);

		prevButton = addRenderableWidget(Button.builder(Component.literal("<"), b -> { page--; refreshRows(); })
				.bounds(left, bottom, 20, 20).build());
		nextButton = addRenderableWidget(Button.builder(Component.literal(">"), b -> { page++; refreshRows(); })
				.bounds(left + 100, bottom, 20, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
				.bounds(left + WIDTH - 150, bottom, 150, 20).build());

		refreshRows();
		this.setInitialFocus(search); // start typing to search straight away
	}

	private Component kindLabel(MobKind kind) {
		boolean on = MobCounterConfig.get().espForKind(kind);
		return Component.literal(on ? "✔ " : "✖ ").append(kind.label())
				.withColor(on ? MobCounterConfig.get().color(kind) & 0xFFFFFF : 0x808080);
	}

	/** Rebuilds the widgets for the mobs on the current page. */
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
		int pages = Math.max(1, (filtered.size() + rowsPerPage - 1) / rowsPerPage);
		page = Math.clamp(page, 0, pages - 1);
		prevButton.active = page > 0;
		nextButton.active = page < pages - 1;

		MobCounterConfig cfg = MobCounterConfig.get();
		int start = page * rowsPerPage;
		for (int i = start; i < Math.min(filtered.size(), start + rowsPerPage); i++) {
			MobEntry e = filtered.get(i);
			shown.add(e);
			int y = listTop + (i - start) * LIST_ROW_H;
			int x = left + WIDTH;

			Button reset = Button.builder(Component.literal("↺"), b -> {
				cfg.mobs.remove(e.id());
				MobScanner.forceRescan();
				refreshRows();
			}).bounds(x - 18, y, 18, 18).tooltip(Tooltip.create(Component.translatable("mobcounter.esp.reset_mob"))).build();
			reset.active = cfg.mob(e.id()) != null;

			Button swatch = Button.builder(SettingsScreen.swatchText(MobCounterConfig.formatColor(cfg.colorFor(e.id(), e.kind()))), b ->
					this.minecraft.gui.setScreen(new ColourPickerScreen(this,
							Component.translatable("mobcounter.colour.title", e.name()),
							MobCounterConfig.formatColor(cfg.colorFor(e.id(), e.kind())), true,
							colour -> {
								cfg.mobForEdit(e.id()).color = colour;
								cfg.cleanMobs();
							})))
					.bounds(x - 40, y, 18, 18).tooltip(Tooltip.create(Component.translatable("mobcounter.esp.colour_tip"))).build();

			Button espButton = Button.builder(espLabel(e), b -> {
				MobCounterConfig.MobSetting m = cfg.mobForEdit(e.id());
				// Cycle: follow type -> always on -> always off -> follow type
				m.esp = m.esp == null ? Boolean.TRUE : m.esp ? Boolean.FALSE : null;
				cfg.cleanMobs();
				MobScanner.forceRescan();
				refreshRows();
			}).bounds(x - 44 - 92, y, 92, 18).tooltip(Tooltip.create(Component.translatable("mobcounter.esp.mob_tip"))).build();

			for (AbstractWidget w : List.of(espButton, swatch, reset)) {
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

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		MobCounterConfig cfg = MobCounterConfig.get();
		graphics.centeredText(this.font, this.title, this.width / 2, 10, 0xFFFFFFFF);
		graphics.text(this.font, Component.translatable("mobcounter.esp.mobs", filtered.size()), left, listTop - 16, 0xFFFFFFFF, true);

		for (int i = 0; i < shown.size(); i++) {
			MobEntry e = shown.get(i);
			int y = listTop + i * LIST_ROW_H;
			if (i % 2 == 0) graphics.fill(left - 2, y - 1, left + WIDTH + 2, y + LIST_ROW_H - 1, 0x30FFFFFF);
			if (e.egg() != null) {
				graphics.item(e.egg(), left, y + 1);
			} else {
				graphics.fill(left + 3, y + 4, left + 13, y + 14, 0xFF000000 | cfg.colorFor(e.id(), e.kind()));
			}
			graphics.text(this.font, e.name(), left + 20, y + 5, 0xFF000000 | cfg.colorFor(e.id(), e.kind()), true);
		}

		int pages = Math.max(1, (filtered.size() + rowsPerPage - 1) / rowsPerPage);
		graphics.centeredText(this.font, Component.translatable("mobcounter.esp.page", page + 1, pages), left + 60, this.height - 20, 0xFFFFFFFF);
	}

	@Override
	public void onClose() {
		MobCounterConfig.get().cleanMobs();
		MobCounterConfig.save();
		this.minecraft.gui.setScreen(parent);
	}
}
