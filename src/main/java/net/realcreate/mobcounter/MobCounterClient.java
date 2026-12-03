package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class MobCounterClient implements ClientModInitializer {
	public static final String MOD_ID = "mobcounter";

	/** Scan radii (in blocks) that the "cycle range" key steps through. */
	static final int[] RANGES = {16, 32, 64, 128};

	static boolean enabled = false;
	static int rangeIndex = 1; // 32 blocks
	static boolean grouped = false;

	private static KeyMapping toggleKey;
	private static KeyMapping rangeKey;
	private static KeyMapping modeKey;

	static int range() {
		return RANGES[rangeIndex];
	}

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

		// Key codes differ between 26.2 (GLFW) and 26.3 (SDL), so look keys up by name at runtime
		// instead of using compile-time constants. This keeps one jar working on both versions.
		toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mobcounter.toggle", keyCode("key.keyboard.m"), category));
		rangeKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mobcounter.range", InputConstants.UNKNOWN.getValue(), category));
		modeKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mobcounter.mode", InputConstants.UNKNOWN.getValue(), category));

		ClientTickEvents.END_CLIENT_TICK.register(MobCounterClient::onTick);

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "mob_list"), MobListHud::extract);
	}

	private static int keyCode(String name) {
		try {
			return InputConstants.getKey(name).getValue();
		} catch (RuntimeException e) {
			return InputConstants.UNKNOWN.getValue();
		}
	}

	private static void onTick(Minecraft client) {
		while (toggleKey.consumeClick()) {
			enabled = !enabled;
			MobScanner.clear();
			notify(client, Component.translatable(enabled ? "mobcounter.msg.on" : "mobcounter.msg.off"));
		}
		while (rangeKey.consumeClick()) {
			rangeIndex = (rangeIndex + 1) % RANGES.length;
			MobScanner.forceRescan();
			notify(client, Component.translatable("mobcounter.msg.range", range()));
		}
		while (modeKey.consumeClick()) {
			grouped = !grouped;
			notify(client, Component.translatable(grouped ? "mobcounter.msg.grouped" : "mobcounter.msg.individual"));
		}

		if (enabled) {
			MobScanner.tick(client);
		}
	}

	private static void notify(Minecraft client, Component message) {
		if (client.player != null) {
			client.player.sendOverlayMessage(message);
		}
	}
}
