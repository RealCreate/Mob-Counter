package net.realcreate.mobcounter;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Settings saved to config/mobcounter.json. */
public final class MobCounterConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("mobcounter.json");

	public static final int[] RANGES = {16, 32, 48, 64, 96, 128};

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

	private void sanitize() {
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
