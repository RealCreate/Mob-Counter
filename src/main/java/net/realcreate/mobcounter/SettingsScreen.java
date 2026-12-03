package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The Mob Counter settings: colours per mob type, display options, position, ESP and keybinds. */
public class SettingsScreen extends Screen {
	private static final int COL_W = 160;
	private static final int HEADER_H = 14;
	/** Row spacing and widget height, picked to fit the window (smaller on small windows). */
	private int rowH = 22;
	private int bh = 20;

	private final @Nullable Screen parent;
	private final List<Label> labels = new ArrayList<>();
	private final List<KeyRow> keyRows = new ArrayList<>();
	private @Nullable KeyRow listening;

	private record Label(Component text, int x, int y) {}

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
		MobCounterConfig cfg = MobCounterConfig.get();

		int gap = 20;
		int left = this.width / 2 - COL_W - gap / 2;
		int right = this.width / 2 + gap / 2;
		// 7 rows in the right column + 2 keybind rows, plus headers: shrink rows to fit short windows.
		rowH = Math.clamp((this.height - 58) / 9, 20, 22);
		bh = rowH - 2;
		int top = Math.max(22, (this.height - (56 + 9 * rowH)) / 2);

		// --- Left column: colours ---
		int y = top;
		labels.add(new Label(Component.translatable("mobcounter.settings.colours"), left, y));
		y += HEADER_H;
		for (MobKind kind : MobKind.values()) {
			addColourRow(left, y, kind.label(), () -> cfg.colorString(kind), v -> cfg.setColorString(kind, v));
			y += rowH;
		}
		addColourRow(left, y, Component.translatable("mobcounter.settings.title_colour"), () -> cfg.titleColor, v -> cfg.titleColor = v);

