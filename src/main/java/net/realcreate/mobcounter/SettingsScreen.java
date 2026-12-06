package net.realcreate.mobcounter;

import net.minecraft.client.KeyMapping;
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
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The Mob Counter settings: display switches on the left, colours per mob type on the right, then one row of
 * buttons to the other screens (move, ESP, more features), the keybinds, and Reset/Done. Two columns that shrink to fit small windows, and a live preview of the counter when there is room beside them.
 */
public class SettingsScreen extends Screen {
	private static final int MAX_COL_W = 160;
	private static final int HEADER_H = 14;

	private final @Nullable Screen parent;
	private final List<Label> labels = new ArrayList<>();
	private final KeyBinder keys = new KeyBinder();
	private final List<MobScanner.Group> previewGroups = new ArrayList<>();
	/** Row spacing, widget height and column width, picked to fit the window. */
	private int rowH = 22;
	private int bh = 20;
	private int colW = MAX_COL_W;
	private int left, right, top;

	private record Label(Component text, int x, int y, int color) {}

	public SettingsScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.settings.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		labels.clear();
		keys.clear();
		previewGroups.clear();
		previewGroups.addAll(Ui.previewGroups());
		MobCounterConfig cfg = MobCounterConfig.get();

		int gap = this.width >= 360 ? 20 : 8;
		colW = Math.min(MAX_COL_W, (this.width - 16 - gap) / 2);
		left = this.width / 2 - colW - gap / 2;
		right = this.width / 2 + gap / 2;
		// Title, 2 headers, 7 rows, the row of sub-screen buttons, 2 keybind rows and the bottom row: shrink rows to fit short windows.
		rowH = Math.clamp((this.height - 60) / 11, 16, 22);
		bh = rowH - 2;
		top = Math.max(22, (this.height - (56 + 11 * rowH)) / 2 + 18);

