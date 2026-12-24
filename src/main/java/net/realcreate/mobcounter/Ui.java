package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Small helpers shared by the screens. */
final class Ui {
	/** Colour of section headings ("Colours", "Display", "Keybinds"). */
	static final int HEADER = 0xFFFFE080;
	static final int WHITE = 0xFFFFFFFF;
	static final int GRAY = 0xFFAAAAAA;
	/** Standard button width for the bottom row (Done, Cancel, Reset). */
	static final int BOTTOM_BUTTON_W = 150;

	/** False on the title screen before any world was loaded: items can't be made (or drawn) yet. */
	static boolean itemsReady() {
		return Items.CHEST.builtInRegistryHolder().areComponentsBound();
	}

	/**
	 * A colour the player picked, drawn at {@code baseAlpha} (0-255) on top of its own transparency:
	 * a colour picked 50% see-through and drawn at 0x40 ends up at 0x20.
	 */
	static int withAlpha(int argb, int baseAlpha) {
		int a = baseAlpha * (argb >>> 24) / 255;
		return (a << 24) | (argb & 0xFFFFFF);
	}

	private Ui() {}

	/**
	 * True for the left mouse button. The button numbers differ between 26.2 (GLFW: left = 0) and
	 * 26.3 (SDL: left = 1), so look it up by name at runtime.
	 */
	static boolean isLeftClick(MouseButtonEvent event) {
		return event.button() == InputConstants.getKey("key.mouse.left").getValue();
	}

	/** True for the right mouse button (GLFW: 1, SDL: 3), looked up by name like {@link #isLeftClick}. */
	static boolean isRightClick(MouseButtonEvent event) {
		return event.button() == InputConstants.getKey("key.mouse.right").getValue();
	}

	/** True for the middle mouse button (the wheel), looked up by name like {@link #isLeftClick}. */
	static boolean isMiddleClick(MouseButtonEvent event) {
		return event.button() == InputConstants.getKey("key.mouse.middle").getValue();
	}

	/** Names of the other keybinds that use the same key, e.g. ["Open Map"]. */
	static List<Component> conflicts(KeyMapping key) {
		List<Component> names = new ArrayList<>();
		if (key.isUnbound()) return names;
		for (KeyMapping other : Minecraft.getInstance().options.keyMappings) {
			if (other != key && key.same(other)) names.add(Component.translatable(other.getName()));
		}
		return names;
	}

	/**
	 * Short counts that fit under an item: 999, 1.2k, 12k, 123k, 1.2M. Large counts like 7096 would otherwise
	 * spill over the next item.
	 */
	static String shortCount(long n) {
		if (n < 1000) return String.valueOf(n);
		String[] units = {"k", "M", "G"};
		double v = n;
		int u = -1;
		while (v >= 1000 && u < units.length - 1) {
			v /= 1000;
			u++;
		}
		// One decimal below 10 (7096 -> 7.1k), whole numbers above (12345 -> 12k).
		String num = v < 9.95 ? String.format(java.util.Locale.ROOT, "%.1f", v) : String.valueOf(Math.round(v));
		if (num.endsWith(".0")) num = num.substring(0, num.length() - 2);
		return num + units[u];
	}

	/**
	 * Draws a count in the bottom-right corner of an item at (x, y), like the stack size in the inventory.
	 * Shrunk if it is wider than the item, so it never covers the next one.
	 */
	static void itemCount(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color) {
		int w = font.width(text);
		float scale = w <= 16 ? 1f : Math.max(0.5f, 16f / w);
		graphics.pose().pushMatrix();
		graphics.pose().translate(x + 17, y + 17);
		graphics.pose().scale(scale);
		graphics.text(font, text, -w, -font.lineHeight + 1, color, true);
		graphics.pose().popMatrix();
	}

	private static java.lang.reflect.@Nullable Method blitSprite;
	private static @Nullable Object guiTextured;
	private static boolean spriteLookupDone;

	/**
	 * Draws a GUI sprite (e.g. "hud/heart/full"). Found by reflection because the drawing pipeline class moved
	 * package between 26.2 and 26.3, and one jar runs on both (26.4 has yet another class for it). Returns false
	 * if it couldn't draw.
	 */
	static boolean sprite(GuiGraphicsExtractor graphics, Identifier id, int x, int y, int w, int h, float alpha) {
		if (!spriteLookupDone) {
			spriteLookupDone = true;
			try {
				guiTextured = UiCompat.texturedPipeline();
				for (java.lang.reflect.Method m : GuiGraphicsExtractor.class.getMethods()) {
					Class<?>[] p = m.getParameterTypes();
					if (m.getName().equals("blitSprite") && p.length == 7 && p[0].isInstance(guiTextured)
							&& p[1] == Identifier.class && p[6] == float.class) {
						blitSprite = m;
					}
				}
			} catch (ReflectiveOperationException | RuntimeException e) {
				MobCounterClient.LOGGER.warn("Can't draw GUI sprites, using text instead", e);
			}
		}
		if (blitSprite == null) return false;
		try {
			blitSprite.invoke(graphics, guiTextured, id, x, y, w, h, alpha);
			return true;
		} catch (ReflectiveOperationException | RuntimeException e) {
			blitSprite = null;
			return false;
		}
	}

