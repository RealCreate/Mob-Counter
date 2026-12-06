package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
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

/**
 * Two screens in one class:
 * <ul>
 * <li>Mobs → "Alerts & more": compact mode, chunk line, alerts and which mobs give them.</li>
 * <li>Other tools: spawn spots, lag finder, export, profiles and the keys for them.</li>
 * </ul>
 * The info panel and the chest tracker have their own sections in the main menu ({@link MainMenuScreen}).
 */
public class FeaturesScreen extends Screen {
	private static final int MAX_COL_W = 160;
	private static final int HEADER_H = 14;

	private final @Nullable Screen parent;
	/** True: other tools; false: the mob counter's alerts and extras. */
	private final boolean tools;
	private final KeyBinder keys = new KeyBinder();
	private final List<Label> labels = new ArrayList<>();
	private int rowH = 22, bh = 20, colW = MAX_COL_W;

	private record Label(Component text, int x, int y) {}

	/** The "Other tools" screen. */
	public FeaturesScreen(@Nullable Screen parent) {
		this(parent, true);
	}

	public FeaturesScreen(@Nullable Screen parent, boolean tools) {
		super(Component.translatable(tools ? "mobcounter.tools.title" : "mobcounter.features.title"));
		this.parent = parent;
		this.tools = tools;
	}

	@Override
	protected void init() {
		labels.clear();
		keys.clear();
		if (tools) initTools();
		else initMobExtras();
	}

