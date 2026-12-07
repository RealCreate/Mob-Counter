package net.realcreate.mobcounter;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Main menu → Visuals: fullbright, no darkness, clear water/lava/powder snow and screen overlays. */
public class VisualsScreen extends RowsScreen {
	public VisualsScreen(@Nullable Screen parent) {
		super(parent, Component.translatable("mobcounter.visuals.title"));
	}

	@Override
	protected void build() {
		MobCounterConfig cfg = MobCounterConfig.get();
		header("mobcounter.visuals.light");
		onOff("mobcounter.visuals.fullbright", cfg.fullbright, v -> cfg.fullbright = v);
		onOff("mobcounter.visuals.no_darkness", cfg.noDarkness, v -> cfg.noDarkness = v);
		header("mobcounter.visuals.clear");
		onOff("mobcounter.visuals.clear_water", cfg.clearWater, v -> cfg.clearWater = v);
		onOff("mobcounter.visuals.clear_lava", cfg.clearLava, v -> cfg.clearLava = v);
		onOff("mobcounter.visuals.clear_snow", cfg.clearPowderSnow, v -> cfg.clearPowderSnow = v);
		onOff("mobcounter.visuals.overlays", cfg.hideOverlays, v -> cfg.hideOverlays = v);
		keysHeader();
		key(MobCounterClient.fullbrightKey, "mobcounter.visuals.key_fullbright");
	}
}
