package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringUtil;

/**
 * Macro keys (replaces Macro Keybinds): {@link #COUNT} keys that each send a chat message or a command.
 * Several messages/commands in one macro are separated by {@code ;;}, e.g. {@code /home;;/time set day}.
 * The keys are normal Minecraft keys (so they also show in Controls, and can be key combinations); the text is
 * in the config ({@link MobCounterConfig#macros}). Set up in Utilities → Macros.
 */
public final class Macros {
	public static final int COUNT = 10;
	public static final String SEPARATOR = ";;";
	static final KeyMapping[] KEYS = new KeyMapping[COUNT];

	private Macros() {}

	static void register(KeyMapping.Category category) {
		for (int i = 0; i < COUNT; i++) {
			KEYS[i] = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mobcounter.macro" + (i + 1),
					InputConstants.UNKNOWN.getValue(), category));
		}
	}

	static String text(int i) {
		var list = MobCounterConfig.get().macros;
		return i < list.size() ? list.get(i) : "";
	}

	static void setText(int i, String text) {
		var list = MobCounterConfig.get().macros;
		while (list.size() <= i) list.add("");
		list.set(i, text);
	}

	static void tick(Minecraft client) {
		for (int i = 0; i < COUNT; i++) {
			while (KeyCombos.consume(KEYS[i])) {
				if (client.gui.screen() == null) run(client, i);
			}
		}
	}

	static void run(Minecraft client, int i) {
		var connection = client.getConnection();
		if (connection == null || client.player == null) return;
		String all = text(i).trim();
		if (all.isEmpty()) {
			client.player.sendOverlayMessage(Component.translatable("mobcounter.msg.macro_empty", i + 1));
			return;
		}
		for (String part : all.split(SEPARATOR)) {
			String msg = part.trim();
			if (msg.isEmpty()) continue;
			if (msg.startsWith("/")) {
				connection.sendCommand(msg.substring(1));
			} else {
				// Servers disconnect you for a chat message over 256 characters, so it's cut like the chat box does.
				connection.sendChat(StringUtil.trimChatMessage(msg));
			}
		}
	}
}
