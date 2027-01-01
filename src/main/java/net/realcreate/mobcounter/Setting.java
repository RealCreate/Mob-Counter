package net.realcreate.mobcounter;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * One row of the settings screen ({@link ConfigScreen}): a name on the left, then its control, its key (if it has
 * one) and RESET. All rows are listed in {@link Settings}; the screen does the layout, saving, searching and resetting.
 *
 * <p>The name is the translation {@code mobcounter.set.<id>}, its explanation {@code mobcounter.set.<id>.tip}.
 * The default value is whatever a new {@link MobCounterConfig} has.
 */
final class Setting {
	private static final MobCounterConfig DEFAULTS = new MobCounterConfig();
	static final int ON = 0x55FF55, OFF = 0xFF5555;

	/** Makes the widgets of a control in the given space. */
	private interface Control {
		void build(ConfigScreen.Row row, int x, int y, int w, int h);
	}

	final ConfigScreen.Tab tab;
	final String id;
	private final @Nullable Control control;
	private @Nullable KeyMapping key;
	private Predicate<MobCounterConfig> usable = c -> true;
	private BooleanSupplier shown = () -> true;
	private Runnable onChange = () -> {};
	private BooleanSupplier valueIsDefault = () -> true;
	private Runnable resetValue = () -> {};

	private Setting(ConfigScreen.Tab tab, String id, @Nullable Control control) {
		this.tab = tab;
		this.id = id;
		this.control = control;
	}

	// ---------------------------------------------------------------- the kinds of settings

	/** A true/false button. */
	static Setting toggle(ConfigScreen.Tab tab, String id, Function<MobCounterConfig, Boolean> get, BiConsumer<MobCounterConfig, Boolean> set) {
		Setting[] s = new Setting[1];
		s[0] = new Setting(tab, id, (row, x, y, w, h) -> {
			Button b = row.button(x, y, w, h, () -> s[0].change(set, !get.apply(MobCounterConfig.get())));
			row.eachFrame(() -> {
				boolean on = get.apply(MobCounterConfig.get());
				b.setMessage(Component.literal(on ? "true" : "false").withColor(on ? ON : OFF));
			});
		});
		return s[0].value(get, set);
	}

	/** A button that goes through {@code values} (right-click: backwards); {@code label} gives the text for each. */
	static Setting choice(ConfigScreen.Tab tab, String id, int[] values, ToIntFunction<MobCounterConfig> get,
			BiConsumer<MobCounterConfig, Integer> set, IntFunction<Component> label) {
		Setting[] s = new Setting[1];
		s[0] = new Setting(tab, id, (row, x, y, w, h) -> {
			Consumer<Integer> step = by -> {
				int i = nearest(values, get.applyAsInt(MobCounterConfig.get()));
				s[0].change(set, values[Math.floorMod(i + by, values.length)]);
			};
			Button b = row.button(x, y, w, h, () -> step.accept(1));
			row.onRightClick(b, () -> step.accept(-1));
			row.eachFrame(() -> b.setMessage(label.apply(get.applyAsInt(MobCounterConfig.get()))));
		});
		return s[0].value(get::applyAsInt, set);
	}

	/**
	 * A whole number: a text box, with a small button that turns it into a slider. {@code values} are the numbers it
	 * can be, in slider order; any other typed number goes to the nearest one (red when it is too low or too high).
	 * {@code label} is the slider's text.
	 */
	static Setting number(ConfigScreen.Tab tab, String id, int[] values, ToIntFunction<MobCounterConfig> get,
			BiConsumer<MobCounterConfig, Integer> set, IntFunction<Component> label) {
		Setting[] s = new Setting[1];
		s[0] = new Setting(tab, id, (row, x, y, w, h) -> {
			int bw = w - h - 2;
			boolean slider = ConfigScreen.SLIDERS.contains(id);
			if (slider) {
				row.add(new Slider(x, y, bw, h, values, get.applyAsInt(MobCounterConfig.get()), label, v -> s[0].change(set, v)));
			} else {
				EditBox box = row.textBox(x, y, bw, h, () -> String.valueOf(get.applyAsInt(MobCounterConfig.get())), 6);
				box.setResponder(text -> {
					Integer v = parse(text, values);
					box.setTextColor(v != null && inRange(text, values) ? 0xFFE0E0E0 : 0xFF000000 | OFF);
					if (v != null) s[0].change(set, v);
				});
			}
			Button swap = row.button(x + bw + 2, y, h, h, () -> {
				if (!ConfigScreen.SLIDERS.remove(id)) ConfigScreen.SLIDERS.add(id);
				row.rebuild();
			});
			swap.setMessage(Component.literal(slider ? "#" : "↔"));
			swap.setTooltip(Tooltip.create(Component.translatable(slider ? "mobcounter.config.as_text" : "mobcounter.config.as_slider")));
		});
		return s[0].value(get::applyAsInt, set);
	}

	/** A colour square (opens the colour picker) and a box for the hex code. */
	static Setting colour(ConfigScreen.Tab tab, String id, Function<MobCounterConfig, String> get, BiConsumer<MobCounterConfig, String> set) {
		Setting[] s = new Setting[1];
		s[0] = new Setting(tab, id, (row, x, y, w, h) -> {
			Button swatch = row.button(x, y, h, h, () -> GameCompat.setScreen(new ColourPickerScreen(row.screen(),
					Component.translatable("mobcounter.colour.title", s[0].name()), get.apply(MobCounterConfig.get()), false,
					colour -> {
						if (colour != null) s[0].change(set, colour);
					})));
			row.eachFrame(() -> swatch.setMessage(Ui.swatchText(get.apply(MobCounterConfig.get()))));
			EditBox box = row.textBox(x + h + 2, y, w - h - 2, h, () -> get.apply(MobCounterConfig.get()), 9);
			box.setTooltip(Tooltip.create(Component.translatable("mobcounter.settings.hex_tip")));
			box.setResponder(text -> {
				Integer c = MobCounterConfig.parseColor(text);
				box.setTextColor(c != null ? 0xFFE0E0E0 : 0xFF000000 | OFF);
				if (c != null) s[0].change(set, MobCounterConfig.formatArgb(c));
			});
		});
		return s[0].value(get, set);
	}

