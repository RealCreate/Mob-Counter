package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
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

		// No default key: M (the old default) also opens Xaero's World Map and other mods' maps.
		toggleKey = register("key.mobcounter.toggle", category);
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

		// The counter and the info panel are drawn just before the player list, so holding Tab covers them.
		HudElementRegistry.attachElementBefore(VanillaHudElements.PLAYER_LIST,
				Identifier.fromNamespaceAndPath(MOD_ID, "mob_list"), MobListHud::extract);
		// Tracers and boxes go underneath the rest of the HUD (crosshair, hotbar, chat).
		HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath(MOD_ID, "esp"), MobEsp::extractHud);
		HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath(MOD_ID, "marker"), Marker::extractHud);
		HudElementRegistry.attachElementBefore(VanillaHudElements.PLAYER_LIST,
				Identifier.fromNamespaceAndPath(MOD_ID, "info_panel"), InfoPanel::extract);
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
			Marker.clear();
		});
	}

	/** A key with no default key; the player can set one in the settings or in Controls. */
	private static KeyMapping register(String name, KeyMapping.Category category) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping(name, InputConstants.UNKNOWN.getValue(), category));
	}

	/** Info-panel mods that draw the same kind of panel in the same place. */
	private static final String[] OTHER_PANEL_MODS = {"jade", "wthit", "waila"};
	/** True once the key clash check has run in this game session (it runs once per game start). */
	private static boolean keysChecked;

	/**
	 * Chat messages shown when joining a world: a hint for new players (the counter starts hidden), warnings
	 * about keys that clash with other mods, notes about settings changed to fit other mods, and a note if the
	 * config file had to be repaired.
	 */
	private static void showStartupMessages(Minecraft client, MobCounterConfig cfg) {
		String problem = MobCounterConfig.takeLoadProblem();
		if (problem != null) {
			client.player.sendSystemMessage(Component.translatable("mobcounter.msg.config_problem", problem)
					.withStyle(ChatFormatting.YELLOW));
		}
		if (!cfg.toggleKeyChecked) {
			// Older versions put the toggle on M by default, which Xaero's World Map (and others) also use.
			cfg.toggleKeyChecked = true;
			MobCounterConfig.save();
			if ("key.keyboard.m".equals(toggleKey.saveString()) && !Ui.conflicts(toggleKey).isEmpty()) {
				List<Component> clash = Ui.conflicts(toggleKey);
				toggleKey.setKey(InputConstants.UNKNOWN);
				KeyMapping.resetMapping();
				client.options.save();
				client.player.sendSystemMessage(Component.translatable("mobcounter.msg.key_moved",
						ComponentUtils.formatList(clash, Component.literal(", "))).withStyle(ChatFormatting.YELLOW));
			}
		}
		if (!cfg.otherPanelChecked) {
			for (String mod : OTHER_PANEL_MODS) {
				var container = FabricLoader.getInstance().getModContainer(mod);
				if (container.isEmpty()) continue;
				cfg.otherPanelChecked = true;
				if (cfg.infoPanel) {
					cfg.infoPanel = false;
					client.player.sendSystemMessage(Component.translatable("mobcounter.msg.panel_off",
							container.get().getMetadata().getName()).withStyle(ChatFormatting.YELLOW));
				}
				MobCounterConfig.save();
				break;
			}
		}
		if (!cfg.welcomeShown) {
			cfg.welcomeShown = true;
			MobCounterConfig.save();
			if (!cfg.enabled) {
				client.player.sendSystemMessage(toggleKey.isUnbound() && KeyCombos.comboFor(toggleKey) == null
						? Component.translatable("mobcounter.msg.welcome_no_key")
						: Component.translatable("mobcounter.msg.welcome",
								KeyCombos.describe(toggleKey).withStyle(ChatFormatting.YELLOW)));
			}
		}
		if (!keysChecked) {
			// Every game start (not only the first one ever): a mod installed later can take one of our keys.
			keysChecked = true;
			for (KeyMapping key : new KeyMapping[]{toggleKey, settingsKey, espKey, entitiesKey, infoKey, spawnKey, lagKey, profileKey, chestKey}) {
				List<Component> clash = Ui.conflicts(key);
				if (clash.isEmpty()) continue;
				client.player.sendSystemMessage(Component.translatable("mobcounter.msg.key_clash",
						key.getTranslatedKeyMessage(), Component.translatable(key.getName()),
						ComponentUtils.formatList(clash, Component.literal(", "))).withStyle(ChatFormatting.YELLOW));
			}
		}
	}

	private static void overlay(Minecraft client, String key) {
		if (client.player != null) client.player.sendOverlayMessage(Component.translatable(key));
	}

	private static void onTick(Minecraft client) {
		MobCounterConfig cfg = MobCounterConfig.get();
		KeyCombos.poll(client);
		while (KeyCombos.consume(toggleKey)) {
			cfg.enabled = !cfg.enabled;
			MobCounterConfig.save();
			MobScanner.clear();
			if (client.player != null) {
				client.player.sendOverlayMessage(Component.translatable(cfg.enabled ? "mobcounter.msg.on" : "mobcounter.msg.off"));
			}
		}
		while (KeyCombos.consume(espKey)) {
			cfg.espEnabled = !cfg.espEnabled;
			MobCounterConfig.save();
			MobScanner.forceRescan();
			if (client.player != null) {
				client.player.sendOverlayMessage(Component.translatable(cfg.espEnabled ? "mobcounter.msg.esp_on" : "mobcounter.msg.esp_off"));
			}
		}
		while (KeyCombos.consume(entitiesKey)) {
			cfg.renderEntities = !cfg.renderEntities;
			MobCounterConfig.save();
			if (client.player != null) {
				client.player.sendOverlayMessage(Component.translatable(cfg.renderEntities ? "mobcounter.msg.entities_on" : "mobcounter.msg.entities_off"));
			}
		}
		while (KeyCombos.consume(infoKey)) {
			cfg.infoPanel = !cfg.infoPanel;
			MobCounterConfig.save();
			overlay(client, cfg.infoPanel ? "mobcounter.msg.info_on" : "mobcounter.msg.info_off");
		}
		while (KeyCombos.consume(spawnKey)) {
			cfg.spawnSpots = !cfg.spawnSpots;
			MobCounterConfig.save();
			SpawnSpots.clear();
			overlay(client, cfg.spawnSpots ? "mobcounter.msg.spawn_on" : "mobcounter.msg.spawn_off");
		}
		while (KeyCombos.consume(lagKey)) {
			if (client.level != null) client.gui.setScreen(new LagFinderScreen(null));
		}
		while (KeyCombos.consume(profileKey)) {
			String name = MobCounterConfig.nextProfile();
			cfg = MobCounterConfig.get();
			MobScanner.clear();
			SpawnSpots.clear();
			if (client.player != null) {
				client.player.sendOverlayMessage(Component.translatable("mobcounter.msg.profile", name));
			}
		}
		while (KeyCombos.consume(chestKey)) {
			if (client.level != null) client.gui.setScreen(ChestSearchScreen.forSearching(null));
		}
		while (KeyCombos.consume(settingsKey)) {
			client.gui.setScreen(new MainMenuScreen(null));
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
