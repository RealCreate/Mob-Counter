package net.realcreate.mobcounter;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

/**
 * Slider for how long found containers stay highlighted: 5 s to 10 min in 5 s steps, and at the far right
 * "until cleared" (stays until you open the container or press Clear).
 */
final class HighlightSlider extends AbstractSliderButton {
	private static final int MIN = MobCounterConfig.HIGHLIGHT_MIN, MAX = MobCounterConfig.HIGHLIGHT_MAX, STEP = MobCounterConfig.HIGHLIGHT_STEP;
	/** Number of positions: every 5 s step, plus "until cleared" at the end. */
	private static final int STEPS = (MAX - MIN) / STEP + 1;

	HighlightSlider(int x, int y, int width, int height) {
		super(x, y, width, height, Component.empty(), toValue(MobCounterConfig.get().chestHighlightSeconds));
		updateMessage();
	}

	private static double toValue(int seconds) {
		if (seconds == MobCounterConfig.HIGHLIGHT_FOREVER) return 1.0;
		return (double) ((seconds - MIN) / STEP) / STEPS;
	}

	/** Seconds for the slider position (0 = until cleared). */
	private int seconds() {
		int step = (int) Math.round(this.value * STEPS);
		return step >= STEPS ? MobCounterConfig.HIGHLIGHT_FOREVER : MIN + step * STEP;
	}

	/** "45 s", "2 min", "2 min 30 s". */
	static Component label(int seconds) {
		if (seconds == MobCounterConfig.HIGHLIGHT_FOREVER) return Component.translatable("mobcounter.chests.highlight.forever");
		if (seconds < 60) return Component.translatable("mobcounter.chests.seconds", seconds);
		int m = seconds / 60, s = seconds % 60;
		return s == 0 ? Component.translatable("mobcounter.chests.minutes", m) : Component.translatable("mobcounter.chests.min_sec", m, s);
	}

	@Override
	protected void updateMessage() {
		setMessage(Component.translatable("mobcounter.chests.highlight.value", label(seconds())));
	}

	@Override
	protected void applyValue() {
		// Snap the handle to the step, so it doesn't sit between two values.
		int s = seconds();
		this.value = toValue(s);
		if (MobCounterConfig.get().chestHighlightSeconds != s) {
			MobCounterConfig.get().chestHighlightSeconds = s;
			MobCounterConfig.save();
		}
	}
}
