package net.realcreate.mobcounter;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Settings saved to config/mobcounter.json.
 *
 * <p>Loading is forgiving: each setting is read on its own, so one bad value only resets that value.
 * If anything had to be reset (or the file couldn't be read at all), the original file is copied to
 * mobcounter.json.bak before it is overwritten, and the player gets a chat message.
 *
 * <p>When fields change, bump {@link #CURRENT_VERSION} and convert old files in {@link #migrate}.
 */
public final class MobCounterConfig {
	/** Version 1 = files without "configVersion" (separate hostileColor/espHostile... fields). */
	static final int CURRENT_VERSION = 2;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Pattern HEX = Pattern.compile("#?([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})");

	public static final int[] RANGES = {16, 32, 48, 64, 96, 128};
	public static final int[] ESP_RANGES = {16, 32, 64, 96, 128, 192, 256};
	public static final int[] ALERT_RANGES = {16, 24, 32, 48, 64, 96, 128};
	public static final int[] SPAWN_RANGES = {8, 16, 24, 32};
	/** Highlight time: 5 s to 10 min in 5 s steps, or {@link #HIGHLIGHT_FOREVER} (until opened or cleared). */
	public static final int HIGHLIGHT_STEP = 5, HIGHLIGHT_MIN = 5, HIGHLIGHT_MAX = 600, HIGHLIGHT_FOREVER = 0;
	public static final float INFO_SCALE_MIN = 0.5f, INFO_SCALE_MAX = 1.5f, INFO_SCALE_STEP = 0.05f;
	/** infoBossBar values: move the panel below the boss bars, hide it while they show, or draw it over them. */
	public static final int BOSS_BELOW = 0, BOSS_HIDE = 1, BOSS_OVER = 2;
	/** chestXaero values: no waypoints, waypoints for found containers, and also all containers on the world map. */
	public static final int XAERO_OFF = 0, XAERO_FOUND = 1, XAERO_ALL = 2;
	/** chestTracerTarget values: which found container the tracer line points at. */
	public static final int TRACER_NEAREST = 0, TRACER_FURTHEST = 1, TRACER_MOST = 2, TRACER_FEWEST = 3;
	public static final String DEFAULT_HIGHLIGHT_COLOR = "#55FF55";
	/** The profile every config starts with. */
	public static final String DEFAULT_PROFILE = "Default";
	/** Settings that are not part of a profile (they belong to the config file as a whole). */
	private static final Set<String> NOT_IN_PROFILE = Set.of("configVersion", "profiles", "activeProfile", "welcomeShown",
			"otherPanelChecked", "toggleKeyChecked", "settingsTheme", "keyCombos", "macros", "worldMacros", "xraySeeds",
			"inventoryLayout", "gearSets", "gearSet", "lockedSlots", "craftRecipes", "favouriteTrades",
			"brewSetups", "brewPotions");
	public static final int[] XRAY_BOX_RANGES = {16, 24, 32, 48, 64};
	/** Uses left at which auto refill swaps a tool for a fresh one (0 = only when it breaks). */
	public static final int[] REFILL_USES = {0, 5, 10, 25, 50, 100};
	public static final float[] FREECAM_SPEEDS = {0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 5.0f};

	private static MobCounterConfig instance = new MobCounterConfig();
	/** Message for the player about a broken config file, shown once in chat; null if all was fine. */
	private static @Nullable String loadProblem;
	/** Parsed colours, so colour text isn't parsed again for every mob every frame. */
	private static final Map<String, Integer> COLOUR_CACHE = new HashMap<>();

	public int configVersion = CURRENT_VERSION;

	/** Colour per mob type ("hostile" -> "#FF5555"). Stored as "#RRGGBB" so the file is easy to edit by hand. */
	public Map<String, String> colours = defaultColours();
	public String titleColor = "#FFAA00";

	/** Position of the box, as a fraction (0..1) of the free space on screen. Keeps its place when the window is resized. */
	public float hudX = 0.0f;
	public float hudY = 0.0f;

	public int range = 32;
	public boolean showHeads = true;
	public boolean showNames = true;
	public boolean showBackground = true;
	/** Count babies on their own line ("2× Baby Cow") instead of together with the adults. */
	public boolean splitBabies = true;
	/** Remembered between sessions so the list comes back after a restart. */
	public boolean enabled = false;
	/** Whether entities (mobs, players, items...) are drawn in the world. Off = hidden, except your own player. */
	public boolean renderEntities = true;
	// --- More features ---
	/** The counter as one short line: total plus a count per mob type ("Mobs 26  ■12 ■8 ■3"). */
	public boolean compact = false;
	/** An extra line in the counter: mobs and entities in the chunk you are standing in. */
	public boolean showChunkCount = false;
	/** Chat message (and sound) when a mob marked for alerts comes near. Which mobs: {@link MobSetting#alert}. */
	public boolean alertsEnabled = true;
	public boolean alertSound = true;
	public int alertRange = 32;
	/** The info panel at the top of the screen for the mob or block you look at (like WTHIT/Jade). */
	public boolean infoPanel = true;
	/** Show the mod a mob or block comes from at the bottom of the info panel. */
	public boolean infoShowMod = true;
	/** Size of the info panel (1 = normal), {@link #INFO_SCALE_MIN} to {@link #INFO_SCALE_MAX}. */
	public float infoScale = 1.0f;
	/** Where the info panel is, as a fraction of the free space (0.5, 0 = top middle). */
	public float infoX = 0.5f;
	public float infoY = 0.0f;
	/** What the info panel does when it would cover boss bars: {@link #BOSS_BELOW}, {@link #BOSS_HIDE} or {@link #BOSS_OVER}. */
	public int infoBossBar = BOSS_BELOW;
	/** Mark blocks where hostile mobs can spawn (red: any time, yellow: only at night). */
	public boolean spawnSpots = false;
	public int spawnRange = 16;

	// --- Chest tracker ---
	/** Remember what is in the containers you open, to search them later. */
	public boolean chestTracker = true;
	/** How long found containers stay highlighted, in seconds (0 = until opened or cleared). */
	public int chestHighlightSeconds = 60;
	/** Xaero's Minimap/World Map waypoints: {@link #XAERO_OFF}, {@link #XAERO_FOUND} or {@link #XAERO_ALL}. */
	public int chestXaero = XAERO_FOUND;
	/** Colour of the boxes, labels, tracer and slot marks for found containers ("#RRGGBB" or "#RRGGBBAA"). */
	public String chestHighlightColor = DEFAULT_HIGHLIGHT_COLOR;
	/** Keys made of several keys, by key name ("key.mobcounter.toggle"). Not part of profiles, like the keys themselves. */
	public Map<String, KeyCombo> keyCombos = new LinkedHashMap<>();
	/** Which found container the tracer points at: {@link #TRACER_NEAREST}, {@link #TRACER_FURTHEST}, {@link #TRACER_MOST} or {@link #TRACER_FEWEST}. */
	public int chestTracerTarget = TRACER_NEAREST;

	// --- Profiles ---
	/** Name of the profile the settings above belong to. */
	public String activeProfile = DEFAULT_PROFILE;
	/** Saved settings of every profile (the active one is kept up to date on every save). */
	public Map<String, JsonObject> profiles = new LinkedHashMap<>();

	/** Whether the "press M to show the counter" chat hint has been shown. */
	public boolean welcomeShown = false;
	/** Whether the info panel was already switched off once because Jade/WTHIT/Hwyla is installed. */
	public boolean otherPanelChecked = false;
	/** Whether the old default toggle key (M) was checked for clashes with other mods (Xaero's World Map). */
	public boolean toggleKeyChecked = false;

	/** Look of the settings screens: the number of a {@link Theme}. Not part of profiles. */
	public int settingsTheme = 0;

	// --- ESP ---
	public boolean espEnabled = false;
	/** Glowing outline around each mob, visible through walls. */
	public boolean espOutline = true;
	/** Line from the crosshair to each mob. */
	public boolean espTracers = true;
	/** 2D box around each mob, visible through walls. */
	public boolean espBoxes = false;
	public int espRange = 64;
	/** Tracer and box line thickness in GUI pixels (1-3). */
	public int espLineWidth = 1;
	/** ESP on/off per mob type ("ambient" -> false). */
	public Map<String, Boolean> espKinds = defaultEspKinds();

	// --- Visuals ---
	/** Everything fully lit, like max brightness but stronger (also on while X-ray is on). */
	public boolean fullbright = false;
	/** No dark pulsing from the Darkness effect (Warden, sculk shriekers). */
	public boolean noDarkness = false;
	/** No fog when your head is under water / in lava / in powder snow. */
	public boolean clearWater = false;
	public boolean clearLava = false;
	public boolean clearPowderSnow = false;
	/** No screen overlays: the underwater texture, fire on screen and the frozen frame of powder snow. */
	public boolean hideOverlays = false;

	// --- X-ray ---
	/** On: only the blocks in {@link #xrayBlocks} are drawn (needs the chunks to be rebuilt, see {@link Xray}). */
	public boolean xray = false;
	/** Blocks X-ray shows, by block id, with the colour of their box ("minecraft:diamond_ore" -> "#55FFFF"). */
	public Map<String, String> xrayBlocks = Xray.defaultBlocks();
	/** Boxes through walls around X-ray blocks near you (also works when X-ray is off). */
	public boolean xrayBoxes = false;
	public int xrayBoxRange = 32;
	/** Boxes where the world's seed puts ores, for servers that hide them (see {@link SeedOres}). Needs a seed. */
	public boolean xraySeedOres = false;
	/** The seed you typed in for each world or server, by {@link SeedOres#seedKey}. Not part of profiles. */
	public Map<String, String> xraySeeds = new LinkedHashMap<>();

	// --- Utilities ---
	/** Freecam fly speed (1 = normal). */
	public float freecamSpeed = 1.0f;
	/** Catch fish by itself: reels in when a fish bites. */
	public boolean autofish = false;
	/** Throw the rod out again after catching something. */
	public boolean autofishRecast = true;
	/** Stop fishing before the rod breaks. */
	public boolean autofishSaveRod = true;
	/** When the rod is almost broken (or broke), switch to the next fishing rod in the hotbar. */
	public boolean autofishMultiRod = true;
	/** Opening a brewing stand puts one of the held item in and closes it; also for ingredients only mcMMO servers take. */
	public boolean autoBrew = false, autoBrewMcmmo = true;
	/** The lever and stands of a brewing run, by world and dimension (see {@link BrewRun}). Not part of profiles. */
	public Map<String, BrewSetup> brewSetups = new LinkedHashMap<>();
	/** Potions you put together yourself. Not part of profiles. */
	public List<BrewPotion> brewPotions = new ArrayList<>();
	/** The potion a brewing run makes: an id like "swiftness", or "own:" and the name of one of {@link #brewPotions}. */
	public String brewSelected = "swiftness";
	/** For the game's own potions: 0 nothing, 1 longer, 2 stronger; 0 to drink, 1 splash, 2 lingering. */
	public int brewExtra = 0, brewThrown = 0;
	/** Sort the inventory before a brewing run; how many rounds (0 = until an ingredient runs out). */
	public boolean brewSort = true;
	public int brewRounds = 0;

	/** Block positions as numbers ({@link net.minecraft.core.BlockPos#asLong}); stands in the order to visit them. */
	public static class BrewSetup {
		public Long lever = null;
		public List<Long> stands = new ArrayList<>();
	}

	/** One of your own potions: its name, and the ids of the ingredients in order. */
	public static class BrewPotion {
		public String name = "";
		public List<String> steps = new ArrayList<>();
	}

	/** Autoclicker: which parts click (the key starts/stops it; it is never on after joining). */
	public boolean autoclickAttack = true, autoclickUse = false, autoclickJump = false;
	/** {@link AutoClicker#SPAM}, {@link AutoClicker#CHARGED} or {@link AutoClicker#HOLD}. */
	public int autoclickAttackMode = AutoClicker.CHARGED;
	/** Ticks between clicks when clicking (not holding). */
	public int autoclickAttackDelay = 10, autoclickUseDelay = 4, autoclickJumpDelay = 10;
	public boolean autoclickUseHold = false, autoclickJumpHold = false;
	/** Only attack while aiming at a mob; never while the shield is up; don't hit players/pets/villagers/named mobs. */
	public boolean autoclickMobsOnly = false, autoclickShield = true, autoclickProtect = true;
	/** Stop before the held tool breaks; stop when health is low. */
	public boolean autoclickSaveTool = true, autoclickLowHealth = false;
	/** Keep clicking while the pause menu is open (game in the background). */
	public boolean autoclickBackground = true;
	/** The "Autoclicker: ..." line on screen, and its corner (0 top left, 1 top right, 2 bottom left, 3 bottom right). */
	public boolean autoclickHud = true;
	/** Mouse Tweaks (same options and defaults as the Mouse Tweaks mod). */
	public boolean mtRmb = true, mtLmbItem = true, mtLmbEmpty = true, mtWheel = true;
	/** {@link MouseTweaks#FIRST_TO_LAST} / {@link MouseTweaks#LAST_TO_FIRST}. */
	public int mtWheelOrder = MouseTweaks.LAST_TO_FIRST;
	/** {@link MouseTweaks#DIR_NORMAL} (down pushes, up pulls), inverted, or position aware (and inverted). */
	public int mtScrollDirection = MouseTweaks.DIR_NORMAL;
	/** {@link MouseTweaks#SCALE_PROPORTIONAL} or {@link MouseTweaks#SCALE_ALWAYS_ONE}. */
	public int mtScrollScaling = MouseTweaks.SCALE_PROPORTIONAL;
	public int autoclickHudCorner = 0;
	/** Leave freecam when you take damage. */
	public boolean freecamExitOnDamage = true;
	/** Ctrl-click a recipe in the recipe book to craft it straight into your inventory (Shift too: a full stack). */
	public boolean quickcraft = true;
	/** Shulker boxes show their contents as a grid of items in the tooltip. */
	public boolean shulkerPreview = true;
	/** Sort buttons above chests and your inventory; sort order ({@link InventoryTools#ORDER_TYPE}...); sort the hotbar too. */
	public boolean sortButtons = true, sortHotbar = false;
	public int sortOrder = InventoryTools.ORDER_TYPE;
	/** Save layout / put back buttons in your inventory; use a similar item when the saved one is gone. */
	public boolean layoutButtons = true, layoutSimilar = true;
	/**
	 * The saved inventory layout: inventory slot ("0"-"8" hotbar, "36"-"39" armour, "40" offhand) to item id.
	 * Not part of profiles.
	 */
	public Map<String, String> inventoryLayout = new LinkedHashMap<>();
	/** All gear sets by number ("1"-"9"), each like {@link #inventoryLayout}, which is a copy of set {@link #gearSet}. */
	public Map<String, Map<String, String>> gearSets = new LinkedHashMap<>();
	public int gearSet = 1;
	/** Sort in columns / rows buttons, move buttons, the padlock button; top up hotbar stacks when sorting. */
	public boolean sortLineButtons = true, moveButtons = true, lockButton = true, sortRestock = false;
	/** The move and throw keys and buttons also take items from the hotbar. */
	public boolean moveHotbar = false;
	/** Tint every stack of the item under the mouse. */
	public boolean highlightSame = true;
	/** Locked inventory slots (0-8 hotbar, 9-35 the rest), see {@link SlotLocks}. Not part of profiles. */
	public Set<Integer> lockedSlots = new LinkedHashSet<>();
	/** Shift-click and the drop key don't empty locked slots; slots locked while empty stay empty. */
	public boolean lockProtect = true, lockKeepEmpty = false;
	/** Item Scroller moves on (see {@link ItemMover}), and each kind: with the wheel, by clicking, by dragging, with the drop key. */
	public boolean itemMover = true, moveScroll = true, moveClick = true, moveDrag = true, moveDrop = true;
	/** Refill your hand when a stack runs out or a tool breaks; similar tools too; uses left to swap a tool at (0 = never). */
	public boolean autoRefill = false, refillSimilar = true;
	public int refillToolUses = 0;
	/** Refill the crafting grid after crafting; the saved recipes next to a crafting table; quick villager trading. */
	public boolean craftContinuous = false, craftRecipePanel = true, tradeTools = true;
	/** Saved crafting recipes: the result's item id, then the 9 grid slots ("" = empty). Not part of profiles. */
	public List<List<String>> craftRecipes = new ArrayList<>();
	/** Favourite villager trades, see {@link TradeHelper#key}. Not part of profiles. */
	public Set<String> favouriteTrades = new LinkedHashSet<>();
	/** Text sent by each macro key: chat messages or /commands, several separated by ";;". Not part of profiles. */
	public List<String> macros = new ArrayList<>();
	/**
	 * Macros for one world or server only, by world key (see {@link ChestTracker#worldKey}: the save folder in
	 * singleplayer, the world's seed fingerprint on servers, so each server behind a proxy has its own). A
	 * macro left empty here uses the all-worlds text from {@link #macros}. Not part of profiles.
	 */
	public Map<String, WorldMacros> worldMacros = new LinkedHashMap<>();

	/** One world's macros, and the world's name to show in the settings. */
	public static class WorldMacros {
		public String name = "";
		public List<String> macros = new ArrayList<>();
	}

	/** Per-mob settings, keyed by mob id (e.g. "minecraft:zombie"). Missing = use the mob type's settings. */
	public Map<String, MobSetting> mobs = new LinkedHashMap<>();

	/**
	 * A key made of several keys held together (like Ctrl + B). Saved by the key's name; while a key has a
	 * combination, its normal Minecraft key is unset (see {@link KeyCombos}).
	 */
	public static final class KeyCombo {
		/** Key names like "key.keyboard.left.control", in the order they were pressed. */
		public List<String> keys = new ArrayList<>();
		/** True: the keys must be pressed in this order. False: any order, as long as they are all held. */
		public boolean ordered = false;

		public KeyCombo() {}

		KeyCombo(List<String> keys, boolean ordered) {
			this.keys = new ArrayList<>(keys);
			this.ordered = ordered;
		}
	}

	/** Overrides for one kind of mob. */
	public static final class MobSetting {
		/** Whether this mob gets ESP: true/false, or null to follow its mob type. */
		public Boolean esp = null;
		/** Own colour ("#RRGGBB"), or null to use the mob type's colour. */
		public String color = null;
		/** Alert when this mob comes near: true, or null for no alert. */
		public Boolean alert = null;

		boolean isDefault() {
			return esp == null && color == null && (alert == null || !alert);
		}
	}

	private static Map<String, String> defaultColours() {
		Map<String, String> m = new LinkedHashMap<>();
		for (MobKind k : MobKind.values()) m.put(k.id, formatColor(k.defaultColor));
		return m;
	}

	private static Map<String, Boolean> defaultEspKinds() {
		Map<String, Boolean> m = new LinkedHashMap<>();
		for (MobKind k : MobKind.values()) m.put(k.id, k.defaultEsp);
		return m;
	}

	public static MobCounterConfig get() {
		return instance;
	}

	static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("mobcounter.json");
	}

	/** Takes the pending "your config was broken" message, if any (shown once). */
	static @Nullable String takeLoadProblem() {
		String p = loadProblem;
		loadProblem = null;
		return p;
	}

	// ---------------------------------------------------------------- loading and saving

	public static void load() {
		Path file = file();
		MobCounterConfig cfg = new MobCounterConfig();
		List<String> problems = new ArrayList<>();
		loadProblem = null;
		if (Files.exists(file)) {
			JsonObject json = null;
			try (Reader reader = Files.newBufferedReader(file)) {
				JsonElement root = JsonParser.parseReader(reader);
				if (root.isJsonObject()) json = root.getAsJsonObject();
				else if (!root.isJsonNull()) problems.add("the whole file");
			} catch (Exception e) {
				MobCounterClient.LOGGER.warn("Could not read {}", file, e);
				problems.add("the whole file");
			}
			if (json != null) {
				migrate(json);
				cfg.readFrom(json, problems);
			}
		}
		cfg.sanitize(problems);
		instance = cfg;
		COLOUR_CACHE.clear();

		if (!problems.isEmpty()) {
			Path backup = file.resolveSibling("mobcounter.json.bak");
			try {
				Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
			} catch (Exception e) {
				MobCounterClient.LOGGER.warn("Could not back up {}", file, e);
			}
			MobCounterClient.LOGGER.warn("Problems in {} ({}); those settings were reset. Old file saved as {}",
					file, String.join(", ", problems), backup.getFileName());
			loadProblem = String.join(", ", problems);
			save();
		}
	}

	/** Converts files from older versions to the current field names. */
	private static void migrate(JsonObject json) {
		int version = json.has("configVersion") && json.get("configVersion").isJsonPrimitive()
				? json.get("configVersion").getAsInt() : 1;
		if (version < 2) {
			// v1 had one field per mob type: hostileColor, espHostile, ...
			JsonObject colours = new JsonObject();
			JsonObject esp = new JsonObject();
			for (MobKind k : MobKind.values()) {
				String name = Character.toUpperCase(k.id.charAt(0)) + k.id.substring(1);
				JsonElement c = json.remove(k.id + "Color");
				if (c != null) colours.add(k.id, c);
				JsonElement e = json.remove("esp" + name);
				if (e != null) esp.add(k.id, e);
			}
			if (!colours.isEmpty() && !json.has("colours")) json.add("colours", colours);
			if (!esp.isEmpty() && !json.has("espKinds")) json.add("espKinds", esp);
		}
		json.addProperty("configVersion", CURRENT_VERSION);
	}

	/** Reads each setting on its own; a value that can't be read keeps its default and is listed in {@code problems}. */
	private void readFrom(JsonObject json, List<String> problems) {
		for (Field f : MobCounterConfig.class.getDeclaredFields()) {
			int mod = f.getModifiers();
			if (Modifier.isStatic(mod) || !Modifier.isPublic(mod) || !json.has(f.getName())) continue;
			try {
				Object value = GSON.fromJson(json.get(f.getName()), f.getGenericType());
				if (value != null) f.set(this, value);
			} catch (Exception e) {
				problems.add(f.getName());
			}
		}
	}

	private void sanitize(List<String> problems) {
		configVersion = CURRENT_VERSION;

		// Mob type maps: fill in missing types, drop broken entries.
		Map<String, String> c = defaultColours();
		if (colours != null) {
			colours.forEach((k, v) -> {
				if (MobKind.byId(k) == null) return;
				if (parseColor(v) != null) c.put(k, normalise(v));
				else problems.add("colours." + k);
			});
		}
		colours = c;
		Map<String, Boolean> e = defaultEspKinds();
		if (espKinds != null) {
			espKinds.forEach((k, v) -> {
				if (MobKind.byId(k) != null && v != null) e.put(k, v);
			});
		}
		espKinds = e;
		if (parseColor(titleColor) == null) {
			if (titleColor != null) problems.add("titleColor");
			titleColor = "#FFAA00";
		} else {
			titleColor = normalise(titleColor);
		}

		if (parseColor(chestHighlightColor) == null) {
			if (chestHighlightColor != null) problems.add("chestHighlightColor");
			chestHighlightColor = DEFAULT_HIGHLIGHT_COLOR;
		} else {
			chestHighlightColor = normalise(chestHighlightColor);
		}
		if (chestTracerTarget < TRACER_NEAREST || chestTracerTarget > TRACER_FEWEST) {
			problems.add("chestTracerTarget");
			chestTracerTarget = TRACER_NEAREST;
		}

		if (keyCombos == null) keyCombos = new LinkedHashMap<>();
		keyCombos.values().removeIf(k -> k == null || k.keys == null || k.keys.size() < 2 || k.keys.contains(null));

		if (mobs == null) mobs = new LinkedHashMap<>();
		mobs.forEach((id, m) -> {
			if (m != null && m.color != null) {
				if (parseColor(m.color) == null) {
					problems.add("mobs." + id + ".color");
					m.color = null;
				} else {
					m.color = normalise(m.color);
				}
			}
		});
		cleanMobs();

		espLineWidth = Math.clamp(espLineWidth, 1, 3);
		if (!contains(ESP_RANGES, espRange)) {
			problems.add("espRange");
			espRange = 64;
		}
		if (!contains(RANGES, range)) {
			problems.add("range");
			range = 32;
		}
		if (!Float.isFinite(hudX)) {
			problems.add("hudX");
			hudX = 0.0f;
		}
		if (!Float.isFinite(hudY)) {
			problems.add("hudY");
			hudY = 0.0f;
		}
		hudX = Math.clamp(hudX, 0f, 1f);
		hudY = Math.clamp(hudY, 0f, 1f);
		if (!Float.isFinite(infoScale)) infoScale = 1.0f;
		infoScale = roundInfoScale(infoScale);
		if (!Float.isFinite(infoX)) infoX = 0.5f;
		if (!Float.isFinite(infoY)) infoY = 0.0f;
		infoX = Math.clamp(infoX, 0f, 1f);
		infoY = Math.clamp(infoY, 0f, 1f);
		if (infoBossBar < BOSS_BELOW || infoBossBar > BOSS_OVER) infoBossBar = BOSS_BELOW;
		if (!contains(ALERT_RANGES, alertRange)) alertRange = 32;
		if (!contains(SPAWN_RANGES, spawnRange)) spawnRange = 16;
		if (chestHighlightSeconds != HIGHLIGHT_FOREVER) {
			int snapped = Math.round(chestHighlightSeconds / (float) HIGHLIGHT_STEP) * HIGHLIGHT_STEP;
			chestHighlightSeconds = Math.clamp(snapped, HIGHLIGHT_MIN, HIGHLIGHT_MAX);
		}
		if (chestXaero < XAERO_OFF || chestXaero > XAERO_ALL) chestXaero = XAERO_FOUND;

		// X-ray blocks: drop broken colours (keep the block with the default colour).
		Map<String, String> xb = new LinkedHashMap<>();
		if (xrayBlocks != null) {
			xrayBlocks.forEach((id, colour) -> {
				if (id == null || id.isBlank()) return;
				xb.put(id, parseColor(colour) != null ? normalise(colour) : Xray.DEFAULT_COLOR);
			});
		} else {
			xb.putAll(Xray.defaultBlocks());
		}
		xrayBlocks = xb;
		if (!contains(XRAY_BOX_RANGES, xrayBoxRange)) xrayBoxRange = 32;
		if (xraySeeds == null) xraySeeds = new LinkedHashMap<>();
		xraySeeds.entrySet().removeIf(s -> s.getKey() == null || s.getValue() == null || s.getValue().isBlank());
		if (!Float.isFinite(freecamSpeed)) freecamSpeed = 1.0f;
		freecamSpeed = Math.clamp(freecamSpeed, FREECAM_SPEEDS[0], FREECAM_SPEEDS[FREECAM_SPEEDS.length - 1]);
		autoclickAttackMode = Math.clamp(autoclickAttackMode, AutoClicker.SPAM, AutoClicker.HOLD);
		autoclickAttackDelay = Math.clamp(autoclickAttackDelay, AutoClicker.MIN_DELAY, AutoClicker.MAX_DELAY);
		autoclickUseDelay = Math.clamp(autoclickUseDelay, AutoClicker.MIN_DELAY, AutoClicker.MAX_DELAY);
		autoclickJumpDelay = Math.clamp(autoclickJumpDelay, AutoClicker.MIN_DELAY, AutoClicker.MAX_DELAY);
		autoclickHudCorner = Math.clamp(autoclickHudCorner, 0, 3);
		mtWheelOrder = Math.clamp(mtWheelOrder, 0, 1);
		mtScrollDirection = Math.clamp(mtScrollDirection, 0, 3);
		mtScrollScaling = Math.clamp(mtScrollScaling, 0, 1);
		sortOrder = Math.clamp(sortOrder, 0, 3);
		settingsTheme = Math.clamp(settingsTheme, 0, Theme.values().length - 1);
		if (inventoryLayout == null) inventoryLayout = new LinkedHashMap<>();
		inventoryLayout.entrySet().removeIf(slot -> slot.getKey() == null || slot.getValue() == null || slot.getValue().isBlank());
		if (gearSets == null) gearSets = new LinkedHashMap<>();
		gearSets.entrySet().removeIf(g -> g.getKey() == null || g.getValue() == null);
		gearSets.values().forEach(g -> g.entrySet().removeIf(i -> i.getKey() == null || i.getValue() == null));
		gearSet = Math.clamp(gearSet, 1, InventoryTools.GEAR_SETS);
		if (lockedSlots == null) lockedSlots = new LinkedHashSet<>();
		lockedSlots.removeIf(i -> i == null || i < 0 || i > 35);
		if (!contains(REFILL_USES, refillToolUses)) refillToolUses = 0;
		if (craftRecipes == null) craftRecipes = new ArrayList<>();
		craftRecipes.replaceAll(r -> r != null && r.size() == 10 && !r.contains(null) ? r : new ArrayList<>());
		if (favouriteTrades == null) favouriteTrades = new LinkedHashSet<>();
		if (brewSetups == null) brewSetups = new LinkedHashMap<>();
		brewSetups.entrySet().removeIf(s -> s.getKey() == null || s.getValue() == null);
		for (BrewSetup s : brewSetups.values()) {
			if (s.stands == null) s.stands = new ArrayList<>();
			s.stands.removeIf(java.util.Objects::isNull);
		}
		if (brewPotions == null) brewPotions = new ArrayList<>();
		brewPotions.removeIf(p -> p == null || p.name == null || p.name.isBlank() || p.steps == null || p.steps.contains(null));
		if (brewSelected == null) brewSelected = "swiftness";
		brewExtra = Math.clamp(brewExtra, 0, 2);
		brewThrown = Math.clamp(brewThrown, 0, 2);
		brewRounds = Math.clamp(brewRounds, 0, 100);
		if (macros == null) macros = new ArrayList<>();
		macros.replaceAll(m -> m == null ? "" : m);
		while (macros.size() < Macros.COUNT) macros.add("");
		if (worldMacros == null) worldMacros = new LinkedHashMap<>();
		worldMacros.entrySet().removeIf(w -> w.getKey() == null || w.getValue() == null);
		for (WorldMacros wm : worldMacros.values()) {
			if (wm.name == null) wm.name = "";
			if (wm.macros == null) wm.macros = new ArrayList<>();
			wm.macros.replaceAll(m -> m == null ? "" : m);
			while (wm.macros.size() < Macros.COUNT) wm.macros.add("");
		}

		if (profiles == null) profiles = new LinkedHashMap<>();
		profiles.values().removeIf(java.util.Objects::isNull);
		if (activeProfile == null || activeProfile.isBlank()) activeProfile = DEFAULT_PROFILE;
	}

	/** An info panel size rounded to the nearest 5% and kept between 50% and 150%. */
	static float roundInfoScale(float scale) {
		return Math.clamp(Math.round(scale / INFO_SCALE_STEP) * INFO_SCALE_STEP, INFO_SCALE_MIN, INFO_SCALE_MAX);
	}

	private static boolean contains(int[] values, int v) {
		for (int x : values) if (x == v) return true;
		return false;
	}

	/** Saves to a temporary file first, then swaps it in, so a crash mid-save can't leave half a file. */
	public static void save() {
		instance.profiles.put(instance.activeProfile, instance.snapshot());
		Path file = file();
		Path tmp = file.resolveSibling("mobcounter.json.tmp");
		try {
			Files.createDirectories(file.getParent());
			try (Writer writer = Files.newBufferedWriter(tmp)) {
				GSON.toJson(instance, writer);
			}
			try {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (Exception e) {
			MobCounterClient.LOGGER.warn("Could not save {}", file, e);
		}
	}

	/** Puts the counter's settings back to their defaults (not ESP, not the counter on/off). */
	public void resetDisplay() {
		MobCounterConfig d = new MobCounterConfig();
		colours = d.colours;
		titleColor = d.titleColor;
		range = d.range;
		showHeads = d.showHeads;
		showNames = d.showNames;
		showBackground = d.showBackground;
		splitBabies = d.splitBabies;
		hudX = d.hudX;
		hudY = d.hudY;
		infoX = d.infoX;
		infoY = d.infoY;
		compact = d.compact;
		showChunkCount = d.showChunkCount;
	}

	// ---------------------------------------------------------------- profiles

	/** This config's settings as JSON, without the profile list itself. */
	private JsonObject snapshot() {
		JsonObject json = GSON.toJsonTree(this).getAsJsonObject();
		for (String key : NOT_IN_PROFILE) json.remove(key);
		return json;
	}

	/** Profile names, in the order they were made (the active one is always included). */
	public List<String> profileNames() {
		List<String> names = new ArrayList<>(profiles.keySet());
		if (!names.contains(activeProfile)) names.add(0, activeProfile);
		return names;
	}

	/** Switches to another profile: the current settings are kept under the current name first. */
	public static void switchProfile(String name) {
		MobCounterConfig cfg = instance;
		if (name.equals(cfg.activeProfile)) return;
		cfg.profiles.put(cfg.activeProfile, cfg.snapshot());
		JsonObject saved = cfg.profiles.get(name);
		MobCounterConfig loaded = new MobCounterConfig();
		if (saved != null) {
			loaded.readFrom(saved, new ArrayList<>());
			loaded.sanitize(new ArrayList<>());
		}
		cfg.copySettingsFrom(loaded);
		cfg.activeProfile = name;
		COLOUR_CACHE.clear();
		save();
	}

	/** Switches to the next profile in the list (wraps around); returns its name. */
	public static String nextProfile() {
		List<String> names = instance.profileNames();
		int i = names.indexOf(instance.activeProfile);
		String next = names.get((i + 1) % names.size());
		switchProfile(next);
		return next;
	}

	/** Saves the current settings as a new profile (or over an existing one) and makes it the active one. */
	public static void saveAsProfile(String name) {
		MobCounterConfig cfg = instance;
		cfg.profiles.put(cfg.activeProfile, cfg.snapshot());
		cfg.activeProfile = name;
		save();
	}

	/** Deletes a profile. The last profile can't be deleted; deleting the active one switches to another first. */
	public static boolean deleteProfile(String name) {
		MobCounterConfig cfg = instance;
		List<String> names = cfg.profileNames();
		if (names.size() <= 1 || !names.contains(name)) return false;
		if (name.equals(cfg.activeProfile)) {
			switchProfile(names.get(names.indexOf(name) == 0 ? 1 : 0));
		}
		cfg.profiles.remove(name);
		save();
		return true;
	}

	private void copySettingsFrom(MobCounterConfig other) {
		for (Field f : MobCounterConfig.class.getDeclaredFields()) {
			int mod = f.getModifiers();
			if (Modifier.isStatic(mod) || !Modifier.isPublic(mod) || NOT_IN_PROFILE.contains(f.getName())) continue;
			try {
				f.set(this, f.get(other));
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	// ---------------------------------------------------------------- alerts

	/** Whether this mob type is marked for alerts. */
	public boolean alertFor(String id) {
		MobSetting m = mobs.get(id);
		return m != null && m.alert != null && m.alert;
	}

	/** Whether alerts are on and at least one mob is marked for them. */
	public boolean hasAlerts() {
		if (!alertsEnabled) return false;
		for (MobSetting m : mobs.values()) if (m != null && m.alert != null && m.alert) return true;
		return false;
	}

	// ---------------------------------------------------------------- per mob type

	public boolean espForKind(MobKind kind) {
		return espKinds.getOrDefault(kind.id, kind.defaultEsp);
	}

	public void setEspForKind(MobKind kind, boolean value) {
		espKinds.put(kind.id, value);
	}

	public String colorString(MobKind kind) {
		return colours.getOrDefault(kind.id, formatColor(kind.defaultColor));
	}

	public void setColorString(MobKind kind, String value) {
		colours.put(kind.id, value);
	}

	/** Colour for a mob kind as 0xAARRGGBB. */
	public int color(MobKind kind) {
		Integer c = parseColor(colorString(kind));
		return c != null ? c : kind.defaultColor;
	}

	public int titleColor() {
		Integer c = parseColor(titleColor);
		return c != null ? c : 0xFFFFAA00;
	}

	/** Colour for found containers as 0xAARRGGBB (the alpha is the transparency the player picked). */
	public int highlightColor() {
		Integer c = parseColor(chestHighlightColor);
		return c != null ? c : 0xFF55FF55;
	}

	// ---------------------------------------------------------------- per mob

	public @Nullable MobSetting mob(String id) {
		return mobs.get(id);
	}

	/** Gets or creates the per-mob setting; call {@link #cleanMobs()} afterwards to drop defaults. */
	public MobSetting mobForEdit(String id) {
		return mobs.computeIfAbsent(id, k -> new MobSetting());
	}

	/** Removes per-mob entries that are back to defaults so the file stays short. */
	public void cleanMobs() {
		mobs.values().removeIf(m -> m == null || m.isDefault());
	}

	/** Colour for a particular mob type: its own colour if set, otherwise its kind's colour. */
	public int colorFor(String id, MobKind kind) {
		MobSetting m = mobs.get(id);
		if (m != null && m.color != null) {
			Integer c = parseColor(m.color);
			if (c != null) return c;
		}
		return color(kind);
	}

	/** Whether a mob type should get ESP (mob type switched on, and the mob itself not switched off). */
	public boolean espFor(String id, MobKind kind) {
		MobSetting m = mobs.get(id);
		if (m != null && m.esp != null) return m.esp;
		return espForKind(kind);
	}

	// ---------------------------------------------------------------- colours

	/**
	 * Parses "#RRGGBB" (solid) or "#RRGGBBAA" (AA = how solid it is: FF solid, 80 half see-through, 00 invisible)
	 * into an ARGB colour, or null if invalid. The "#" is optional.
	 */
	public static @Nullable Integer parseColor(@Nullable String s) {
		if (s == null) return null;
		Integer cached = COLOUR_CACHE.get(s);
		if (cached != null) return cached;
		String hex = s.trim();
		if (!HEX.matcher(hex).matches()) return null;
		if (hex.startsWith("#")) hex = hex.substring(1);
		int argb = hex.length() == 6
				? 0xFF000000 | Integer.parseInt(hex, 16)
				: (Integer.parseUnsignedInt(hex.substring(6, 8), 16) << 24) | Integer.parseInt(hex.substring(0, 6), 16);
		if (COLOUR_CACHE.size() > 512) COLOUR_CACHE.clear();
		COLOUR_CACHE.put(s, argb);
		return argb;
	}

	/** "#RRGGBB", ignoring any transparency. */
	public static String formatColor(int argb) {
		return String.format("#%06X", argb & 0xFFFFFF);
	}

	/** "#RRGGBB" for a solid colour, "#RRGGBBAA" for a see-through one. */
	public static String formatArgb(int argb) {
		int a = argb >>> 24;
		return a == 0xFF ? formatColor(argb) : String.format("#%06X%02X", argb & 0xFFFFFF, a);
	}

	/** "ff8800" -> "#FF8800", "ff880080" -> "#FF880080", "ff8800ff" -> "#FF8800". Only call with a valid colour. */
	private static String normalise(String colour) {
		return formatArgb(parseColor(colour));
	}
}
