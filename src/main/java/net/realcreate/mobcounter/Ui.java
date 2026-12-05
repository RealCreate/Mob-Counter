package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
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

	private Ui() {}

	/**
	 * True for the left mouse button. The button numbers differ between 26.2 (GLFW: left = 0) and
	 * 26.3 (SDL: left = 1), so look it up by name at runtime.
	 */
	static boolean isLeftClick(MouseButtonEvent event) {
		return event.button() == InputConstants.getKey("key.mouse.left").getValue();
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
		addPreview(groups, EntityTypes.ZOMBIE, 5, false);
		addPreview(groups, EntityTypes.SKELETON, 3, false);
		addPreview(groups, EntityTypes.COW, 2, false);
		if (MobCounterConfig.get().splitBabies) addPreview(groups, EntityTypes.COW, 1, true);
		addPreview(groups, EntityTypes.SQUID, 1, false);
		return groups;
	}

	private static void addPreview(List<MobScanner.Group> groups, EntityType<? extends Mob> type, int count, boolean baby) {
		Minecraft mc = Minecraft.getInstance();
		Mob sample = null;
		if (mc.level != null) {
			try {
				sample = type.create(mc.level, EntitySpawnReason.LOAD);
				if (sample != null && baby) sample.setBaby(true);
			} catch (RuntimeException ignored) {
			}
		}
		Component name = baby ? Component.translatable("mobcounter.hud.baby", type.getDescription()) : type.getDescription();
		groups.add(new MobScanner.Group(type, name, MobKind.of(type.getCategory()), count, sample, baby));
	}

	/** Real counter rows if the counter is on and has mobs, otherwise sample rows. */
	static List<MobScanner.Group> rowsOrPreview(List<MobScanner.Group> preview) {
		return MobCounterConfig.get().enabled && !MobScanner.groups().isEmpty() ? MobScanner.groups() : preview;
	}

	static int total(List<MobScanner.Group> groups) {
		return groups == MobScanner.groups() ? MobScanner.total() : groups.stream().mapToInt(MobScanner.Group::count).sum();
	}
}
