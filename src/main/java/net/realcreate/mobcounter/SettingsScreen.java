package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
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
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The Mob Counter settings: counter on/off, colours per mob type, display options, position, ESP and keybinds.
 * Two columns that shrink to fit small windows, and a live preview of the counter when there is room beside them.
 */
public class SettingsScreen extends Screen {
	private static final int MAX_COL_W = 160;
	private static final int HEADER_H = 14;

	private final @Nullable Screen parent;
	private final List<Label> labels = new ArrayList<>();
	private final List<KeyRow> keyRows = new ArrayList<>();
	private final List<MobScanner.Group> previewGroups = new ArrayList<>();
	private @Nullable KeyRow listening;
	/** Row spacing, widget height and column width, picked to fit the window. */
	private int rowH = 22;
	private int bh = 20;
	private int colW = MAX_COL_W;
	private int left, right, top;

	private record Label(Component text, int x, int y, int color) {}

	private record KeyRow(KeyMapping key, String label, Button button) {}

	public SettingsScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.settings.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		labels.clear();
		keyRows.clear();
		listening = null;
		previewGroups.clear();
		previewGroups.addAll(Ui.previewGroups());
		MobCounterConfig cfg = MobCounterConfig.get();

		int gap = this.width >= 360 ? 20 : 8;
		colW = Math.min(MAX_COL_W, (this.width - 16 - gap) / 2);
		left = this.width / 2 - colW - gap / 2;
		right = this.width / 2 + gap / 2;
		// Title, 2 headers, 8 rows on the right, 2 keybind rows and the bottom row: shrink rows to fit short windows.
		rowH = Math.clamp((this.height - 60) / 11, 16, 22);
		bh = rowH - 2;
		top = Math.max(22, (this.height - (56 + 11 * rowH)) / 2 + 18);

		// --- Left column: colours ---
		int y = top;
		labels.add(new Label(Component.translatable("mobcounter.settings.colours"), left, y, Ui.HEADER));
		y += HEADER_H;
		for (MobKind kind : MobKind.values()) {
			addColourRow(left, y, kind.label(), kind.description(), () -> cfg.colorString(kind), v -> cfg.setColorString(kind, v));
			y += rowH;
		}
		addColourRow(left, y, Component.translatable("mobcounter.settings.title_colour"),
				Component.translatable("mobcounter.settings.title_colour.tip"), () -> cfg.titleColor, v -> cfg.titleColor = v);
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

