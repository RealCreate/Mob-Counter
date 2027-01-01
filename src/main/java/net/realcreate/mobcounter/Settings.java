package net.realcreate.mobcounter;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

import static net.realcreate.mobcounter.ConfigScreen.Tab.*;
import static net.realcreate.mobcounter.Setting.*;

/**
 * Every row of the settings screen, in the order they are shown.
 *
 * <p>To add a setting: a public field in {@link MobCounterConfig}, one line here, and its name (and {@code .tip}) in
 * en_us.json as {@code mobcounter.set.<id>}. Nothing else: layout, saving, search and RESET work by themselves. For example
 * <pre>add(toggle(INVENTORY, "sort_hotbar", c -&gt; c.sortHotbar, (c, v) -&gt; c.sortHotbar = v).when(c -&gt; c.sortButtons));</pre>
 * A key belonging to a setting goes in the same row with {@code .key(...)}; a key on its own is a {@link Setting#hotkey}.
 */
final class Settings {
	private static final List<Setting> ALL_SETTINGS = new ArrayList<>();
	/** The reset row's leftovers: how many containers "Import old lists" added (-1: not used). */
	private static int imported = -1;

	private Settings() {}

	static List<Setting> all() {
		if (ALL_SETTINGS.isEmpty()) {
			general();
			mobs();
			esp();
			chests();
			info();
			visuals();
			xray();
			inventory();
			utilities();
			macroKeys();
		}
		return ALL_SETTINGS;
	}

	private static void add(Setting setting) {
		ALL_SETTINGS.add(setting);
	}

	private static void general() {
		int[] themes = range(0, Theme.values().length - 1, 1);
		add(choice(GENERAL, "theme", themes, c -> c.settingsTheme, (c, v) -> c.settingsTheme = v, v -> Theme.values()[v].label()));
		add(hotkey(GENERAL, "settings_key", MobCounterClient.settingsKey));
		add(action(GENERAL, "profile", () -> Component.literal(MobCounterConfig.get().activeProfile), s -> {
			MobCounterConfig.nextProfile();
			s.afterProfileChange();
		}).key(MobCounterClient.profileKey));
		add(action(GENERAL, "profile_new", text("mobcounter.features.profile_new"), s -> GameCompat.setScreen(new ProfileNameScreen(s))));
		add(action(GENERAL, "profile_delete", text("mobcounter.features.profile_delete"), Settings::confirmDeleteProfile)
				.when(c -> c.profileNames().size() > 1));
	}

	private static void mobs() {
		add(toggle(MOBS, "counter", c -> c.enabled, (c, v) -> c.enabled = v).key(MobCounterClient.toggleKey).onChange(MobScanner::clear));
		add(choice(MOBS, "counter_range", MobCounterConfig.RANGES, c -> c.range, (c, v) -> c.range = v, BLOCKS).onChange(MobScanner::forceRescan));
		add(action(MOBS, "counter_move", text("mobcounter.config.move"), s -> GameCompat.setScreen(new HudPositionScreen(s))));
		add(toggle(MOBS, "heads", c -> c.showHeads, (c, v) -> c.showHeads = v));
		add(toggle(MOBS, "names", c -> c.showNames, (c, v) -> c.showNames = v));
		add(toggle(MOBS, "background", c -> c.showBackground, (c, v) -> c.showBackground = v));
		add(toggle(MOBS, "babies", c -> c.splitBabies, (c, v) -> c.splitBabies = v).onChange(MobScanner::forceRescan));
		add(toggle(MOBS, "compact", c -> c.compact, (c, v) -> c.compact = v));
		add(toggle(MOBS, "chunk_line", c -> c.showChunkCount, (c, v) -> c.showChunkCount = v).onChange(MobScanner::forceRescan));
		add(colour(MOBS, "colour_title", c -> c.titleColor, (c, v) -> c.titleColor = v));
		for (MobKind kind : MobKind.values()) {
			add(colour(MOBS, "colour_" + kind.id, c -> c.colorString(kind), (c, v) -> c.setColorString(kind, v)));
		}
		add(toggle(MOBS, "alerts", c -> c.alertsEnabled, (c, v) -> c.alertsEnabled = v).onChange(MobScanner::forceRescan));
		add(toggle(MOBS, "alert_sound", c -> c.alertSound, (c, v) -> c.alertSound = v).when(c -> c.alertsEnabled));
		add(choice(MOBS, "alert_range", MobCounterConfig.ALERT_RANGES, c -> c.alertRange, (c, v) -> c.alertRange = v, BLOCKS)
				.when(c -> c.alertsEnabled).onChange(MobScanner::forceRescan));
		add(action(MOBS, "alert_mobs", text("mobcounter.config.choose"), s -> GameCompat.setScreen(new EspSettingsScreen(s))));
		add(toggle(MOBS, "entities", c -> c.renderEntities, (c, v) -> c.renderEntities = v).key(MobCounterClient.entitiesKey));
		add(action(MOBS, "reset_counter", text("mobcounter.settings.reset"), Settings::confirmReset));
	}