	/**
	 * Opens a folder in the file manager. The method moved between versions (26.2: Util.getPlatform().openPath,
	 * 26.3: Blaze3D.openPath), so it is found at runtime.
	 */
	static void openFolder(java.nio.file.Path path) {
		try {
			java.nio.file.Files.createDirectories(path);
		} catch (java.io.IOException ignored) {
		}
		try {
			Class.forName("com.mojang.blaze3d.Blaze3D").getMethod("openPath", java.nio.file.Path.class).invoke(null, path);
			return;
		} catch (ReflectiveOperationException | RuntimeException ignored) {
		}
		try {
			Object os = Class.forName("net.minecraft.util.Util").getMethod("getPlatform").invoke(null);
			os.getClass().getMethod("openPath", java.nio.file.Path.class).invoke(os, path);
		} catch (ReflectiveOperationException | RuntimeException e) {
			MobCounterClient.LOGGER.warn("Couldn't open {}", path, e);
		}
	}

	private static final Map<EntityType<?>, Optional<ItemStack>> EGGS = new IdentityHashMap<>();

	/**
	 * The spawn egg for a mob type, or empty if it has none. Returns {@code null} while item data isn't
	 * loaded yet: right after the game starts, before any world has been joined (e.g. settings opened
	 * from the title screen), asking for spawn eggs crashes the game. Not cached in that case.
	 */
	static @Nullable Optional<ItemStack> spawnEgg(EntityType<?> type) {
		Optional<ItemStack> cached = EGGS.get(type);
		if (cached != null) return cached;
		if (!Items.EGG.builtInRegistryHolder().areComponentsBound()) return null;
		Optional<ItemStack> egg;
		try {
			egg = SpawnEggItem.byId(type).map(ItemStack::new);
		} catch (RuntimeException e) {
			return null; // not ready after all; try again next time
		}
		EGGS.put(type, egg);
		return egg;
	}

	/** Sample rows for previews when there are no real mobs nearby. Heads only when a world is loaded. */
	static List<MobScanner.Group> previewGroups() {
		List<MobScanner.Group> groups = new ArrayList<>();
		addPreview(groups, GameCompat.ZOMBIE, 5, false);
		addPreview(groups, GameCompat.SKELETON, 3, false);
		addPreview(groups, GameCompat.COW, 2, false);
		if (MobCounterConfig.get().splitBabies) addPreview(groups, GameCompat.COW, 1, true);
		addPreview(groups, GameCompat.SQUID, 1, false);
		return groups;
	}

	private static void addPreview(List<MobScanner.Group> groups, EntityType<? extends Mob> type, int count, boolean baby) {
		Minecraft mc = Minecraft.getInstance();
		Mob sample = null;
		if (mc.level != null) {
			try {
				sample = previewMob(type, mc.level);
				if (sample != null && baby) sample.setBaby(true);
			} catch (RuntimeException ignored) {
			}
		}
		Component name = baby ? Component.translatable("mobcounter.hud.baby", type.getDescription()) : type.getDescription();
		groups.add(new MobScanner.Group(type, name, MobKind.of(type), count, sample, baby));
	}

	private static int nextPreviewId = -1_000_000;

	/**
	 * A mob made only to be drawn (not added to the world). It gets a made-up negative id: drawing a mob
	 * that has no id yet fails ("Tried to access entity ID before ID assignment").
	 */
	static <T extends Mob> @Nullable T previewMob(EntityType<T> type, net.minecraft.world.level.Level level) {
		T mob = type.create(level, EntitySpawnReason.LOAD);
		if (mob != null) mob.setId(nextPreviewId--);
		return mob;
	}

	/** A square in the given colour, as the text of a button that opens the colour picker. */
	static Component swatchText(String colour) {
		Integer c = MobCounterConfig.parseColor(colour);
		return Component.literal("█").withColor(c != null ? c & 0xFFFFFF : 0xFFFFFF);
	}

	/** The text, cut off with "..." if it is wider than {@code room}. */
	static Component fit(Font font, Component text, int room) {
		if (font.width(text) <= room) return text;
		String cut = font.plainSubstrByWidth(text.getString(), Math.max(0, room - font.width("...")));
		return Component.literal(cut + "...").withStyle(text.getStyle());
	}

	/** Breaks a text into lines for a tooltip. */
	static List<Component> wrap(Font font, String text, int width) {
		List<Component> lines = new ArrayList<>();
		for (String paragraph : text.split("\n")) {
			StringBuilder line = new StringBuilder();
			for (String word : paragraph.split(" ")) {
				if (!line.isEmpty() && font.width(line + " " + word) > width) {
					lines.add(Component.literal(line.toString()));
					line.setLength(0);
				}
				if (!line.isEmpty()) line.append(' ');
				line.append(word);
			}
			lines.add(Component.literal(line.toString()));
		}
		return lines;
	}

	/** Real counter rows if the counter is on and has mobs, otherwise sample rows. */
	static List<MobScanner.Group> rowsOrPreview(List<MobScanner.Group> preview) {
		return MobCounterConfig.get().enabled && !MobScanner.groups().isEmpty() ? MobScanner.groups() : preview;
	}

	static int total(List<MobScanner.Group> groups) {
		return groups == MobScanner.groups() ? MobScanner.total() : groups.stream().mapToInt(MobScanner.Group::count).sum();
	}
}