		// --- Right column: display ---
		y = top;
		labels.add(new Label(Component.translatable("mobcounter.settings.display"), right, y, Ui.HEADER));
		y += HEADER_H;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.enabled)
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.settings.counter.tip",
						MobCounterClient.toggleKey.getTranslatedKeyMessage())))
				.create(right, y, colW, bh, Component.translatable("mobcounter.settings.counter"), (b, v) -> {
					cfg.enabled = v;
					MobScanner.clear();
					changed();
				}));
		y += rowH;
		Integer[] ranges = Arrays.stream(MobCounterConfig.RANGES).boxed().toArray(Integer[]::new);
		addRenderableWidget(CycleButton.<Integer>builder(r -> Component.translatable("mobcounter.settings.blocks", r), cfg.range)
				.withValues(ranges)
				.create(right, y, colW, bh, Component.translatable("mobcounter.settings.range"), (b, v) -> {
					cfg.range = v;
					MobScanner.forceRescan();
					changed();
				}));
		y += rowH;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.showHeads)
				.create(right, y, colW, bh, Component.translatable("mobcounter.settings.heads"), (b, v) -> { cfg.showHeads = v; changed(); }));
		y += rowH;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.showNames)
				.create(right, y, colW, bh, Component.translatable("mobcounter.settings.names"), (b, v) -> { cfg.showNames = v; changed(); }));
		y += rowH;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.showBackground)
				.create(right, y, colW, bh, Component.translatable("mobcounter.settings.background"), (b, v) -> { cfg.showBackground = v; changed(); }));
		y += rowH;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.settings.move"),
				b -> this.minecraft.gui.setScreen(new HudPositionScreen(this))).bounds(right, y, colW, bh).build());
		y += rowH;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.settings.esp",
						cfg.espEnabled ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF),
				b -> this.minecraft.gui.setScreen(new EspSettingsScreen(this))).bounds(right, y, colW, bh).build());
		y += rowH;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.renderEntities)
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.settings.entities.tip",
						MobCounterClient.entitiesKey.getTranslatedKeyMessage())))
				.create(right, y, colW, bh, Component.translatable("mobcounter.settings.entities"), (b, v) -> {
					cfg.renderEntities = v;
					changed();
				}));
		y += rowH + 2;

		// --- Keybinds, across both columns ---
		labels.add(new Label(Component.translatable("mobcounter.settings.keybinds"), left, y, Ui.HEADER));
		y += HEADER_H;
		addKeyRow(left, y, MobCounterClient.toggleKey, "mobcounter.settings.key_toggle");
		addKeyRow(right, y, MobCounterClient.espKey, "mobcounter.settings.key_esp");
		y += rowH;
		addKeyRow(left, y, MobCounterClient.settingsKey, "mobcounter.settings.key_settings");
		addKeyRow(right, y, MobCounterClient.entitiesKey, "mobcounter.settings.key_entities");
		refreshKeyButtons();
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
				for (KeyRow row : keyRows) row.key().setKey(row.key().getDefaultKey());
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
		box.setMaxLength(7);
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
				setter.accept(MobCounterConfig.formatColor(parsed));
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

	private void addKeyRow(int x, int y, KeyMapping key, String label) {
		Button button = Button.builder(Component.empty(), b -> {
			listening = keyRows.stream().filter(r -> r.button() == b).findFirst().orElse(null);
			refreshKeyButtons();
		}).bounds(x, y, colW, bh).build();
		keyRows.add(new KeyRow(key, label, button));
		addRenderableWidget(button);
	}

	private void refreshKeyButtons() {
		for (KeyRow row : keyRows) {
			MutableComponent keyName = row.key().getTranslatedKeyMessage().copy();
			List<Component> conflicts = Ui.conflicts(row.key());
			if (row == listening) {
				keyName = Component.literal("> ").append(keyName.withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE))
						.append(" <").withStyle(ChatFormatting.YELLOW);
			} else if (!conflicts.isEmpty()) {
				keyName = keyName.withStyle(ChatFormatting.RED);
			}
			row.button().setMessage(Component.translatable(row.label()).append(": ").append(keyName));
			row.button().setTooltip(conflicts.isEmpty() ? null : Tooltip.create(Component.translatable(
					"mobcounter.settings.key_conflict", ComponentUtils.formatList(conflicts, Component.literal(", ")))));
		}
	}

	private void bind(InputConstants.Key key) {
		if (listening == null) return;
		listening.key().setKey(key);
		KeyMapping.resetMapping();
		this.minecraft.options.save();
		listening = null;
		refreshKeyButtons();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (listening != null) {
			String name = InputConstants.getKey(event).getName();
			if (event.isEscape()) {
				// Esc cancels and keeps the old key.
				listening = null;
				refreshKeyButtons();
			} else if (name.equals("key.keyboard.delete") || name.equals("key.keyboard.backspace")) {
				bind(InputConstants.UNKNOWN);
			} else {
				bind(InputConstants.getKey(event));
			}
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (listening != null) {
			bind(InputConstants.Type.MOUSE.getOrCreate(event.button()));
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		if (listening != null) {
			graphics.centeredText(this.font, Component.translatable("mobcounter.settings.key_listening"), this.width / 2, 8, 0xFFFFFF55);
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
		MobListHud.draw(graphics, this.font, new MobListHud.Layout(x, y, l.width(), l.height(), l.rows(), l.total(), l.hiddenTypes()), partialTick);
	}

	@Override
	public void onClose() {
		MobCounterConfig.save();
		this.minecraft.options.save();
		this.minecraft.gui.setScreen(parent);
	}
}