	private static void esp() {
		add(toggle(ESP, "esp", c -> c.espEnabled, (c, v) -> c.espEnabled = v).key(MobCounterClient.espKey).onChange(MobScanner::forceRescan));
		add(toggle(ESP, "esp_outline", c -> c.espOutline, (c, v) -> c.espOutline = v));
		add(toggle(ESP, "esp_tracers", c -> c.espTracers, (c, v) -> c.espTracers = v));
		add(toggle(ESP, "esp_boxes", c -> c.espBoxes, (c, v) -> c.espBoxes = v));
		add(choice(ESP, "esp_range", MobCounterConfig.ESP_RANGES, c -> c.espRange, (c, v) -> c.espRange = v, BLOCKS).onChange(MobScanner::forceRescan));
		add(number(ESP, "esp_line_width", range(1, 3, 1), c -> c.espLineWidth, (c, v) -> c.espLineWidth = v, PLAIN));
		for (MobKind kind : MobKind.values()) {
			add(toggle(ESP, "esp_" + kind.id, c -> c.espForKind(kind), (c, v) -> c.setEspForKind(kind, v)).onChange(MobScanner::forceRescan));
		}
		add(action(ESP, "esp_mobs", text("mobcounter.config.choose"), s -> GameCompat.setScreen(new EspSettingsScreen(s))));
	}

	private static void chests() {
		Minecraft mc = Minecraft.getInstance();
		add(action(CHESTS, "chest_open", text("mobcounter.config.open"), s -> GameCompat.setScreen(ChestSearchScreen.forSearching(s)))
				.key(MobCounterClient.chestKey));
		add(toggle(CHESTS, "chest_tracking", c -> c.chestTracker, (c, v) -> c.chestTracker = v));
		// 5 s to 10 min, and at the end of the slider 0: until cleared.
		int[] seconds = java.util.Arrays.copyOf(range(MobCounterConfig.HIGHLIGHT_MIN, MobCounterConfig.HIGHLIGHT_MAX, MobCounterConfig.HIGHLIGHT_STEP),
				(MobCounterConfig.HIGHLIGHT_MAX - MobCounterConfig.HIGHLIGHT_MIN) / MobCounterConfig.HIGHLIGHT_STEP + 2);
		seconds[seconds.length - 1] = MobCounterConfig.HIGHLIGHT_FOREVER;
		add(number(CHESTS, "chest_highlight", seconds, c -> c.chestHighlightSeconds, (c, v) -> c.chestHighlightSeconds = v, Settings::duration));
		add(colour(CHESTS, "chest_colour", c -> c.chestHighlightColor, (c, v) -> c.chestHighlightColor = v)
				.onChange(() -> ChestHighlights.refreshTracer(mc)));
		add(choice(CHESTS, "chest_tracer", range(MobCounterConfig.TRACER_NEAREST, MobCounterConfig.TRACER_FEWEST, 1), c -> c.chestTracerTarget,
				(c, v) -> c.chestTracerTarget = v, options("mobcounter.chests.tracer.")).onChange(() -> ChestHighlights.refreshTracer(mc)));
		add(choice(CHESTS, "chest_xaero", range(MobCounterConfig.XAERO_OFF, MobCounterConfig.XAERO_ALL, 1), c -> c.chestXaero,
				(c, v) -> c.chestXaero = v, options("mobcounter.chests.xaero.")).when(c -> XaeroBridge.PRESENT)
				.onChange(() -> XaeroBridge.showFound(ChestHighlights.entries())));
		// Lists saved by older versions under a server address (see ChestTracker.adoptLegacy).
		add(action(CHESTS, "chest_import", () -> imported >= 0 ? Component.translatable("mobcounter.chests.import.done", imported)
				: Component.translatable("mobcounter.chests.import", ChestTracker.legacyCount(mc.level)),
				s -> imported = ChestTracker.adoptLegacy(mc.level, true))
				.shownIf(() -> mc.level != null && ChestTracker.worldKey(mc).startsWith(ChestTracker.WORLD_PREFIX) && ChestTracker.legacyCount(mc.level) > 0));
		add(action(CHESTS, "chest_folder", text("mobcounter.chests.folder"), s -> Ui.openFolder(ChestTracker.folder())));
		add(action(CHESTS, "chest_forget", text("mobcounter.chests.forget"), s -> confirm(s, "mobcounter.chests.forget", null, ChestTracker::forgetAll)));
	}