		// --- Right column: display ---
		y = top;
		labels.add(new Label(Component.translatable("mobcounter.settings.display"), right, y));
		y += HEADER_H;
		Integer[] ranges = Arrays.stream(MobCounterConfig.RANGES).boxed().toArray(Integer[]::new);
		addRenderableWidget(CycleButton.<Integer>builder(r -> Component.translatable("mobcounter.settings.blocks", r), cfg.range)
				.withValues(ranges)
				.create(right, y, COL_W, bh, Component.translatable("mobcounter.settings.range"), (b, v) -> {
					cfg.range = v;
					MobScanner.forceRescan();
				}));
		y += rowH;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.showHeads)
				.create(right, y, COL_W, bh, Component.translatable("mobcounter.settings.heads"), (b, v) -> cfg.showHeads = v));
		y += rowH;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.showNames)
				.create(right, y, COL_W, bh, Component.translatable("mobcounter.settings.names"), (b, v) -> cfg.showNames = v));
		y += rowH;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.showBackground)
				.create(right, y, COL_W, bh, Component.translatable("mobcounter.settings.background"), (b, v) -> cfg.showBackground = v));
		y += rowH;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.settings.move"),
				b -> this.minecraft.gui.setScreen(new HudPositionScreen(this))).bounds(right, y, COL_W, bh).build());
		y += rowH;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.settings.esp"),
				b -> this.minecraft.gui.setScreen(new EspSettingsScreen(this))).bounds(right, y, COL_W, bh).build());
		y += rowH;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.settings.reset"), b -> {
			MobCounterConfig d = new MobCounterConfig();
			for (MobKind kind : MobKind.values()) cfg.setColorString(kind, d.colorString(kind));
			cfg.titleColor = d.titleColor;
			cfg.range = d.range;
			cfg.showHeads = d.showHeads;
			cfg.showNames = d.showNames;
			cfg.showBackground = d.showBackground;
			cfg.hudX = d.hudX;
			cfg.hudY = d.hudY;
			for (KeyRow row : keyRows) row.key().setKey(row.key().getDefaultKey());
			KeyMapping.resetMapping();
			MobScanner.forceRescan();
			this.rebuildWidgets();
		}).tooltip(Tooltip.create(Component.translatable("mobcounter.settings.reset_tip"))).bounds(right, y, COL_W, bh).build());
		y += rowH + 2;

		// --- Keybinds, across both columns ---
		labels.add(new Label(Component.translatable("mobcounter.settings.keybinds"), left, y));
		y += HEADER_H;
		addKeyRow(left, y, MobCounterClient.toggleKey, "mobcounter.settings.key_toggle");
		addKeyRow(right, y, MobCounterClient.espKey, "mobcounter.settings.key_esp");
		y += rowH;
		addKeyRow(left, y, MobCounterClient.settingsKey, "mobcounter.settings.key_settings");
		refreshKeyButtons();
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose()).bounds(right, y, COL_W, bh).build());

	}

	private void addColourRow(int x, int y, Component label, Supplier<String> getter, Consumer<String> setter) {
		int labelW = 70;
		EditBox box = new EditBox(this.font, x + labelW + 24, y + 1, COL_W - labelW - 24, bh - 2, label);
		box.setMaxLength(7);
		box.setValue(getter.get());

		Button swatch = Button.builder(swatchText(getter.get()), b ->
				this.minecraft.gui.setScreen(new ColourPickerScreen(this,
						Component.translatable("mobcounter.colour.title", label), getter.get(), false,
						colour -> { if (colour != null) setter.accept(colour); })))
				.bounds(x + labelW, y, bh, bh)
				.tooltip(Tooltip.create(Component.translatable("mobcounter.settings.swatch_tip"))).build();

		box.setResponder(value -> {
			Integer parsed = MobCounterConfig.parseColor(value);
			if (parsed != null) {
				setter.accept(MobCounterConfig.formatColor(parsed));
				box.setTextColor(0xFFE0E0E0);
				swatch.setMessage(swatchText(value));
			} else {
				box.setTextColor(0xFFFF5555);
			}
		});

		addRenderableWidget(swatch);
		addRenderableWidget(box);
		labels.add(new Label(label, x, y + (bh - 8) / 2));
	}

	static Component swatchText(String colour) {
		Integer c = MobCounterConfig.parseColor(colour);
		return Component.literal("█").withColor(c != null ? c & 0xFFFFFF : 0xFFFFFF);
	}

	private void addKeyRow(int x, int y, KeyMapping key, String label) {
		Button button = Button.builder(Component.empty(), b -> {
			listening = keyRows.stream().filter(r -> r.button() == b).findFirst().orElse(null);
			refreshKeyButtons();
		}).bounds(x, y, COL_W, bh).build();
		keyRows.add(new KeyRow(key, label, button));
		addRenderableWidget(button);
	}

	private void refreshKeyButtons() {
		for (KeyRow row : keyRows) {
			MutableComponent keyName = row.key().getTranslatedKeyMessage().copy();
			if (row == listening) {
				keyName = Component.literal("> ").append(keyName.withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE))
						.append(" <").withStyle(ChatFormatting.YELLOW);
			} else if (hasConflict(row.key())) {
				keyName = keyName.withStyle(ChatFormatting.RED);
			}
			row.button().setMessage(Component.translatable(row.label()).append(": ").append(keyName));
		}
	}

	private boolean hasConflict(KeyMapping key) {
		if (key.isUnbound()) return false;
		for (KeyMapping other : this.minecraft.options.keyMappings) {
			if (other != key && key.same(other)) return true;
		}
		return false;
	}

	private void bind(InputConstants.Key key) {
		if (listening == null) return;
		listening.key().setKey(key);
		KeyMapping.resetMapping();
		listening = null;
		refreshKeyButtons();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (listening != null) {
			// Escape clears the binding, like the vanilla Controls screen.
			bind(event.isEscape() ? InputConstants.UNKNOWN : InputConstants.getKey(event));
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
		graphics.centeredText(this.font, this.title, this.width / 2, 10, 0xFFFFFFFF);
		for (Label l : labels) {
			graphics.text(this.font, l.text(), l.x(), l.y(), 0xFFFFFFFF, true);
		}
	}

	@Override
	public void onClose() {
		MobCounterConfig.save();
		this.minecraft.options.save();
		this.minecraft.gui.setScreen(parent);
	}
}
