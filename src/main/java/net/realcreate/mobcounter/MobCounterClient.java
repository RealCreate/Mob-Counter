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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MobCounterClient implements ClientModInitializer {
	public static final String MOD_ID = "mobcounter";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	static KeyMapping toggleKey;
	static KeyMapping settingsKey;
	static KeyMapping espKey;

	@Override
	public void onInitializeClient() {
		MobCounterConfig.load();

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

		// Key codes differ between 26.2 (GLFW) and 26.3 (SDL), so look keys up by name at runtime
		// instead of using compile-time constants. This keeps one jar working on both versions.
		toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mobcounter.toggle", keyCode("key.keyboard.m"), category));
		espKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mobcounter.esp", InputConstants.UNKNOWN.getValue(), category));
		settingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mobcounter.settings", InputConstants.UNKNOWN.getValue(), category));

		ClientTickEvents.END_CLIENT_TICK.register(MobCounterClient::onTick);

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "mob_list"), MobListHud::extract);
		// Tracers and boxes go underneath the rest of the HUD (crosshair, hotbar, chat).
		HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath(MOD_ID, "esp"), MobEsp::extractHud);
	}

	private static int keyCode(String name) {
		try {
			return InputConstants.getKey(name).getValue();
		} catch (RuntimeException e) {
			return InputConstants.UNKNOWN.getValue();
		}
	}

	private static void onTick(Minecraft client) {
		MobCounterConfig cfg = MobCounterConfig.get();
		while (toggleKey.consumeClick()) {
			cfg.enabled = !cfg.enabled;
			MobCounterConfig.save();
			MobScanner.clear();
			if (client.player != null) {
				client.player.sendOverlayMessage(Component.translatable(cfg.enabled ? "mobcounter.msg.on" : "mobcounter.msg.off"));
			}
		}
		while (espKey.consumeClick()) {
			cfg.espEnabled = !cfg.espEnabled;
			MobCounterConfig.save();
			MobScanner.forceRescan();
			if (client.player != null) {
				client.player.sendOverlayMessage(Component.translatable(cfg.espEnabled ? "mobcounter.msg.esp_on" : "mobcounter.msg.esp_off"));
			}
		}
		while (settingsKey.consumeClick()) {
			client.gui.setScreen(new SettingsScreen(null));
		}

		if (cfg.enabled || cfg.espEnabled || client.gui.screen() instanceof HudPositionScreen) {
			MobScanner.tick(client);
		} else {
			MobEsp.clear();
		}
	}
}