		// --- Left column: the on/off switches for the counter ---
		int y = top;
		labels.add(new Label(Component.translatable("mobcounter.settings.display"), left, y, Ui.HEADER));
		y += HEADER_H;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.enabled)
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.settings.counter.tip",
						KeyCombos.describe(MobCounterClient.toggleKey))))
				.create(left, y, colW, bh, Component.translatable("mobcounter.settings.counter"), (b, v) -> {
					cfg.enabled = v;
					MobScanner.clear();
					changed();
				}));
		y += rowH;
		Integer[] ranges = Arrays.stream(MobCounterConfig.RANGES).boxed().toArray(Integer[]::new);
		addRenderableWidget(CycleButton.<Integer>builder(r -> Component.translatable("mobcounter.settings.blocks", r), cfg.range)
				.withValues(ranges)
				.create(left, y, colW, bh, Component.translatable("mobcounter.settings.range"), (b, v) -> {
					cfg.range = v;
					MobScanner.forceRescan();
					changed();
				}));
		y += rowH;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.showHeads)
				.create(left, y, colW, bh, Component.translatable("mobcounter.settings.heads"), (b, v) -> { cfg.showHeads = v; changed(); }));
		y += rowH;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.showNames)
				.create(left, y, colW, bh, Component.translatable("mobcounter.settings.names"), (b, v) -> { cfg.showNames = v; changed(); }));
		y += rowH;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.showBackground)
				.create(left, y, colW, bh, Component.translatable("mobcounter.settings.background"), (b, v) -> { cfg.showBackground = v; changed(); }));
		y += rowH;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.splitBabies)
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.settings.babies.tip")))
				.create(left, y, colW, bh, Component.translatable("mobcounter.settings.babies"), (b, v) -> {
					cfg.splitBabies = v;
					previewGroups.clear();
					previewGroups.addAll(Ui.previewGroups());
					MobScanner.forceRescan();
					changed();
				}));
		y += rowH;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.renderEntities)
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.settings.entities.tip",
						KeyCombos.describe(MobCounterClient.entitiesKey))))
				.create(left, y, colW, bh, Component.translatable("mobcounter.settings.entities"), (b, v) -> {
					cfg.renderEntities = v;
					changed();
				}));
		y += rowH;

		// --- Right column: colours ---
		int cy = top;
		labels.add(new Label(Component.translatable("mobcounter.settings.colours"), right, cy, Ui.HEADER));
		cy += HEADER_H;
		for (MobKind kind : MobKind.values()) {
			addColourRow(right, cy, kind.label(), kind.description(), () -> cfg.colorString(kind), v -> cfg.setColorString(kind, v));
			cy += rowH;
		}
		addColourRow(right, cy, Component.translatable("mobcounter.settings.title_colour"),
				Component.translatable("mobcounter.settings.title_colour.tip"), () -> cfg.titleColor, v -> cfg.titleColor = v);
		y = Math.max(y, cy + rowH) + 4;

		// --- One row of buttons that open other screens, across both columns ---
		int fullW = 2 * colW + gap;
		int third = (fullW - 8) / 3;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.settings.move"),
				b -> this.minecraft.gui.setScreen(new HudPositionScreen(this))).bounds(left, y, third, bh).build());
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.settings.esp",
						cfg.espEnabled ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF),
				b -> this.minecraft.gui.setScreen(new EspSettingsScreen(this))).bounds(left + third + 4, y, third, bh).build());
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.settings.features"),
				b -> this.minecraft.gui.setScreen(new FeaturesScreen(this, false))).bounds(left + fullW - third, y, third, bh)
				.tooltip(Tooltip.create(Component.translatable("mobcounter.settings.features.tip"))).build());
		y += rowH + 2;

		// --- Keybinds, across both columns ---
		labels.add(new Label(Component.translatable("mobcounter.settings.keybinds"), left, y, Ui.HEADER));
		addRenderableWidget(KeyBinder.helpButton(this, left + this.font.width(Component.translatable("mobcounter.settings.keybinds")) + 6, y - 3, 12));
		y += HEADER_H;
		addRenderableWidget(keys.button(left, y, colW, bh, MobCounterClient.toggleKey, "mobcounter.settings.key_toggle"));
		addRenderableWidget(keys.button(right, y, colW, bh, MobCounterClient.espKey, "mobcounter.settings.key_esp"));
		y += rowH;
		addRenderableWidget(keys.button(left, y, colW, bh, MobCounterClient.settingsKey, "mobcounter.settings.key_settings"));
		addRenderableWidget(keys.button(right, y, colW, bh, MobCounterClient.entitiesKey, "mobcounter.settings.key_entities"));
		keys.refresh();
		y += rowH + 4;

		// --- Bottom row: Reset, Done (Done is always the right-most button at the bottom) ---
		int bw = colW; // line up with the columns above
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.settings.reset"), b -> confirmReset())
				.tooltip(Tooltip.create(Component.translatable("mobcounter.settings.reset_tip")))
				.bounds(this.width / 2 - gap / 2 - bw, y, bw, bh).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
				.bounds(this.width / 2 + gap / 2, y, bw, bh).build());
	}

	private void changed() {
		MobCounterConfig.save();
	}

	/** Asks before resetting; nothing changes if the player says no. */
	private void confirmReset() {
		this.minecraft.gui.setScreen(new ConfirmScreen(yes -> {
			if (yes) {
				MobCounterConfig.get().resetDisplay();
				for (KeyMapping key : keys.keys()) key.setKey(key.getDefaultKey());
				KeyMapping.resetMapping();
				this.minecraft.options.save();
				MobScanner.forceRescan();
				changed();
			}
			this.minecraft.gui.setScreen(this);
		}, Component.translatable("mobcounter.settings.reset_confirm.title"),
				Component.translatable("mobcounter.settings.reset_confirm.message")));
	}

	private void addColourRow(int x, int y, Component label, Component description, Supplier<String> getter, Consumer<String> setter) {
		int labelW = Math.min(70, colW - 100);
		int swatchX = x + labelW;
		int boxX = swatchX + bh + 4;
		EditBox box = new EditBox(this.font, boxX, y + 1, x + colW - boxX, bh - 2, label);
		box.setMaxLength(9);
		box.setValue(getter.get());
		box.setTooltip(Tooltip.create(Component.translatable("mobcounter.settings.hex_tip")));

		Button swatch = Button.builder(swatchText(getter.get()), b ->
				this.minecraft.gui.setScreen(new ColourPickerScreen(this,
						Component.translatable("mobcounter.colour.title", label), getter.get(), false,
						colour -> {
							if (colour != null) {
								setter.accept(colour);
								changed();
							}
						})))
				.bounds(swatchX, y, bh, bh)
				.tooltip(Tooltip.create(Component.translatable("mobcounter.settings.swatch_tip", description))).build();

		box.setResponder(value -> {
			Integer parsed = MobCounterConfig.parseColor(value);
			if (parsed != null) {
				setter.accept(MobCounterConfig.formatArgb(parsed));
				box.setTextColor(0xFFE0E0E0);
				swatch.setMessage(swatchText(value));
				changed();
			} else {
				box.setTextColor(0xFFFF5555);
			}
		});

		addRenderableWidget(swatch);
		addRenderableWidget(box);
		labels.add(new Label(label, x, y + (bh - 8) / 2, Ui.WHITE));
	}

	static Component swatchText(String colour) {
		Integer c = MobCounterConfig.parseColor(colour);
		return Component.literal("█").withColor(c != null ? c & 0xFFFFFF : 0xFFFFFF);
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
		for (Label l : labels) {
			graphics.text(this.font, l.text(), l.x(), l.y(), l.color(), true);
		}
		drawPreview(graphics, partialTick);
	}

	/** A live preview of the counter beside the columns, when the window is wide enough. */
	private void drawPreview(GuiGraphicsExtractor graphics, float partialTick) {
		List<MobScanner.Group> groups = Ui.rowsOrPreview(previewGroups);
		if (groups.size() > 6) groups = groups.subList(0, 6);
		MobListHud.Layout l = MobListHud.layout(this.font, this.width, this.height, groups, Ui.total(groups));
		int roomRight = this.width - (right + colW) - 16;
		int roomLeft = left - 16;
		int x;
		if (roomRight >= l.width()) x = right + colW + 8 + (roomRight - l.width()) / 2;
		else if (roomLeft >= l.width()) x = 8 + (roomLeft - l.width()) / 2;
		else return;
		int y = top + HEADER_H;
		graphics.centeredText(this.font, Component.translatable("mobcounter.settings.preview"), x + l.width() / 2, top, Ui.HEADER);
		MobListHud.draw(graphics, this.font, l.at(x, y), partialTick);
	}

	@Override
	public void onClose() {
		MobCounterConfig.save();
		this.minecraft.options.save();
		this.minecraft.gui.setScreen(parent);
	}
}
