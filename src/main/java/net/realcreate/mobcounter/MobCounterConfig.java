package net.realcreate.mobcounter;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Settings saved to config/mobcounter.json. */
public final class MobCounterConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("mobcounter.json");

	public static final int[] RANGES = {16, 32, 48, 64, 96, 128};
	public static final int[] ESP_RANGES = {16, 32, 64, 96, 128, 192, 256};

	private static MobCounterConfig instance = new MobCounterConfig();

	// Colours are stored as "#RRGGBB" so the file is easy to edit by hand.
	public String hostileColor = "#FF5555";
	public String passiveColor = "#55FF55";
	public String waterColor = "#55FFFF";
	public String ambientColor = "#AAAAAA";
	public String otherColor = "#FFFF55";
	public String titleColor = "#FFAA00";

	/** Position of the box, as a fraction (0..1) of the free space on screen. Keeps its place when the window is resized. */
	public float hudX = 0.0f;
	public float hudY = 0.0f;

	public int range = 32;
	public boolean showHeads = true;
	public boolean showNames = true;
	public boolean showBackground = true;
	/** Remembered between sessions so the list comes back after a restart. */
	public boolean enabled = false;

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
	public boolean espHostile = true;
	public boolean espPassive = true;
	public boolean espWater = true;
	public boolean espAmbient = false;
	public boolean espOther = true;

	/** Per-mob settings, keyed by mob id (e.g. "minecraft:zombie"). Missing = use the mob type's settings. */
	public Map<String, MobSetting> mobs = new LinkedHashMap<>();

	/** Overrides for one kind of mob. */
	public static final class MobSetting {
		/** Whether this mob gets ESP: true/false, or null to follow its mob type. */
		public Boolean esp = null;
		/** Own colour ("#RRGGBB"), or null to use the mob type's colour. */
		public String color = null;

		boolean isDefault() {
			return esp == null && color == null;
		}
	}

	public static MobCounterConfig get() {
		return instance;
	}

	public static void load() {
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE)) {
				MobCounterConfig loaded = GSON.fromJson(reader, MobCounterConfig.class);
				if (loaded != null) {
					instance = loaded;
				}
			} catch (Exception e) {
				MobCounterClient.LOGGER.warn("Could not read {}, using defaults", FILE, e);
			}
		}
		instance.sanitize();
	}

	public static void save() {
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer writer = Files.newBufferedWriter(FILE)) {
				GSON.toJson(instance, writer);
			}
		} catch (Exception e) {
			MobCounterClient.LOGGER.warn("Could not save {}", FILE, e);
		}
	}

	public boolean espForKind(MobKind kind) {
		return switch (kind) {
			case HOSTILE -> espHostile;
			case PASSIVE -> espPassive;
			case WATER -> espWater;
			case AMBIENT -> espAmbient;
			case OTHER -> espOther;
		};
	}

	public void setEspForKind(MobKind kind, boolean value) {
		switch (kind) {
			case HOSTILE -> espHostile = value;
			case PASSIVE -> espPassive = value;
			case WATER -> espWater = value;
			case AMBIENT -> espAmbient = value;
			case OTHER -> espOther = value;
		}
	}

	public MobSetting mob(String id) {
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

	private void sanitize() {
		if (mobs == null) mobs = new LinkedHashMap<>();
		cleanMobs();
		espLineWidth = Math.clamp(espLineWidth, 1, 3);
		boolean validEspRange = false;
		for (int r : ESP_RANGES) validEspRange |= r == espRange;
		if (!validEspRange) espRange = 64;
		hudX = Math.clamp(hudX, 0f, 1f);
		hudY = Math.clamp(hudY, 0f, 1f);
		boolean validRange = false;
		for (int r : RANGES) validRange |= r == range;
		if (!validRange) range = 32;
		MobCounterConfig d = new MobCounterConfig();
		if (parseColor(hostileColor) == null) hostileColor = d.hostileColor;
		if (parseColor(passiveColor) == null) passiveColor = d.passiveColor;
		if (parseColor(waterColor) == null) waterColor = d.waterColor;
		if (parseColor(ambientColor) == null) ambientColor = d.ambientColor;
		if (parseColor(otherColor) == null) otherColor = d.otherColor;
		if (parseColor(titleColor) == null) titleColor = d.titleColor;
	}

	public String colorString(MobKind kind) {
		return switch (kind) {
			case HOSTILE -> hostileColor;
			case PASSIVE -> passiveColor;
			case WATER -> waterColor;
			case AMBIENT -> ambientColor;
			case OTHER -> otherColor;
		};
	}

	public void setColorString(MobKind kind, String value) {
		switch (kind) {
			case HOSTILE -> hostileColor = value;
			case PASSIVE -> passiveColor = value;
			case WATER -> waterColor = value;
			case AMBIENT -> ambientColor = value;
			case OTHER -> otherColor = value;
		}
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

	/** Parses "#RRGGBB" or "RRGGBB" into an opaque ARGB colour, or null if invalid. */
	public static Integer parseColor(String s) {
		if (s == null) return null;
		String hex = s.trim();
		if (hex.startsWith("#")) hex = hex.substring(1);
		if (hex.length() != 6) return null;
		try {
			return 0xFF000000 | Integer.parseInt(hex, 16);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	public static String formatColor(int argb) {
		return String.format("#%06X", argb & 0xFFFFFF);
	}
}