	private static void info() {
		add(toggle(INFO, "info", c -> c.infoPanel, (c, v) -> c.infoPanel = v).key(MobCounterClient.infoKey));
		add(toggle(INFO, "info_mod", c -> c.infoShowMod, (c, v) -> c.infoShowMod = v));
		add(number(INFO, "info_size", range(50, 150, 5), c -> Math.round(c.infoScale * 100),
				(c, v) -> c.infoScale = MobCounterConfig.roundInfoScale(v / 100f), v -> Component.literal(v + "%")));
		add(choice(INFO, "info_boss", range(MobCounterConfig.BOSS_BELOW, MobCounterConfig.BOSS_OVER, 1), c -> c.infoBossBar,
				(c, v) -> c.infoBossBar = v, options("mobcounter.info_settings.boss.")));
		add(action(INFO, "info_move", text("mobcounter.config.move"), s -> GameCompat.setScreen(new HudPositionScreen(s, true))));
	}

	private static void visuals() {
		add(toggle(VISUALS, "fullbright", c -> c.fullbright, (c, v) -> c.fullbright = v).key(MobCounterClient.fullbrightKey));
		add(toggle(VISUALS, "no_darkness", c -> c.noDarkness, (c, v) -> c.noDarkness = v));
		add(toggle(VISUALS, "clear_water", c -> c.clearWater, (c, v) -> c.clearWater = v));
		add(toggle(VISUALS, "clear_lava", c -> c.clearLava, (c, v) -> c.clearLava = v));
		add(toggle(VISUALS, "clear_snow", c -> c.clearPowderSnow, (c, v) -> c.clearPowderSnow = v));
		add(toggle(VISUALS, "hide_overlays", c -> c.hideOverlays, (c, v) -> c.hideOverlays = v));
	}

	private static void xray() {
		add(toggle(XRAY, "xray", c -> c.xray, (c, v) -> c.xray = v).key(MobCounterClient.xrayKey).onChange(Xray::changed));
		add(action(XRAY, "xray_blocks", text("mobcounter.config.choose"), s -> GameCompat.setScreen(new XrayBlocksScreen(s))));
		add(toggle(XRAY, "xray_boxes", c -> c.xrayBoxes, (c, v) -> c.xrayBoxes = v).onChange(Xray::clear));
		Minecraft mc = Minecraft.getInstance();
		add(toggle(XRAY, "xray_seed_ores", c -> c.xraySeedOres, (c, v) -> c.xraySeedOres = v).when(c -> OrePredictors.available()).onChange(SeedOres::clear));
		add(action(XRAY, "xray_seed", () -> Component.translatable(SeedOres.hasSeed(mc) ? "mobcounter.xray.seed.change" : "mobcounter.xray.seed.enter"),
				s -> GameCompat.setScreen(new SeedScreen(s, SeedOres.seedKey(mc)))).when(c -> OrePredictors.available() && mc.level != null));
		add(choice(XRAY, "xray_box_range", MobCounterConfig.XRAY_BOX_RANGES, c -> c.xrayBoxRange, (c, v) -> c.xrayBoxRange = v, BLOCKS)
				.when(c -> c.xrayBoxes || c.xraySeedOres && OrePredictors.available()).onChange(() -> {
					Xray.clear();
					SeedOres.refresh();
				}));
	}

