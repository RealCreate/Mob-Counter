package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.InteractionResult;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

public class MobCounterClient implements ClientModInitializer {
	public static final String MOD_ID = "mobcounter";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	static KeyMapping toggleKey;
	static KeyMapping settingsKey;
	static KeyMapping espKey;
	static KeyMapping entitiesKey;
	static KeyMapping infoKey;
	static KeyMapping spawnKey;
	static KeyMapping lagKey;
	static KeyMapping profileKey;
	static KeyMapping chestKey;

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
		entitiesKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mobcounter.entities", InputConstants.UNKNOWN.getValue(), category));
		infoKey = register("key.mobcounter.info", category);
		spawnKey = register("key.mobcounter.spawn", category);
		lagKey = register("key.mobcounter.lag", category);
		profileKey = register("key.mobcounter.profile", category);
		chestKey = register("key.mobcounter.chests", category);
		settingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mobcounter.settings", InputConstants.UNKNOWN.getValue(), category));

		ClientTickEvents.END_CLIENT_TICK.register(MobCounterClient::onTick);

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "mob_list"), MobListHud::extract);
		// Tracers and boxes go underneath the rest of the HUD (crosshair, hotbar, chat).
		HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath(MOD_ID, "esp"), MobEsp::extractHud);
		HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath(MOD_ID, "marker"), Marker::extractHud);
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "info_panel"), InfoPanel::extract);
		// Spawn spots and the marker box are drawn in the world itself.
		LevelRenderEvents.END_EXTRACTION.register(WorldOverlay::onEndExtraction);

		// Chest tracker: notice which block was right-clicked, then watch the container screen that opens.
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide()) ChestTracker.onUseBlock(hit.getBlockPos());
			return InteractionResult.PASS;
		});
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (screen instanceof AbstractContainerScreen<?> container) {
				ChestTracker.onScreenOpened(client, container);
				ScreenEvents.remove(screen).register(s -> ChestTracker.onScreenClosed(client, container));
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			ChestTracker.onDisconnect();
			ChestHighlights.clear();
		});
	}

	/** A key with no default key; the player can set one in the settings or in Controls. */
	private static KeyMapping register(String name, KeyMapping.Category category) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping(name, InputConstants.UNKNOWN.getValue(), category));
	}

	private static int keyCode(String name) {
		try {
			return InputConstants.getKey(name).getValue();
		} catch (RuntimeException e) {
			return InputConstants.UNKNOWN.getValue();
		}
	}

	/**
	 * Chat messages shown once in a world: a hint for new players (the counter starts hidden), a warning if the
	 * toggle key clashes with another mod, and a note if the config file had to be repaired.
	 */
	private static void showStartupMessages(Minecraft client, MobCounterConfig cfg) {
		String problem = MobCounterConfig.takeLoadProblem();
		if (problem != null) {
			client.player.sendSystemMessage(Component.translatable("mobcounter.msg.config_problem", problem)
					.withStyle(ChatFormatting.YELLOW));
		}
		if (!cfg.welcomeShown) {
			cfg.welcomeShown = true;
			MobCounterConfig.save();
			if (!cfg.enabled) {
				Component key = toggleKey.isUnbound()
						? Component.translatable("mobcounter.msg.no_key")
						: toggleKey.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.YELLOW);
				client.player.sendSystemMessage(Component.translatable("mobcounter.msg.welcome", key));
			}
			List<Component> clash = Ui.conflicts(toggleKey);
			if (!clash.isEmpty()) {
				client.player.sendSystemMessage(Component.translatable("mobcounter.msg.key_clash",
						toggleKey.getTranslatedKeyMessage(), ComponentUtils.formatList(clash, Component.literal(", ")))
						.withStyle(ChatFormatting.YELLOW));
			}
		}
	}

	private static void overlay(Minecraft client, String key) {
		if (client.player != null) client.player.sendOverlayMessage(Component.translatable(key));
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
		while (entitiesKey.consumeClick()) {
			cfg.renderEntities = !cfg.renderEntities;
			MobCounterConfig.save();
			if (client.player != null) {
				client.player.sendOverlayMessage(Component.translatable(cfg.renderEntities ? "mobcounter.msg.entities_on" : "mobcounter.msg.entities_off"));
			}
		}
		while (infoKey.consumeClick()) {
			cfg.infoPanel = !cfg.infoPanel;
			MobCounterConfig.save();
			overlay(client, cfg.infoPanel ? "mobcounter.msg.info_on" : "mobcounter.msg.info_off");
		}
		while (spawnKey.consumeClick()) {
			cfg.spawnSpots = !cfg.spawnSpots;
			MobCounterConfig.save();
			SpawnSpots.clear();
			overlay(client, cfg.spawnSpots ? "mobcounter.msg.spawn_on" : "mobcounter.msg.spawn_off");
		}
		while (lagKey.consumeClick()) {
			if (client.level != null) client.gui.setScreen(new LagFinderScreen(null));
		}
		while (profileKey.consumeClick()) {
			String name = MobCounterConfig.nextProfile();
			cfg = MobCounterConfig.get();
			MobScanner.clear();
			SpawnSpots.clear();
			if (client.player != null) {
				client.player.sendOverlayMessage(Component.translatable("mobcounter.msg.profile", name));
			}
		}
		while (chestKey.consumeClick()) {
			if (client.level != null) client.gui.setScreen(new ChestSearchScreen(null));
		}
		while (settingsKey.consumeClick()) {
			client.gui.setScreen(new SettingsScreen(null));
		}

		if (client.player != null) {
			showStartupMessages(client, cfg);
		}

		SpawnSpots.tick(client);
		Marker.tick(client);
		ChestTracker.tick(client);
		ChestHighlights.tick(client);
		XaeroBridge.tick(client);

		if (cfg.enabled || cfg.espEnabled || cfg.hasAlerts() || client.gui.screen() instanceof HudPositionScreen) {
			MobScanner.tick(client);
		} else {
			MobEsp.clear();
		}
	}
}