	/** Only a key. */
	static Setting hotkey(ConfigScreen.Tab tab, String id, KeyMapping key) {
		return new Setting(tab, id, null).key(key);
	}

	/** A button that does something or opens another screen. */
	static Setting action(ConfigScreen.Tab tab, String id, Supplier<Component> label, Consumer<ConfigScreen> action) {
		return new Setting(tab, id, (row, x, y, w, h) -> {
			Button b = row.button(x, y, w, h, () -> action.accept(row.screen()));
			row.eachFrame(() -> b.setMessage(label.get()));
		});
	}

	// ---------------------------------------------------------------- extras, to chain after one of the above

	/** The key that belongs to this setting, set in the same row. */
	Setting key(KeyMapping key) {
		this.key = key;
		return this;
	}

	/** Greyed out unless this is true, e.g. {@code c -> c.autofish}. */
	Setting when(Predicate<MobCounterConfig> usable) {
		this.usable = usable;
		return this;
	}

	/** Left out of the list unless this is true. */
	Setting shownIf(BooleanSupplier shown) {
		this.shown = shown;
		return this;
	}

	/** Runs after the value changed (saving is done already). */
	Setting onChange(Runnable onChange) {
		this.onChange = onChange;
		return this;
	}

	// ---------------------------------------------------------------- used by the screen

	Component name() {
		return Component.translatable("mobcounter.set." + id);
	}

	/** The explanation, or null if there is none. */
	@Nullable Component tip() {
		String k = "mobcounter.set." + id + ".tip";
		return Language.getInstance().has(k) ? Component.translatable(k) : null;
	}

	@Nullable KeyMapping key() {
		return key;
	}

	boolean usable() {
		return usable.test(MobCounterConfig.get());
	}

	boolean shown() {
		return shown.getAsBoolean();
	}

	boolean hasControl() {
		return control != null;
	}

	/** Buttons that only do something have nothing to reset. */
	boolean canReset() {
		return hasValue || key != null;
	}

	boolean isDefault() {
		return valueIsDefault.getAsBoolean() && (key == null || KeyCombos.isDefault(key));
	}

	void reset() {
		if (!valueIsDefault.getAsBoolean()) resetValue.run();
		if (key != null && !KeyCombos.isDefault(key)) KeyCombos.setSingle(key, key.getDefaultKey());
	}

	void build(ConfigScreen.Row row, int x, int y, int w, int h) {
		if (control != null) control.build(row, x, y, w, h);
	}

	// ---------------------------------------------------------------- inside

	private boolean hasValue;

	private <T> Setting value(Function<MobCounterConfig, T> get, BiConsumer<MobCounterConfig, T> set) {
		hasValue = true;
		valueIsDefault = () -> Objects.equals(get.apply(MobCounterConfig.get()), get.apply(DEFAULTS));
		resetValue = () -> change(set, get.apply(DEFAULTS));
		return this;
	}

	private <T> void change(BiConsumer<MobCounterConfig, T> set, T value) {
		set.accept(MobCounterConfig.get(), value);
		MobCounterConfig.save();
		onChange.run();
	}

	private static int nearest(int[] values, int v) {
		int best = 0;
		for (int i = 1; i < values.length; i++) {
			if (Math.abs((long) values[i] - v) < Math.abs((long) values[best] - v)) best = i;
		}
		return best;
	}

	/** The typed number, moved to the nearest allowed one; null if it isn't a number. */
	static @Nullable Integer parse(String text, int[] values) {
		try {
			return values[nearest(values, Integer.parseInt(text.trim()))];
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** Whether the typed number (see {@link #parse}) isn't too low or too high. */
	private static boolean inRange(String text, int[] values) {
		int v = Integer.parseInt(text.trim());
		int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
		for (int x : values) {
			min = Math.min(min, x);
			max = Math.max(max, x);
		}
		return v >= min && v <= max;
	}

	/** The numbers from {@code min} to {@code max} in steps, for {@link #number}. */
	static int[] range(int min, int max, int step) {
		int[] out = new int[(max - min) / step + 1];
		for (int i = 0; i < out.length; i++) out[i] = min + i * step;
		return out;
	}

	/** A slider over a list of numbers. The knob follows the mouse smoothly. */
	static final class Slider extends AbstractSliderButton {
		private final int[] values;
		private final IntFunction<Component> label;
		private final Consumer<Integer> set;
		private int last;

		Slider(int x, int y, int w, int h, int[] values, int now, IntFunction<Component> label, Consumer<Integer> set) {
			super(x, y, w, h, CommonComponents.EMPTY, nearest(values, now) / (double) Math.max(1, values.length - 1));
			this.values = values;
			this.label = label;
			this.set = set;
			this.last = now;
			updateMessage();
		}

		private int number() {
			return values[(int) Math.round(this.value * (values.length - 1))];
		}

		/** How far along the knob is, 0 to 1. */
		double position() {
			return this.value;
		}

		@Override
		protected void updateMessage() {
			setMessage(label.apply(number()));
		}

		@Override
		protected void applyValue() {
			int v = number();
			if (v == last) return;
			last = v;
			set.accept(v);
		}
	}
}
