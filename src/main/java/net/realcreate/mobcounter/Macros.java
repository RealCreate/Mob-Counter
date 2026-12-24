package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringUtil;
import org.jspecify.annotations.Nullable;

/**
 * Macro keys (replaces Macro Keybinds): {@link #COUNT} keys that each send a chat message or a command.
 * Several messages/commands in one macro are separated by {@code ;;}, e.g. {@code /home;;/time set day}.
 * The keys are normal Minecraft keys (so they also show in Controls, and can be key combinations); the text is
 * in the config: for all worlds ({@link MobCounterConfig#macros}), and optionally different text for one world or
 * server ({@link MobCounterConfig#worldMacros}), which wins there. Set up in settings → Utilities → Macro texts.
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

	/** The all-worlds text of macro {@code i}. */
	static String text(int i) {
		var list = MobCounterConfig.get().macros;
		return i < list.size() ? list.get(i) : "";
	}

	static void setText(int i, String text) {
		var list = MobCounterConfig.get().macros;
		while (list.size() <= i) list.add("");
		list.set(i, text);
	}

	/** The world or server you are in now (null on the title screen): which per-world macros apply. */
	static @Nullable String worldKey(Minecraft client) {
		return client.level == null ? null : ChestTracker.worldKey(client);
	}

	/** A name for the world or server you are in, to show in the settings. */
	static String worldName(Minecraft client) {
		if (client.getSingleplayerServer() != null) return client.getSingleplayerServer().getWorldData().getLevelName();
		var server = client.getCurrentServer();
		return server != null ? server.name : "?";
	}

	/** This world's own text of macro {@code i} ("" = uses the all-worlds text). */
	static String worldText(String world, int i) {
		var wm = MobCounterConfig.get().worldMacros.get(world);
		return wm != null && i < wm.macros.size() ? wm.macros.get(i) : "";
	}

	static void setWorldText(String world, String name, int i, String text) {
		var all = MobCounterConfig.get().worldMacros;
		var wm = all.computeIfAbsent(world, k -> new MobCounterConfig.WorldMacros());
		wm.name = name;
		while (wm.macros.size() <= i) wm.macros.add("");
		wm.macros.set(i, text);
		// A world whose macros are all empty again is removed, so the config doesn't fill up.
		if (wm.macros.stream().allMatch(String::isBlank)) all.remove(world);
	}

	/** What macro {@code i} sends here: this world's text if it has one, else the all-worlds text. */
	static String effectiveText(Minecraft client, int i) {
		String world = worldKey(client);
		if (world != null) {
			String own = worldText(world, i);
			if (!own.isBlank()) return own;
		}
		return text(i);
	}

	static void tick(Minecraft client) {
		for (int i = 0; i < COUNT; i++) {
			while (KeyCombos.consume(KEYS[i])) {
				if (GameCompat.screen() == null) run(client, i);
			}
		}
	}

	static void run(Minecraft client, int i) {
		var connection = client.getConnection();
		if (connection == null || client.player == null) return;
		String all = effectiveText(client, i).trim();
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
