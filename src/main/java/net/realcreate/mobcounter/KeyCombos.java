package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Keys made of several keys held together, like "Ctrl + B" or "G → H" (G first, then H).
 *
 * <p>Minecraft's own keys can only be one key, so a key with a combination has its Minecraft key unset and
 * the combination is saved in the config ({@link MobCounterConfig#keyCombos}). Minecraft reports every key
 * that goes down or up while playing ({@code KeyMappingMixin}); when all keys of a combination are held, and,
 * for "in this order" combinations, went down in the saved order, that counts as one press. This works the
 * same on 26.2 (GLFW) and 26.3 (SDL), for keyboard keys and mouse buttons. If a Minecraft key is set again (for
 * example in Minecraft's Controls screen), that single key is used and the combination is ignored.
 *
 * <p>Combinations only work while no screen is open (like normal keys, so typing in chat doesn't trigger
 * them), and keys that were already held when a screen closed have to be let go first. The keys that work in an
 * inventory (sort, move, lock a slot...) are checked there by the screen, with {@link #pressedInInventory}.
 */
public final class KeyCombos {
	/** When each key went down (a counter that goes up with every press), for keys held right now. */
	private static final Map<String, Long> downSince = new HashMap<>();
	/** Combinations that were complete at the last check, so holding them counts as one press. */
	private static final Set<String> active = new HashSet<>();
	/** Presses not yet used, per key name. */
	private static final Map<String, Integer> pending = new HashMap<>();
	private static long pressCounter;
	/** The same as {@link #downSince}, for keys held in an open inventory. */
	private static final Map<String, Long> downInInventory = new HashMap<>();
	/** The last key in an inventory was already held: this is the keyboard repeating it. */
	private static boolean repeating;

	private KeyCombos() {}

	/** The combination for this key, or null if it is a normal single key. */
	static MobCounterConfig.@Nullable KeyCombo comboFor(KeyMapping key) {
		if (!key.isUnbound()) return null;
		return MobCounterConfig.get().keyCombos.get(key.getName());
	}

	/**
	 * True once for every press of this key: its normal key, or its combination. Use like
	 * {@code while (KeyCombos.consume(key))}, instead of {@code key.consumeClick()}.
	 */
	static boolean consume(KeyMapping key) {
		if (key.consumeClick()) return true;
		Integer n = pending.get(key.getName());
		if (n == null || n <= 0) return false;
		if (comboFor(key) == null) {
			pending.remove(key.getName());
			return false;
		}
		pending.put(key.getName(), n - 1);
		return true;
	}

	/** True if this key has no combination and is the key it has in a new install. */
	static boolean isDefault(KeyMapping key) {
		return comboFor(key) == null && key.isDefault();
	}

	/** Sets a single key (or none): removes the combination. */
	static void setSingle(KeyMapping key, InputConstants.Key k) {
		MobCounterConfig.get().keyCombos.remove(key.getName());
		key.setKey(k);
		saved();
	}

	/** Sets a combination of two or more keys; the Minecraft key is unset. Keeps "in this order" if it had one. */
	static void setCombo(KeyMapping key, List<InputConstants.Key> keys) {
		MobCounterConfig.KeyCombo old = MobCounterConfig.get().keyCombos.get(key.getName());
		boolean ordered = old != null && old.ordered;
		MobCounterConfig.get().keyCombos.put(key.getName(),
				new MobCounterConfig.KeyCombo(keys.stream().map(InputConstants.Key::getName).toList(), ordered));
		key.setKey(InputConstants.UNKNOWN);
		active.add(key.getName()); // the keys are still held while setting it: don't fire right away
		saved();
	}

	/** Switches a combination between "in this order" and "any order". Returns false if the key has no combination. */
	static boolean toggleOrdered(KeyMapping key) {
		MobCounterConfig.KeyCombo combo = comboFor(key);
		if (combo == null) return false;
		combo.ordered = !combo.ordered;
		MobCounterConfig.save();
		return true;
	}

	private static void saved() {
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
		MobCounterConfig.save();
	}

	/** "Left Control + B", "G → H", or the normal key name ("Not Bound" for none). */
	static MutableComponent describe(KeyMapping key) {
		MobCounterConfig.KeyCombo combo = comboFor(key);
		if (combo == null) return key.getTranslatedKeyMessage().copy();
		return describe(combo.keys.stream().map(KeyCombos::key).toList(), combo.ordered);
	}

	static MutableComponent describe(List<InputConstants.Key> keys, boolean ordered) {
		MutableComponent out = Component.empty();
		for (int i = 0; i < keys.size(); i++) {
			if (i > 0) out.append(ordered ? " → " : " + ");
			out.append(keys.get(i).getDisplayName());
		}
		return out;
	}

	private static InputConstants.Key key(String name) {
		try {
			return InputConstants.getKey(name);
		} catch (Exception e) {
			return InputConstants.UNKNOWN;
		}
	}

	/** A key or mouse button went down or up while playing (from {@code KeyMappingMixin}). */
	public static void onKey(InputConstants.Key key, boolean down) {
		if (down) {
			downSince.putIfAbsent(key.getName(), ++pressCounter);
		} else {
			downSince.remove(key.getName());
		}
		poll(Minecraft.getInstance());
	}

	/** An inventory opened: keys held since before don't count. */
	static void onInventoryOpened() {
		downInInventory.clear();
		repeating = false;
	}

	/** A key or mouse button went down or up in an open inventory. */
	static void onInventoryKey(InputConstants.Key key, boolean down) {
		if (down) repeating = downInInventory.putIfAbsent(key.getName(), ++pressCounter) != null;
		else downInInventory.remove(key.getName());
	}

	/** True if this press is only the keyboard repeating a held key (for keys that switch something on and off). */
	static boolean repeating() {
		return repeating;
	}

	/** True if pressing {@code pressed} in an inventory triggers this key: it is the key, or completes its combination. */
	static boolean pressedInInventory(KeyMapping key, InputConstants.Key pressed) {
		MobCounterConfig.KeyCombo combo = comboFor(key);
		if (combo == null) return !key.isUnbound() && key.saveString().equals(pressed.getName());
		if (!combo.keys.contains(pressed.getName()) || !downInInventory.keySet().containsAll(combo.keys)) return false;
		return !combo.ordered || inOrder(combo.keys, downInInventory);
	}

	/** Checks the combinations; called for every key change and every tick. */
	static void poll(Minecraft client) {
		Map<String, MobCounterConfig.KeyCombo> combos = MobCounterConfig.get().keyCombos;
		if (combos.isEmpty()) {
			downSince.clear();
			return;
		}
		boolean free = GameCompat.screen() == null && client.player != null;
		if (!free) {
			// Nothing fires behind a screen; keys still held when it closes must be let go first.
			downSince.clear();
			active.addAll(combos.keySet());
			return;
		}
		for (var e : combos.entrySet()) {
			KeyMapping mapping = KeyMapping.get(e.getKey());
			if (mapping == null || !mapping.isUnbound()) continue;
			MobCounterConfig.KeyCombo combo = e.getValue();
			boolean all = true;
			for (String k : combo.keys) {
				if (!downSince.containsKey(k)) {
					all = false;
					break;
				}
			}
			if (!all) {
				active.remove(e.getKey());
				continue;
			}
			if (!active.add(e.getKey())) continue; // still held from before: one press only
			if (combo.ordered && !inOrder(combo.keys, downSince)) continue;
			pending.merge(e.getKey(), 1, Integer::sum);
		}
	}

	/** True if the keys went down in this order. */
	private static boolean inOrder(List<String> keys, Map<String, Long> downSince) {
		long last = Long.MIN_VALUE;
		for (String k : keys) {
			long t = downSince.get(k);
			if (t <= last) return false;
			last = t;
		}
		return true;
	}
}
