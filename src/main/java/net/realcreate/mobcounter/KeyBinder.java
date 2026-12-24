package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Keybind buttons for the settings screens. Click a button, then:
 * <ul>
 * <li>press one key or mouse button for a normal key, or</li>
 * <li>hold several keys together (like Ctrl and B) and let go: that makes a combination.</li>
 * </ul>
 * Right-click a button with a combination to switch between "any order" (+) and "in this order" (→).
 * Esc unbinds, like vanilla Minecraft's Controls screen (Delete and Backspace do too).
 * Keys used by something else are shown in red. Screens must pass key and mouse releases on too.
 */
final class KeyBinder {
	private record Row(KeyMapping key, @Nullable String label, Button button) {}

	private final List<Row> rows = new ArrayList<>();
	private @Nullable Row listening;
	/** Keys pressed so far while listening, in order, and the ones still held. */
	private final List<InputConstants.Key> recorded = new ArrayList<>();
	private final Set<InputConstants.Key> held = new HashSet<>();

	void clear() {
		rows.clear();
		stopListening();
	}

	private void stopListening() {
		listening = null;
		recorded.clear();
		held.clear();
	}

	/**
	 * Makes the button for one key; the screen adds it with addRenderableWidget. With a label it says "label: key",
	 * without one only the key (NONE if there is none).
	 */
	Button button(int x, int y, int w, int h, KeyMapping key, @Nullable String label) {
		Button button = Button.builder(Component.empty(), b -> {
			stopListening();
			listening = rows.stream().filter(r -> r.button() == b).findFirst().orElse(null);
			refresh();
		}).bounds(x, y, w, h).build();
		rows.add(new Row(key, label, button));
		return button;
	}

	/** A small "?" button that explains how keys and combinations work. */
	static Button helpButton(Screen screen, int x, int y, int size) {
		return Button.builder(Component.literal("?"), b -> GameCompat.setScreen(new KeyHelpScreen(screen)))
				.tooltip(Tooltip.create(Component.translatable("mobcounter.keys.help.button")))
				.bounds(x, y, size, size).build();
	}

	boolean isListening() {
		return listening != null;
	}

	/** Text for the screen title while listening. */
	Component listeningTitle() {
		return Component.translatable(recorded.isEmpty() ? "mobcounter.settings.key_listening" : "mobcounter.keys.listening_more");
	}

	void refresh() {
		for (Row row : rows) {
			MutableComponent keyName = KeyCombos.describe(row.key());
			List<Component> conflicts = Ui.conflicts(row.key());
			if (row.label() == null && row.key().isUnbound() && KeyCombos.comboFor(row.key()) == null) {
				keyName = Component.translatable("mobcounter.config.no_key");
			}
			if (row == listening) {
				MutableComponent now = recorded.isEmpty() ? Component.literal("...") : KeyCombos.describe(recorded, false);
				keyName = Component.literal("> ").append(now.withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE))
						.append(" <").withStyle(ChatFormatting.YELLOW);
			} else if (!conflicts.isEmpty()) {
				keyName = keyName.withStyle(ChatFormatting.RED);
			}
			row.button().setMessage(row.label() == null ? keyName : Component.translatable(row.label()).append(": ").append(keyName));
			MutableComponent tip = Component.empty();
			if (!conflicts.isEmpty()) {
				tip.append(Component.translatable("mobcounter.settings.key_conflict",
						ComponentUtils.formatList(conflicts, Component.literal(", "))).withStyle(ChatFormatting.RED)).append("\n\n");
			}
			MobCounterConfig.KeyCombo combo = KeyCombos.comboFor(row.key());
			if (combo != null) {
				tip.append(Component.translatable(combo.ordered ? "mobcounter.keys.ordered" : "mobcounter.keys.any_order")
						.withStyle(ChatFormatting.AQUA)).append("\n\n");
			}
			tip.append(Component.translatable("mobcounter.keys.tip").withStyle(ChatFormatting.GRAY));
			row.button().setTooltip(Tooltip.create(tip));
		}
	}

	private void finish() {
		Row row = listening;
		if (row == null) return;
		if (recorded.size() == 1) KeyCombos.setSingle(row.key(), recorded.getFirst());
		else if (recorded.size() > 1) KeyCombos.setCombo(row.key(), recorded);
		stopListening();
		refresh();
	}

	private void press(InputConstants.Key key) {
		if (!recorded.contains(key) && recorded.size() < 5) recorded.add(key);
		held.add(key);
		refresh();
	}

	private boolean release(InputConstants.Key key) {
		if (listening == null || recorded.isEmpty()) return false;
		held.remove(key);
		// Done when every key is let go.
		if (held.isEmpty()) finish();
		return true;
	}

	/** Returns true if the key press was used to set a key. */
	boolean keyPressed(KeyEvent event) {
		if (listening == null) return false;
		String name = InputConstants.getKey(event).getName();
		if (event.isEscape() || (recorded.isEmpty() && (name.equals("key.keyboard.delete") || name.equals("key.keyboard.backspace")))) {
			KeyCombos.setSingle(listening.key(), InputConstants.UNKNOWN);
			stopListening();
			refresh();
		} else {
			press(InputConstants.getKey(event));
		}
		return true;
	}

	/** Returns true if the key release was used (pass on {@code Screen.keyReleased}). */
	boolean keyReleased(KeyEvent event) {
		return release(InputConstants.getKey(event));
	}

	/** Returns true if the click was used to set a key, or to switch a combination's order (right-click). */
	boolean mouseClicked(MouseButtonEvent event) {
		if (listening != null) {
			press(InputConstants.Type.MOUSE.getOrCreate(event.button()));
			return true;
		}
		if (Ui.isRightClick(event)) {
			for (Row row : rows) {
				if (row.button().isMouseOver(event.x(), event.y()) && KeyCombos.toggleOrdered(row.key())) {
					refresh();
					return true;
				}
			}
		}
		return false;
	}

	/** Returns true if the mouse release was used (pass on {@code Screen.mouseReleased}). */
	boolean mouseReleased(MouseButtonEvent event) {
		return release(InputConstants.Type.MOUSE.getOrCreate(event.button()));
	}
}
