package net.realcreate.mobcounter;

import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

/** Main menu → X-ray: on/off, which blocks, the boxes through walls and the key. */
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
		button("mobcounter.xray.blocks", () -> this.minecraft.gui.setScreen(new XrayBlocksScreen(this)));
		header("mobcounter.xray.boxes_header");
		onOffParent("mobcounter.xray.boxes", cfg.xrayBoxes, v -> {
			cfg.xrayBoxes = v;
			Xray.clear();
		});
		onlyIf(cfg.xrayBoxes);
		widget((x, y, w, h) -> CycleButton.<Integer>builder(r -> Component.translatable("mobcounter.settings.blocks", r), cfg.xrayBoxRange)
				.withValues(Arrays.stream(MobCounterConfig.XRAY_BOX_RANGES).boxed().toArray(Integer[]::new))
				.withTooltip(v -> tip("mobcounter.xray.box_range"))
				.create(x, y, w, h, Component.translatable("mobcounter.xray.box_range"), (b, v) -> {
					cfg.xrayBoxRange = v;
					Xray.clear();
					MobCounterConfig.save();
				}));
		keysHeader();
		key(MobCounterClient.xrayKey, "mobcounter.xray.key");
	}
}