	private static void inventory() {
		add(toggle(INVENTORY, "quickcraft", c -> c.quickcraft, (c, v) -> c.quickcraft = v).when(c -> !QuickCraft.otherModInstalled()));
		add(toggle(INVENTORY, "shulker_preview", c -> c.shulkerPreview, (c, v) -> c.shulkerPreview = v));
		// Greyed out when the mod they come from is installed: that one does it then.
		add(toggle(INVENTORY, "mt_rmb", c -> c.mtRmb, (c, v) -> c.mtRmb = v).when(c -> !MouseTweaks.otherModInstalled()));
		add(toggle(INVENTORY, "mt_lmb_item", c -> c.mtLmbItem, (c, v) -> c.mtLmbItem = v).when(c -> !MouseTweaks.otherModInstalled()));
		add(toggle(INVENTORY, "mt_lmb_empty", c -> c.mtLmbEmpty, (c, v) -> c.mtLmbEmpty = v).when(c -> !MouseTweaks.otherModInstalled()));
		add(toggle(INVENTORY, "mt_wheel", c -> c.mtWheel, (c, v) -> c.mtWheel = v).when(c -> !MouseTweaks.otherModInstalled()));
		add(choice(INVENTORY, "mt_order", range(0, 1, 1), c -> c.mtWheelOrder, (c, v) -> c.mtWheelOrder = v, options("mobcounter.mt.order."))
				.when(c -> c.mtWheel && !MouseTweaks.otherModInstalled()));
		add(choice(INVENTORY, "mt_direction", range(0, 3, 1), c -> c.mtScrollDirection, (c, v) -> c.mtScrollDirection = v, options("mobcounter.mt.direction."))
				.when(c -> c.mtWheel && !MouseTweaks.otherModInstalled()));
		add(choice(INVENTORY, "mt_scaling", range(0, 1, 1), c -> c.mtScrollScaling, (c, v) -> c.mtScrollScaling = v, options("mobcounter.mt.scaling."))
				.when(c -> c.mtWheel && !MouseTweaks.otherModInstalled()));
		add(toggle(INVENTORY, "sort_buttons", c -> c.sortButtons, (c, v) -> c.sortButtons = v).key(MobCounterClient.sortKey)
				.when(c -> !InventoryTools.otherModInstalled()));
		add(choice(INVENTORY, "sort_order", range(InventoryTools.ORDER_TYPE, InventoryTools.ORDER_ID, 1), c -> c.sortOrder,
				(c, v) -> c.sortOrder = v, options("mobcounter.inv.order.")).when(c -> !InventoryTools.otherModInstalled()));
		add(toggle(INVENTORY, "sort_hotbar", c -> c.sortHotbar, (c, v) -> c.sortHotbar = v).when(c -> !InventoryTools.otherModInstalled()));
		add(toggle(INVENTORY, "sort_restock", c -> c.sortRestock, (c, v) -> c.sortRestock = v)
				.when(c -> !InventoryTools.otherModInstalled()));
		add(toggle(INVENTORY, "sort_lines", c -> c.sortLineButtons, (c, v) -> c.sortLineButtons = v)
				.when(c -> c.sortButtons && !InventoryTools.otherModInstalled()));
		add(hotkey(INVENTORY, "sort_columns", MobCounterClient.sortColumnsKey));
		add(hotkey(INVENTORY, "sort_rows", MobCounterClient.sortRowsKey));
		add(toggle(INVENTORY, "layout_buttons", c -> c.layoutButtons, (c, v) -> c.layoutButtons = v).key(MobCounterClient.layoutKey)
				.when(c -> !InventoryTools.otherModInstalled()));
		add(toggle(INVENTORY, "layout_similar", c -> c.layoutSimilar, (c, v) -> c.layoutSimilar = v));
		add(action(INVENTORY, "layout_save", text("mobcounter.config.save"), s -> InventoryTools.saveLayout(Minecraft.getInstance()))
				.when(c -> Minecraft.getInstance().player != null));
		add(action(INVENTORY, "layout_clear", () -> Component.translatable("mobcounter.inv.clear", MobCounterConfig.get().inventoryLayout.size()), s -> {
			MobCounterConfig.get().inventoryLayout.clear();
			MobCounterConfig.get().gearSets.remove(String.valueOf(MobCounterConfig.get().gearSet));
			MobCounterConfig.save();
		}).when(c -> InventoryTools.hasLayout()));
		add(choice(INVENTORY, "gear_set", range(1, InventoryTools.GEAR_SETS, 1), c -> c.gearSet, (c, v) -> InventoryTools.selectGearSet(v), PLAIN)
				.key(MobCounterClient.nextGearKey).when(c -> !InventoryTools.otherModInstalled()));
		for (int i = 0; i < MobCounterClient.GEAR_KEYS.length; i++) {
			add(hotkey(INVENTORY, "gear" + (i + 1), MobCounterClient.GEAR_KEYS[i]));
		}
		add(toggle(INVENTORY, "item_mover", c -> c.itemMover, (c, v) -> c.itemMover = v).key(MobCounterClient.moverKey)
				.when(c -> !ItemMover.otherModInstalled()));
		add(toggle(INVENTORY, "move_scroll", c -> c.moveScroll, (c, v) -> c.moveScroll = v)
				.when(c -> c.itemMover && !ItemMover.otherModInstalled()));
		add(toggle(INVENTORY, "move_click", c -> c.moveClick, (c, v) -> c.moveClick = v)
				.when(c -> c.itemMover && !ItemMover.otherModInstalled()));
		add(toggle(INVENTORY, "move_drag", c -> c.moveDrag, (c, v) -> c.moveDrag = v)
				.when(c -> c.itemMover && !ItemMover.otherModInstalled()));
		add(toggle(INVENTORY, "move_drop", c -> c.moveDrop, (c, v) -> c.moveDrop = v)
				.when(c -> c.itemMover && !ItemMover.otherModInstalled()));
		add(toggle(INVENTORY, "move_buttons", c -> c.moveButtons, (c, v) -> c.moveButtons = v)
				.when(c -> !InventoryTools.otherModInstalled()));
		add(toggle(INVENTORY, "move_hotbar", c -> c.moveHotbar, (c, v) -> c.moveHotbar = v)
				.when(c -> !InventoryTools.otherModInstalled()));
		add(hotkey(INVENTORY, "move_matching", MobCounterClient.moveMatchingKey));
		add(hotkey(INVENTORY, "move_all", MobCounterClient.moveAllKey));
		add(hotkey(INVENTORY, "throw_matching", MobCounterClient.throwKey));
		add(toggle(INVENTORY, "highlight_same", c -> c.highlightSame, (c, v) -> c.highlightSame = v)
				.when(c -> !InventoryTools.otherModInstalled()));
		add(toggle(INVENTORY, "lock_button", c -> c.lockButton, (c, v) -> c.lockButton = v).key(MobCounterClient.lockKey)
				.when(c -> !InventoryTools.otherModInstalled()));
		add(toggle(INVENTORY, "lock_protect", c -> c.lockProtect, (c, v) -> c.lockProtect = v)
				.when(c -> !InventoryTools.otherModInstalled()));
		add(toggle(INVENTORY, "lock_keep_empty", c -> c.lockKeepEmpty, (c, v) -> c.lockKeepEmpty = v)
				.when(c -> !InventoryTools.otherModInstalled()));
		add(toggle(INVENTORY, "auto_refill", c -> c.autoRefill, (c, v) -> c.autoRefill = v)
				.when(c -> !InventoryTools.otherModInstalled()));
		add(toggle(INVENTORY, "refill_similar", c -> c.refillSimilar, (c, v) -> c.refillSimilar = v)
				.when(c -> c.autoRefill && !InventoryTools.otherModInstalled()));
		add(choice(INVENTORY, "refill_uses", MobCounterConfig.REFILL_USES, c -> c.refillToolUses, (c, v) -> c.refillToolUses = v,
				v -> v == 0 ? Component.translatable("mobcounter.refill.uses.never") : Component.translatable("mobcounter.refill.uses.n", v))
				.when(c -> c.autoRefill && !InventoryTools.otherModInstalled()));
		add(toggle(INVENTORY, "continuous", c -> c.craftContinuous, (c, v) -> c.craftContinuous = v)
				.when(c -> !InventoryTools.otherModInstalled()));
		add(toggle(INVENTORY, "recipe_panel", c -> c.craftRecipePanel, (c, v) -> c.craftRecipePanel = v)
				.when(c -> !InventoryTools.otherModInstalled()));
		add(hotkey(INVENTORY, "craft_all", MobCounterClient.craftAllKey));
		add(toggle(INVENTORY, "trade_tools", c -> c.tradeTools, (c, v) -> c.tradeTools = v)
				.when(c -> !InventoryTools.otherModInstalled()));
	}

