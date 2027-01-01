package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback;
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
	static KeyMapping fullbrightKey;
	static KeyMapping xrayKey;
	static KeyMapping freecamKey;
	static KeyMapping autofishKey;
	static KeyMapping autoclickKey;
	static KeyMapping autobrewKey;
	static KeyMapping brewRunKey;
	static KeyMapping brewScreenKey;
	static KeyMapping sortKey;
	static KeyMapping layoutKey;
	static KeyMapping sortColumnsKey;
	static KeyMapping sortRowsKey;
	static KeyMapping moveMatchingKey;
	static KeyMapping moveAllKey;
	static KeyMapping throwKey;
	static KeyMapping lockKey;
	static KeyMapping craftAllKey;
	static KeyMapping moverKey;
	static KeyMapping nextGearKey;
	/** Put on gear set 1, 2 and 3. */
	static final KeyMapping[] GEAR_KEYS = new KeyMapping[3];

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
		fullbrightKey = register("key.mobcounter.fullbright", category);
		xrayKey = register("key.mobcounter.xray", category);
		freecamKey = register("key.mobcounter.freecam", category);
		autofishKey = register("key.mobcounter.autofish", category);
		autoclickKey = register("key.mobcounter.autoclick", category);
		autobrewKey = register("key.mobcounter.autobrew", category);
		brewRunKey = register("key.mobcounter.brew_run", category);
		brewScreenKey = register("key.mobcounter.brew_screen", category);
		sortKey = register("key.mobcounter.sort", category);
		layoutKey = register("key.mobcounter.layout", category);
		sortColumnsKey = register("key.mobcounter.sort_columns", category);
		sortRowsKey = register("key.mobcounter.sort_rows", category);
		moveMatchingKey = register("key.mobcounter.move_matching", category);
		moveAllKey = register("key.mobcounter.move_all", category);
		throwKey = register("key.mobcounter.throw_matching", category);
		lockKey = register("key.mobcounter.lock_slot", category);
		craftAllKey = register("key.mobcounter.craft_all", category);
		moverKey = register("key.mobcounter.item_mover", category);
		nextGearKey = register("key.mobcounter.next_gear", category);
		for (int i = 0; i < GEAR_KEYS.length; i++) GEAR_KEYS[i] = register("key.mobcounter.gear" + (i + 1), category);
		Macros.register(category);
		settingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.mobcounter.settings", InputConstants.UNKNOWN.getValue(), category));

		ClientTickEvents.START_CLIENT_TICK.register(SlotLocks::beforeKeys);
		ClientTickEvents.START_CLIENT_TICK.register(QuickCraft::tick);
		ClientTickEvents.END_CLIENT_TICK.register(MobCounterClient::onTick);

		// The counter and the info panel are drawn just before the player list, so holding Tab covers them.
		// The parchments of Living Seasons slide in at the sides after the hotbar is drawn: the counter goes under them.
		HudElementRegistry.attachElementBefore(LivingSeasons.LOADED ? VanillaHudElements.HOTBAR : VanillaHudElements.PLAYER_LIST,
				Identifier.fromNamespaceAndPath(MOD_ID, "mob_list"), UiCompat.hud(MobListHud::extract));
		// Tracers and boxes go underneath the rest of the HUD (crosshair, hotbar, chat).
		HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath(MOD_ID, "esp"), UiCompat.hud(MobEsp::extractHud));
		HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath(MOD_ID, "marker"), UiCompat.hud(Marker::extractHud));
		HudElementRegistry.attachElementBefore(VanillaHudElements.PLAYER_LIST,
				Identifier.fromNamespaceAndPath(MOD_ID, "info_panel"), UiCompat.hud(InfoPanel::extract));
		HudElementRegistry.attachElementBefore(VanillaHudElements.PLAYER_LIST,
				Identifier.fromNamespaceAndPath(MOD_ID, "autoclicker"), UiCompat.hud(AutoClicker.HUD));
		// Spawn spots and the marker box are drawn in the world itself.
		LevelRenderEvents.END_EXTRACTION.register(WorldOverlay::onEndExtraction);
		// Shulker box preview: the grid drawn in the tooltip.
		ClientTooltipComponentCallback.EVENT.register(data ->
				data instanceof ShulkerPreview.Data d ? new ShulkerPreview.Grid(d) : null);

		// Choosing the lever and stands of a brewing run (first, so nothing else sees that click).
		UseBlockCallback.EVENT.register((player, level, hand, hit) ->
				level.isClientSide() ? BrewRun.onUseBlock(hit.getBlockPos()) : InteractionResult.PASS);
		// Chest tracker: notice which block was right-clicked, then watch the container screen that opens.
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide()) ChestTracker.onUseBlock(hit.getBlockPos());
			return InteractionResult.PASS;
		});
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (screen instanceof AbstractContainerScreen<?> container) {
				ChestTracker.onScreenOpened(client, container);
				ItemMover.onScreenOpened(container);
				ScreenEvents.remove(screen).register(s -> {
					ChestTracker.onScreenClosed(client, container);
					SlotLocks.onScreenClosed();
				});
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			// When the connection is lost this can come from the network thread.
			if (client.isSameThread()) onDisconnect(client);
			else client.execute(() -> onDisconnect(client));
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ChestTracker.onStopping());

		// The list of mods in the settings of MiniHUD, Tweakeroo and so on.
		if (FabricLoader.getInstance().isModLoaded("malilib")) {
			try {
				MaLiLibMenu.register();
			} catch (LinkageError | RuntimeException e) {
				LOGGER.warn("Can't add Mob Counter to the list of mods of this version of MaLiLib", e);
			}
		}
	}

	private static void onDisconnect(Minecraft client) {
		ChestTracker.onDisconnect();
		ChestHighlights.clear();
		Marker.clear();
		BrewRun.stop(client);
		Freecam.stop(client);
		AutoClicker.stop(client);
		Xray.clear();
		SeedOres.clear();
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
			for (KeyMapping key : allKeys()) {
				List<Component> clash = Ui.conflicts(key);
				if (clash.isEmpty()) continue;
				client.player.sendSystemMessage(Component.translatable("mobcounter.msg.key_clash",
						key.getTranslatedKeyMessage(), Component.translatable(key.getName()),
						ComponentUtils.formatList(clash, Component.literal(", "))).withStyle(ChatFormatting.YELLOW));
			}
		}
	}

	/** Every Mob Counter key, for the clash check. */
	static List<KeyMapping> allKeys() {
		List<KeyMapping> keys = new java.util.ArrayList<>(List.of(toggleKey, settingsKey, espKey, entitiesKey, infoKey, spawnKey,
				lagKey, profileKey, chestKey, fullbrightKey, xrayKey, freecamKey, autofishKey, autoclickKey, autobrewKey, sortKey, layoutKey));
		keys.addAll(List.of(sortColumnsKey, sortRowsKey, moveMatchingKey, moveAllKey, throwKey, lockKey, craftAllKey, moverKey, nextGearKey));
		keys.addAll(List.of(brewRunKey, brewScreenKey));
		keys.addAll(List.of(GEAR_KEYS));
		keys.addAll(List.of(Macros.KEYS));
		return keys;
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
			if (client.level != null) GameCompat.setScreen(new LagFinderScreen(null));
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
			if (client.level != null) GameCompat.setScreen(ChestSearchScreen.forSearching(null));
		}
		while (KeyCombos.consume(fullbrightKey)) {
			Visuals.toggleFullbright(client);
		}
		while (KeyCombos.consume(xrayKey)) {
			cfg.xray = !cfg.xray;
			Xray.changed();
			overlay(client, cfg.xray ? "mobcounter.msg.xray_on" : "mobcounter.msg.xray_off");
		}
		while (KeyCombos.consume(freecamKey)) {
			Freecam.toggle(client);
		}
		while (KeyCombos.consume(autofishKey)) {
			cfg.autofish = !cfg.autofish;
			MobCounterConfig.save();
			overlay(client, cfg.autofish ? "mobcounter.msg.autofish_on" : "mobcounter.msg.autofish_off");
		}
		while (KeyCombos.consume(autoclickKey)) {
			AutoClicker.toggle(client);
		}
		while (KeyCombos.consume(autobrewKey)) {
			cfg.autoBrew = !cfg.autoBrew;
			MobCounterConfig.save();
			overlay(client, cfg.autoBrew ? "mobcounter.msg.autobrew_on" : "mobcounter.msg.autobrew_off");
		}
		while (KeyCombos.consume(brewRunKey)) {
			if (GameCompat.screen() == null || BrewRun.running()) BrewRun.toggle(client);
		}
		while (KeyCombos.consume(brewScreenKey)) {
			if (client.level != null) GameCompat.setScreen(new BrewScreen(null));
		}
		// In an inventory these are handled by the screen (InventoryTools.onKey); here: no screen open.
		while (KeyCombos.consume(sortKey)) {
			if (GameCompat.screen() == null) InventoryTools.sortOwnInventory(client);
		}
		while (KeyCombos.consume(layoutKey)) {
			if (GameCompat.screen() == null) InventoryTools.arrange(client);
		}
		while (KeyCombos.consume(sortColumnsKey)) {
			if (GameCompat.screen() == null) InventoryTools.sortOwnInventory(client, InventoryTools.Shape.COLUMNS);
		}
		while (KeyCombos.consume(sortRowsKey)) {
			if (GameCompat.screen() == null) InventoryTools.sortOwnInventory(client, InventoryTools.Shape.ROWS);
		}
		while (KeyCombos.consume(nextGearKey)) {
			if (GameCompat.screen() == null) InventoryTools.nextGearSet(client);
		}
		for (int i = 0; i < GEAR_KEYS.length; i++) {
			while (KeyCombos.consume(GEAR_KEYS[i])) {
				if (GameCompat.screen() == null) InventoryTools.putOnGearSet(client, i + 1);
			}
		}
		Macros.tick(client);
		while (KeyCombos.consume(settingsKey)) {
			GameCompat.setScreen(new ConfigScreen(null));
		}

		if (client.player != null) {
			showStartupMessages(client, cfg);
		}

		SpawnSpots.tick(client);
		Marker.tick(client);
		ChestTracker.tick(client);
		ChestHighlights.tick(client);
		XaeroBridge.tick(client);
		Xray.tick(client);
		SeedOres.tick(client);
		Freecam.tick(client);
		AutoFish.tick(client);
		AutoClicker.tick(client);
		BrewRun.tick(client);
		AutoBrew.tick(client);
		CraftHelper.tick(client);
		TradeHelper.tick(client);
		AutoRefill.tick(client);
		SlotLocks.tick(client);
		GhostCursor.tick(client);

		if (cfg.enabled || cfg.espEnabled || cfg.hasAlerts() || GameCompat.screen() instanceof HudPositionScreen) {
			MobScanner.tick(client);
		} else {
			MobEsp.clear();
		}
	}
}
