package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Keybind buttons for the settings screens: click a button, then press a key or mouse button.
 * Esc cancels, Delete/Backspace unbinds. Keys used by something else are shown in red.
 */
final class KeyBinder {
	private record Row(KeyMapping key, String label, Button button) {}

	private final List<Row> rows = new ArrayList<>();
	private @Nullable Row listening;

	void clear() {
		rows.clear();
		listening = null;
	}

	/** Makes the button for one key; the screen adds it with addRenderableWidget. */
	Button button(int x, int y, int w, int h, KeyMapping key, String label) {
		Button button = Button.builder(Component.empty(), b -> {
			listening = rows.stream().filter(r -> r.button() == b).findFirst().orElse(null);
			refresh();
		}).bounds(x, y, w, h).build();
		rows.add(new Row(key, label, button));
		return button;
	}

	List<KeyMapping> keys() {
		return rows.stream().map(Row::key).toList();
	}

	boolean isListening() {
		return listening != null;
	}

	void refresh() {
		for (Row row : rows) {
			MutableComponent keyName = row.key().getTranslatedKeyMessage().copy();
			List<Component> conflicts = Ui.conflicts(row.key());
			if (row == listening) {
				keyName = Component.literal("> ").append(keyName.withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE))
						.append(" <").withStyle(ChatFormatting.YELLOW);
			} else if (!conflicts.isEmpty()) {
				keyName = keyName.withStyle(ChatFormatting.RED);
			}
			row.button().setMessage(Component.translatable(row.label()).append(": ").append(keyName));
			row.button().setTooltip(conflicts.isEmpty() ? null : Tooltip.create(Component.translatable(
					"mobcounter.settings.key_conflict", ComponentUtils.formatList(conflicts, Component.literal(", ")))));
		}
	}

	private void bind(InputConstants.Key key) {
		if (listening == null) return;
		listening.key().setKey(key);
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
		listening = null;
		refresh();
	}

	/** Returns true if the key press was used to set a key. */
	boolean keyPressed(KeyEvent event) {
		if (listening == null) return false;
		String name = InputConstants.getKey(event).getName();
		if (event.isEscape()) {
			// Esc cancels and keeps the old key.
			listening = null;
			refresh();
		} else if (name.equals("key.keyboard.delete") || name.equals("key.keyboard.backspace")) {
			bind(InputConstants.UNKNOWN);
		} else {
			bind(InputConstants.getKey(event));
		}
		return true;
	}

	/** Returns true if the click was used to set a key. */
	boolean mouseClicked(MouseButtonEvent event) {
		if (listening == null) return false;
		bind(InputConstants.Type.MOUSE.getOrCreate(event.button()));
		return true;
	}
}