	private static void utilities() {
		add(hotkey(UTILITIES, "freecam", MobCounterClient.freecamKey));
		int[] speeds = new int[MobCounterConfig.FREECAM_SPEEDS.length];
		for (int i = 0; i < speeds.length; i++) speeds[i] = Math.round(MobCounterConfig.FREECAM_SPEEDS[i] * 100);
		add(choice(UTILITIES, "freecam_speed", speeds, c -> Math.round(c.freecamSpeed * 100), (c, v) -> c.freecamSpeed = v / 100f,
				v -> Component.literal((v % 100 == 0 ? String.valueOf(v / 100) : String.valueOf(v / 100f)) + "×")));
		add(toggle(UTILITIES, "freecam_damage", c -> c.freecamExitOnDamage, (c, v) -> c.freecamExitOnDamage = v));

		add(toggle(UTILITIES, "autofish", c -> c.autofish, (c, v) -> c.autofish = v).key(MobCounterClient.autofishKey));
		add(toggle(UTILITIES, "autofish_recast", c -> c.autofishRecast, (c, v) -> c.autofishRecast = v).when(c -> c.autofish));
		add(toggle(UTILITIES, "autofish_save_rod", c -> c.autofishSaveRod, (c, v) -> c.autofishSaveRod = v).when(c -> c.autofish));
		add(toggle(UTILITIES, "autofish_multi_rod", c -> c.autofishMultiRod, (c, v) -> c.autofishMultiRod = v).when(c -> c.autofish));

		add(toggle(UTILITIES, "auto_brew", c -> c.autoBrew, (c, v) -> c.autoBrew = v).key(MobCounterClient.autobrewKey)
				.when(c -> !AutoBrew.otherModInstalled()));
		add(toggle(UTILITIES, "auto_brew_mcmmo", c -> c.autoBrewMcmmo, (c, v) -> c.autoBrewMcmmo = v)
				.when(c -> c.autoBrew && !AutoBrew.otherModInstalled()));

		add(action(UTILITIES, "brew_run", text("mobcounter.config.open"), s -> GameCompat.setScreen(new BrewScreen(s))).key(MobCounterClient.brewScreenKey)
				.when(c -> Minecraft.getInstance().level != null && !AutoBrew.otherModInstalled()));
		add(hotkey(UTILITIES, "brew_start", MobCounterClient.brewRunKey));
		add(number(UTILITIES, "brew_rounds", range(0, 100, 1), c -> c.brewRounds, (c, v) -> c.brewRounds = v,
				v -> v == 0 ? Component.translatable("mobcounter.brew.rounds_all") : Component.literal(String.valueOf(v))));
		add(toggle(UTILITIES, "brew_sort", c -> c.brewSort, (c, v) -> c.brewSort = v).when(c -> !InventoryTools.otherModInstalled()));

		int[] delays = range(AutoClicker.MIN_DELAY, AutoClicker.MAX_DELAY, 1);
		IntFunction<Component> how = v -> Component.translatable(v == 1 ? "mobcounter.autoclick.hold" : "mobcounter.autoclick.click");
		add(hotkey(UTILITIES, "autoclick", MobCounterClient.autoclickKey));
		add(toggle(UTILITIES, "autoclick_attack", c -> c.autoclickAttack, (c, v) -> c.autoclickAttack = v));
		add(choice(UTILITIES, "autoclick_attack_mode", range(AutoClicker.SPAM, AutoClicker.HOLD, 1), c -> c.autoclickAttackMode,
				(c, v) -> c.autoclickAttackMode = v, options("mobcounter.autoclick.mode.")).when(c -> c.autoclickAttack));
		add(number(UTILITIES, "autoclick_attack_delay", delays, c -> c.autoclickAttackDelay, (c, v) -> c.autoclickAttackDelay = v, Settings::clicks)
				.when(c -> c.autoclickAttack && c.autoclickAttackMode == AutoClicker.SPAM));
		add(toggle(UTILITIES, "autoclick_mobs_only", c -> c.autoclickMobsOnly, (c, v) -> c.autoclickMobsOnly = v).when(c -> c.autoclickAttack));
		add(toggle(UTILITIES, "autoclick_protect", c -> c.autoclickProtect, (c, v) -> c.autoclickProtect = v).when(c -> c.autoclickAttack));
		add(toggle(UTILITIES, "autoclick_shield", c -> c.autoclickShield, (c, v) -> c.autoclickShield = v).when(c -> c.autoclickAttack));
		add(toggle(UTILITIES, "autoclick_save_tool", c -> c.autoclickSaveTool, (c, v) -> c.autoclickSaveTool = v).when(c -> c.autoclickAttack));
		add(toggle(UTILITIES, "autoclick_use", c -> c.autoclickUse, (c, v) -> c.autoclickUse = v));
		add(choice(UTILITIES, "autoclick_use_mode", range(0, 1, 1), c -> c.autoclickUseHold ? 1 : 0, (c, v) -> c.autoclickUseHold = v == 1, how)
				.when(c -> c.autoclickUse));
		add(number(UTILITIES, "autoclick_use_delay", delays, c -> c.autoclickUseDelay, (c, v) -> c.autoclickUseDelay = v, Settings::clicks)
				.when(c -> c.autoclickUse && !c.autoclickUseHold));
		add(toggle(UTILITIES, "autoclick_jump", c -> c.autoclickJump, (c, v) -> c.autoclickJump = v));
		add(choice(UTILITIES, "autoclick_jump_mode", range(0, 1, 1), c -> c.autoclickJumpHold ? 1 : 0, (c, v) -> c.autoclickJumpHold = v == 1, how)
				.when(c -> c.autoclickJump));
		add(number(UTILITIES, "autoclick_jump_delay", delays, c -> c.autoclickJumpDelay, (c, v) -> c.autoclickJumpDelay = v, Settings::clicks)
				.when(c -> c.autoclickJump && !c.autoclickJumpHold));
		add(toggle(UTILITIES, "autoclick_background", c -> c.autoclickBackground, (c, v) -> c.autoclickBackground = v));
		add(toggle(UTILITIES, "autoclick_low_health", c -> c.autoclickLowHealth, (c, v) -> c.autoclickLowHealth = v));
		add(toggle(UTILITIES, "autoclick_hud", c -> c.autoclickHud, (c, v) -> c.autoclickHud = v));
		add(choice(UTILITIES, "autoclick_corner", range(0, 3, 1), c -> c.autoclickHudCorner, (c, v) -> c.autoclickHudCorner = v,
				options("mobcounter.autoclick.corner.")).when(c -> c.autoclickHud));

		add(toggle(UTILITIES, "spawn_spots", c -> c.spawnSpots, (c, v) -> c.spawnSpots = v).key(MobCounterClient.spawnKey).onChange(SpawnSpots::clear));
		add(choice(UTILITIES, "spawn_range", MobCounterConfig.SPAWN_RANGES, c -> c.spawnRange, (c, v) -> c.spawnRange = v, BLOCKS)
				.when(c -> c.spawnSpots).onChange(SpawnSpots::clear));
		add(action(UTILITIES, "lag_finder", text("mobcounter.config.open"), s -> GameCompat.setScreen(new LagFinderScreen(s)))
				.key(MobCounterClient.lagKey).when(c -> Minecraft.getInstance().level != null));
		add(action(UTILITIES, "export", text("mobcounter.lag.export"), s -> Exporter.export(Minecraft.getInstance()))
				.when(c -> Minecraft.getInstance().level != null));
		add(action(UTILITIES, "macros", text("mobcounter.config.edit"), s -> GameCompat.setScreen(new MacrosScreen(s))));
	}

