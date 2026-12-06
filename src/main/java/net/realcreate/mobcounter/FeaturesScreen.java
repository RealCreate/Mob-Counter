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
 * "More features": compact mode, chunk count, alerts, info panel, spawn spots, lag finder, export,
 * profiles and the keys for them. Same two-column look as the main settings screen.
 */
public class FeaturesScreen extends Screen {
	private static final int MAX_COL_W = 160;
	private static final int HEADER_H = 14;

	private final @Nullable Screen parent;
	private final KeyBinder keys = new KeyBinder();
	private final List<Label> labels = new ArrayList<>();
	private int rowH = 22, bh = 20, colW = MAX_COL_W;

	private record Label(Component text, int x, int y) {}

	public FeaturesScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.features.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		labels.clear();
		keys.clear();
		MobCounterConfig cfg = MobCounterConfig.get();

		int gap = this.width >= 360 ? 20 : 8;
		colW = Math.min(MAX_COL_W, (this.width - 16 - gap) / 2);
		int left = this.width / 2 - colW - gap / 2;
		int right = this.width / 2 + gap / 2;
		// 6 rows per column, profiles, 2 keybind rows, Done; 3 headers.
		rowH = Math.clamp((this.height - 40 - 3 * HEADER_H) / 10, 16, 22);
		bh = rowH - 2;
		int top = Math.max(22, (this.height - (10 * rowH + 3 * HEADER_H + 8)) / 2 + 10);

		// --- Left: counter and alerts ---
		int y = top;
		labels.add(new Label(Component.translatable("mobcounter.features.counter"), left, y));
		y += HEADER_H;
		addRenderableWidget(onOff(left, y, "mobcounter.features.compact", cfg.compact, v -> cfg.compact = v));
		y += rowH;
		addRenderableWidget(onOff(left, y, "mobcounter.features.chunk", cfg.showChunkCount, v -> {
			cfg.showChunkCount = v;
			MobScanner.forceRescan();
		}));
		y += rowH;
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

		// --- Right: tools ---
		y = top;
		labels.add(new Label(Component.translatable("mobcounter.features.tools"), right, y));
		y += HEADER_H;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.features.info_settings"),
						b -> this.minecraft.gui.setScreen(new InfoSettingsScreen(this)))
				.tooltip(Tooltip.create(Component.translatable("mobcounter.features.info.tip")))
				.bounds(right, y, colW, bh).build());
		y += rowH;
		// Spawn spots: Off, or on with a range, in one button.
		Integer[] spawnValues = new Integer[MobCounterConfig.SPAWN_RANGES.length + 1];
		spawnValues[0] = 0;
		for (int i = 0; i < MobCounterConfig.SPAWN_RANGES.length; i++) spawnValues[i + 1] = MobCounterConfig.SPAWN_RANGES[i];
		addRenderableWidget(CycleButton.<Integer>builder(r -> r == 0 ? CommonComponents.OPTION_OFF
						: Component.translatable("mobcounter.settings.blocks", r), cfg.spawnSpots ? cfg.spawnRange : 0)
				.withValues(spawnValues)
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.features.spawn.tip")))
				.create(right, y, colW, bh, Component.translatable("mobcounter.features.spawn"), (b, v) -> {
					cfg.spawnSpots = v > 0;
					if (v > 0) cfg.spawnRange = v;
					SpawnSpots.clear();
					changed();
				}));
		y += rowH;
		Button chests = addRenderableWidget(Button.builder(Component.translatable("mobcounter.features.chests"),
						b -> this.minecraft.gui.setScreen(new ChestSearchScreen(this)))
				.tooltip(Tooltip.create(Component.translatable("mobcounter.features.chests.tip")))
				.bounds(right, y, colW, bh).build());
		y += rowH;
		Button lag = addRenderableWidget(Button.builder(Component.translatable("mobcounter.features.lag"),
						b -> this.minecraft.gui.setScreen(new LagFinderScreen(this)))
				.tooltip(Tooltip.create(Component.translatable("mobcounter.features.lag.tip")))
				.bounds(right, y, colW, bh).build());
		y += rowH;
		Button export = addRenderableWidget(Button.builder(Component.translatable("mobcounter.features.export"), b -> {
					Exporter.export(this.minecraft);
					b.setMessage(Component.translatable("mobcounter.features.export.done"));
				})
				.tooltip(Tooltip.create(Component.translatable("mobcounter.features.export.tip")))
				.bounds(right, y, colW, bh).build());
		// Both need a world.
		lag.active = export.active = chests.active = this.minecraft.level != null;
		y += rowH + 2;

		// --- Profiles ---
		labels.add(new Label(Component.translatable("mobcounter.features.profiles"), left, y));
		y += HEADER_H;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.features.profile", cfg.activeProfile), b -> {
					MobCounterConfig.nextProfile();
					afterProfileChange();
				})
				.tooltip(Tooltip.create(Component.translatable("mobcounter.features.profile.tip",
						String.join(", ", cfg.profileNames()))))
				.bounds(left, y, colW, bh).build());
		int half = (colW - 4) / 2;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.features.profile_new"),
						b -> this.minecraft.gui.setScreen(new ProfileNameScreen(this)))
				.tooltip(Tooltip.create(Component.translatable("mobcounter.features.profile_new.tip")))
				.bounds(right, y, half, bh).build());
		Button delete = addRenderableWidget(Button.builder(Component.translatable("mobcounter.features.profile_delete"), b -> confirmDelete())
				.bounds(right + colW - half, y, half, bh).build());
		delete.active = cfg.profileNames().size() > 1;
		y += rowH + 2;

		// --- Keys ---
		labels.add(new Label(Component.translatable("mobcounter.settings.keybinds"), left, y));
		y += HEADER_H;
		addRenderableWidget(keys.button(left, y, colW, bh, MobCounterClient.infoKey, "mobcounter.features.key_info"));
		addRenderableWidget(keys.button(right, y, colW, bh, MobCounterClient.spawnKey, "mobcounter.features.key_spawn"));
		y += rowH;
		addRenderableWidget(keys.button(left, y, colW, bh, MobCounterClient.lagKey, "mobcounter.features.key_lag"));
		addRenderableWidget(keys.button(right, y, colW, bh, MobCounterClient.profileKey, "mobcounter.features.key_profile"));
		keys.refresh();
		y += rowH + 4;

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
		this.minecraft.gui.setScreen(new FeaturesScreen(parent));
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
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		if (keys.isListening()) {
			graphics.centeredText(this.font, Component.translatable("mobcounter.settings.key_listening"), this.width / 2, 8, 0xFFFFFF55);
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
