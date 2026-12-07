package net.realcreate.mobcounter;

import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.function.IntConsumer;

/** Utilities → Mouse Tweaks...: the same options as the Mouse Tweaks mod's own settings screen. */
public class MouseTweaksScreen extends RowsScreen {
	public MouseTweaksScreen(@Nullable Screen parent) {
		super(parent, Component.translatable("mobcounter.mt.title"));
	}

	@Override
	protected void build() {
		MobCounterConfig cfg = MobCounterConfig.get();
		boolean on = !MouseTweaks.otherModInstalled();
		header(on ? "mobcounter.mt.tweaks" : "mobcounter.mt.other_mod");
		onlyIf(on);
		onOff("mobcounter.mt.rmb", cfg.mtRmb, v -> cfg.mtRmb = v);
		onlyIf(on);
		onOff("mobcounter.mt.lmb_item", cfg.mtLmbItem, v -> cfg.mtLmbItem = v);
		onlyIf(on);
		onOff("mobcounter.mt.lmb_empty", cfg.mtLmbEmpty, v -> cfg.mtLmbEmpty = v);
		onlyIf(on);
		onOffParent("mobcounter.mt.wheel", cfg.mtWheel, v -> cfg.mtWheel = v);
		boolean wheel = on && cfg.mtWheel;
		onlyIf(wheel);
		choice("mobcounter.mt.order", cfg.mtWheelOrder, 2, v -> cfg.mtWheelOrder = v);
		onlyIf(on && cfg.mtWheel);
		choice("mobcounter.mt.direction", cfg.mtScrollDirection, 4, v -> cfg.mtScrollDirection = v);
		onlyIf(on && cfg.mtWheel);
		choice("mobcounter.mt.scaling", cfg.mtScrollScaling, 2, v -> cfg.mtScrollScaling = v);
	}

	/** A button that cycles through {@code count} values named {@code key + "." + value}. */
	private void choice(String key, int value, int count, IntConsumer setter) {
		// The values are long (same words as Mouse Tweaks), so the name goes above as a heading.
		header(key);
		Integer[] values = new Integer[count];
		for (int i = 0; i < count; i++) values[i] = i;
		widget((x, y, w, h) -> CycleButton.<Integer>builder(v -> Component.translatable(key + "." + v), value)
				.withValues(values)
				.withTooltip(v -> Tooltip.create(Component.translatable(key + ".tip")))
				.displayOnlyValue()
				.create(x, y, w, h, Component.translatable(key), (b, v) -> {
					setter.accept(v);
					MobCounterConfig.save();
				}));
	}
}