	private static void macroKeys() {
		KeyMapping[] keys = Macros.KEYS;
		for (int i = 0; i < keys.length; i++) add(hotkey(HOTKEYS, "macro" + (i + 1), keys[i]));
	}

	// ---------------------------------------------------------------- texts

	private static final IntFunction<Component> BLOCKS = v -> Component.translatable("mobcounter.settings.blocks", v);
	private static final IntFunction<Component> PLAIN = v -> Component.literal(String.valueOf(v));

	private static java.util.function.Supplier<Component> text(String key) {
		return () -> Component.translatable(key);
	}

	/** Texts named {@code prefix + value}. */
	private static IntFunction<Component> options(String prefix) {
		return v -> Component.translatable(prefix + v);
	}

	/** "45 s", "2 min", "2 min 30 s", "until cleared". */
	private static Component duration(int seconds) {
		if (seconds == MobCounterConfig.HIGHLIGHT_FOREVER) return Component.translatable("mobcounter.chests.highlight.forever");
		if (seconds < 60) return Component.translatable("mobcounter.chests.seconds", seconds);
		int m = seconds / 60, s = seconds % 60;
		return s == 0 ? Component.translatable("mobcounter.chests.minutes", m) : Component.translatable("mobcounter.chests.min_sec", m, s);
	}

