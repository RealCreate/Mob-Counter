package net.realcreate.mobcounter;

import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

/** Main menu → X-ray: on/off, which blocks, the boxes through walls, the world's seed and the key. */
public class XraySettingsScreen extends RowsScreen {
	public XraySettingsScreen(@Nullable Screen parent) {
		super(parent, Component.translatable("mobcounter.xray.title"));
	}

	@Override
	protected void build() {
		MobCounterConfig cfg = MobCounterConfig.get();
		header("mobcounter.xray.header");
		onOff("mobcounter.xray.enabled", cfg.xray, v -> {
			cfg.xray = v;
			Xray.changed();
		});
		button("mobcounter.xray.blocks", () -> GameCompat.setScreen(new XrayBlocksScreen(this)));
		header("mobcounter.xray.boxes_header");
		onOffParent("mobcounter.xray.boxes", cfg.xrayBoxes, v -> {
			cfg.xrayBoxes = v;
			Xray.clear();
		});
		boolean canPredict = OrePredictors.available();
		onlyIf(canPredict);
		onOffParent(canPredict ? "mobcounter.xray.seed_ores" : "mobcounter.xray.seed_ores_unavailable", canPredict && cfg.xraySeedOres, v -> {
			cfg.xraySeedOres = v;
			SeedOres.clear();
		});
		String seedKey = SeedOres.seedKey(this.minecraft);
		onlyIf(canPredict && seedKey != null);
		button(seedKey == null ? "mobcounter.xray.seed_no_world" : cfg.xraySeeds.containsKey(seedKey) ? "mobcounter.xray.seed_set"
				: "mobcounter.xray.seed_enter", () -> GameCompat.setScreen(new SeedScreen(this, seedKey)));
		onlyIf(cfg.xrayBoxes || canPredict && cfg.xraySeedOres);
		widget((x, y, w, h) -> CycleButton.<Integer>builder(r -> Component.translatable("mobcounter.settings.blocks", r), cfg.xrayBoxRange)
				.withValues(Arrays.stream(MobCounterConfig.XRAY_BOX_RANGES).boxed().toArray(Integer[]::new))
				.withTooltip(v -> tip("mobcounter.xray.box_range"))
				.create(x, y, w, h, Component.translatable("mobcounter.xray.box_range"), (b, v) -> {
					cfg.xrayBoxRange = v;
					Xray.clear();
					SeedOres.refresh();
					MobCounterConfig.save();
				}));
		keysHeader();
		key(MobCounterClient.xrayKey, "mobcounter.xray.key");
	}
}