	/** One column: counter extras, then alerts. */
	private void initMobExtras() {
		MobCounterConfig cfg = MobCounterConfig.get();
		colW = Math.min(260, this.width - 16);
		int left = this.width / 2 - colW / 2;
		// 6 rows, Done, 2 headers.
		rowH = Math.clamp((this.height - 40 - 2 * HEADER_H) / 7, 16, 24);
		bh = Math.min(20, rowH - 2);
		int y = Math.max(22, (this.height - (7 * rowH + 2 * HEADER_H + 8)) / 2 + 10);

		labels.add(new Label(Component.translatable("mobcounter.features.counter"), left, y));
		y += HEADER_H;
		addRenderableWidget(onOff(left, y, "mobcounter.features.compact", cfg.compact, v -> cfg.compact = v));
		y += rowH;
		addRenderableWidget(onOff(left, y, "mobcounter.features.chunk", cfg.showChunkCount, v -> {
			cfg.showChunkCount = v;
			MobScanner.forceRescan();
		}));
		y += rowH + 2;

		labels.add(new Label(Component.translatable("mobcounter.features.alerts_header"), left, y));
		y += HEADER_H;
		addRenderableWidget(onOff(left, y, "mobcounter.features.alerts", cfg.alertsEnabled, v -> {
			cfg.alertsEnabled = v;
			MobScanner.forceRescan();
		}));
		y += rowH;
		addRenderableWidget(onOff(left, y, "mobcounter.features.alert_sound", cfg.alertSound, v -> cfg.alertSound = v));
		y += rowH;
		addRenderableWidget(CycleButton.<Integer>builder(r -> Component.translatable("mobcounter.settings.blocks", r), cfg.alertRange)
				.withValues(Arrays.stream(MobCounterConfig.ALERT_RANGES).boxed().toArray(Integer[]::new))
				.create(left, y, colW, bh, Component.translatable("mobcounter.features.alert_range"), (b, v) -> {
					cfg.alertRange = v;
					MobScanner.forceRescan();
					changed();
				}));
		y += rowH;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.features.alert_mobs"),
						b -> this.minecraft.gui.setScreen(new EspSettingsScreen(this)))
				.tooltip(Tooltip.create(Component.translatable("mobcounter.features.alert_mobs.tip")))
				.bounds(left, y, colW, bh).build());
		y += rowH + 4;
		addDone(y);
	}

	/** Tools on the left, profiles on the right, keys below. */
	private void initTools() {
		MobCounterConfig cfg = MobCounterConfig.get();
		int gap = this.width >= 360 ? 20 : 8;
		colW = Math.min(MAX_COL_W, (this.width - 16 - gap) / 2);
		int left = this.width / 2 - colW - gap / 2;
		int right = this.width / 2 + gap / 2;
		// 3 tool rows, 2 keybind rows, Done; 2 headers.
		rowH = Math.clamp((this.height - 40 - 2 * HEADER_H) / 6, 16, 24);
		bh = Math.min(20, rowH - 2);
		int top = Math.max(22, (this.height - (6 * rowH + 2 * HEADER_H + 8)) / 2 + 10);

		// --- Left: tools ---
		int y = top;
		labels.add(new Label(Component.translatable("mobcounter.features.tools"), left, y));
		y += HEADER_H;
		// Spawn spots: Off, or on with a range, in one button.
		Integer[] spawnValues = new Integer[MobCounterConfig.SPAWN_RANGES.length + 1];
		spawnValues[0] = 0;
		for (int i = 0; i < MobCounterConfig.SPAWN_RANGES.length; i++) spawnValues[i + 1] = MobCounterConfig.SPAWN_RANGES[i];
		addRenderableWidget(CycleButton.<Integer>builder(r -> r == 0 ? CommonComponents.OPTION_OFF
						: Component.translatable("mobcounter.settings.blocks", r), cfg.spawnSpots ? cfg.spawnRange : 0)
				.withValues(spawnValues)
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.features.spawn.tip")))
				.create(left, y, colW, bh, Component.translatable("mobcounter.features.spawn"), (b, v) -> {
					cfg.spawnSpots = v > 0;
					if (v > 0) cfg.spawnRange = v;
					SpawnSpots.clear();
					changed();
				}));
		y += rowH;
		Button lag = addRenderableWidget(Button.builder(Component.translatable("mobcounter.features.lag"),
						b -> this.minecraft.gui.setScreen(new LagFinderScreen(this)))
				.tooltip(Tooltip.create(Component.translatable("mobcounter.features.lag.tip")))
				.bounds(left, y, colW, bh).build());
		y += rowH;
		Button export = addRenderableWidget(Button.builder(Component.translatable("mobcounter.features.export"), b -> {
					Exporter.export(this.minecraft);
					b.setMessage(Component.translatable("mobcounter.features.export.done"));
				})
				.tooltip(Tooltip.create(Component.translatable("mobcounter.features.export.tip")))
				.bounds(left, y, colW, bh).build());
		// Both need a world.
		lag.active = export.active = this.minecraft.level != null;
		y += rowH;

		// --- Right: profiles ---
		int py = top;
		labels.add(new Label(Component.translatable("mobcounter.features.profiles"), right, py));
		py += HEADER_H;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.features.profile", cfg.activeProfile), b -> {
					MobCounterConfig.nextProfile();
					afterProfileChange();
				})
				.tooltip(Tooltip.create(Component.translatable("mobcounter.features.profile.tip",
						String.join(", ", cfg.profileNames()))))
				.bounds(right, py, colW, bh).build());
		py += rowH;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.features.profile_new"),
						b -> this.minecraft.gui.setScreen(new ProfileNameScreen(this)))
				.tooltip(Tooltip.create(Component.translatable("mobcounter.features.profile_new.tip")))
				.bounds(right, py, colW, bh).build());
		py += rowH;
		Button delete = addRenderableWidget(Button.builder(Component.translatable("mobcounter.features.profile_delete"), b -> confirmDelete())
				.bounds(right, py, colW, bh).build());
		delete.active = cfg.profileNames().size() > 1;
		py += rowH;
		// Next sections start below the taller column, so nothing overlaps.
		y = Math.max(y, py) + 2;

		// --- Keys ---
		Component keysHeader = Component.translatable("mobcounter.settings.keybinds");
		labels.add(new Label(keysHeader, left, y));
		addRenderableWidget(KeyBinder.helpButton(this, left + this.font.width(keysHeader) + 6, y - 3, 12));
		y += HEADER_H;
		addRenderableWidget(keys.button(left, y, colW, bh, MobCounterClient.spawnKey, "mobcounter.features.key_spawn"));
		addRenderableWidget(keys.button(right, y, colW, bh, MobCounterClient.lagKey, "mobcounter.features.key_lag"));
		y += rowH;
		addRenderableWidget(keys.button(left, y, colW, bh, MobCounterClient.profileKey, "mobcounter.features.key_profile"));
		addRenderableWidget(keys.button(right, y, colW, bh, MobCounterClient.settingsKey, "mobcounter.settings.key_settings"));
		keys.refresh();
		y += rowH + 4;
		addDone(y);
	}

	private void addDone(int y) {
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
				.bounds(this.width / 2 - Ui.BOTTOM_BUTTON_W / 2, Math.min(y, this.height - bh - 2), Ui.BOTTOM_BUTTON_W, bh).build());
	}

	private CycleButton<Boolean> onOff(int x, int y, String key, boolean value, java.util.function.Consumer<Boolean> setter) {
		return CycleButton.onOffBuilder(value)
				.withTooltip(v -> Tooltip.create(Component.translatable(key + ".tip")))
				.create(x, y, colW, bh, Component.translatable(key), (b, v) -> {
					setter.accept(v);
					changed();
				});
	}

	private void changed() {
		MobCounterConfig.save();
	}

	/** After switching profile almost any setting may be different: start the scanners afresh and redraw. */
	void afterProfileChange() {
		MobScanner.clear();
		SpawnSpots.clear();
		this.minecraft.gui.setScreen(new FeaturesScreen(parent, tools));
	}

	private void confirmDelete() {
		String name = MobCounterConfig.get().activeProfile;
		this.minecraft.gui.setScreen(new ConfirmScreen(yes -> {
			if (yes) {
				MobCounterConfig.deleteProfile(name);
				afterProfileChange();
			} else {
				this.minecraft.gui.setScreen(this);
			}
		}, Component.translatable("mobcounter.features.profile_delete.title", name),
				Component.translatable("mobcounter.features.profile_delete.message")));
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