	/** "Every 10 ticks (2 per second)". */
	private static Component clicks(int ticks) {
		double cps = 20.0 / ticks;
		String perSecond = cps == Math.floor(cps) ? String.valueOf((int) cps) : String.format(java.util.Locale.ROOT, "%.1f", cps);
		return Component.translatable("mobcounter.autoclick.delay", ticks, perSecond);
	}

	// ---------------------------------------------------------------- questions

	/** Asks {@code key.title} and {@code key.message} first. */
	private static void confirm(ConfigScreen screen, String key, @Nullable String arg, Runnable action) {
		GameCompat.setScreen(new ConfirmScreen(yes -> {
			if (yes) action.run();
			GameCompat.setScreen(screen);
		}, arg == null ? Component.translatable(key + ".title") : Component.translatable(key + ".title", arg),
				Component.translatable(key + ".message")));
	}

	private static void confirmReset(ConfigScreen screen) {
		confirm(screen, "mobcounter.settings.reset_confirm", null, () -> {
			MobCounterConfig.get().resetDisplay();
			for (KeyMapping key : List.of(MobCounterClient.toggleKey, MobCounterClient.espKey, MobCounterClient.settingsKey, MobCounterClient.entitiesKey)) {
				KeyCombos.setSingle(key, key.getDefaultKey());
			}
			MobScanner.forceRescan();
		});
	}

	private static void confirmDeleteProfile(ConfigScreen screen) {
		String name = MobCounterConfig.get().activeProfile;
		confirm(screen, "mobcounter.features.profile_delete", name, () -> {
			MobCounterConfig.deleteProfile(name);
			MobScanner.clear();
			SpawnSpots.clear();
		});
	}
}
