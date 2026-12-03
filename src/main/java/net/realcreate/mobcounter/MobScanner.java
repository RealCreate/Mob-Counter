package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds every mob within range of the player. Runs a few times per second rather than
 * every frame so it stays cheap even with large mob farms nearby.
 */
final class MobScanner {
	/** How often to rescan, in client ticks (20 ticks = 1 second). */
	private static final int SCAN_INTERVAL = 5;

	/** One mob in the list. */
	record Entry(Component typeName, Component customName, Kind kind, int distance) {}

	/** One line of the grouped view. */
	record Group(Component typeName, Kind kind, int count, int nearest) {}

	/** Broad mob type, used for the colour tag next to each mob. */
	enum Kind {
		HOSTILE("mobcounter.kind.hostile", 0xFFFF5555),
		PASSIVE("mobcounter.kind.passive", 0xFF55FF55),
		WATER("mobcounter.kind.water", 0xFF55FFFF),
		AMBIENT("mobcounter.kind.ambient", 0xFFAAAAAA),
		OTHER("mobcounter.kind.other", 0xFFFFFF55);

		final String key;
		final int color;

		Kind(String key, int color) {
			this.key = key;
			this.color = color;
		}

		static Kind of(MobCategory category) {
			return switch (category) {
				case MONSTER -> HOSTILE;
				case CREATURE -> PASSIVE;
				case WATER_CREATURE, WATER_AMBIENT, UNDERGROUND_WATER_CREATURE, AXOLOTLS -> WATER;
				case AMBIENT -> AMBIENT;
				default -> OTHER; // villagers, golems, etc.
			};
		}
	}

	private static List<Entry> entries = Collections.emptyList();
	private static List<Group> groups = Collections.emptyList();
	private static int ticksUntilScan = 0;

	private MobScanner() {}

	static List<Entry> entries() {
		return entries;
	}

	static List<Group> groups() {
		return groups;
	}

	static void clear() {
		entries = Collections.emptyList();
		groups = Collections.emptyList();
		ticksUntilScan = 0;
	}

	static void forceRescan() {
		ticksUntilScan = 0;
	}

	static void tick(Minecraft client) {
		if (client.player == null || client.level == null) {
			clear();
			return;
		}
		if (--ticksUntilScan > 0) {
			return;
		}
		ticksUntilScan = SCAN_INTERVAL;

		int range = MobCounterClient.range();
		AABB box = client.player.getBoundingBox().inflate(range);
		List<Mob> mobs = client.level.getEntitiesOfClass(Mob.class, box,
				mob -> mob.isAlive() && mob.distanceTo(client.player) <= range);

		List<Entry> newEntries = new ArrayList<>(mobs.size());
		for (Mob mob : mobs) {
			EntityType<?> type = mob.getType();
			newEntries.add(new Entry(
					type.getDescription(),
					mob.hasCustomName() ? mob.getCustomName() : null,
					Kind.of(type.getCategory()),
					Math.round(mob.distanceTo(client.player))));
		}
		newEntries.sort(Comparator.comparingInt(Entry::distance));

		// Grouped view: one line per mob type, most common first.
		Map<EntityType<?>, int[]> counts = new LinkedHashMap<>();
		for (Mob mob : mobs) {
			int d = Math.round(mob.distanceTo(client.player));
			int[] c = counts.computeIfAbsent(mob.getType(), t -> new int[]{0, Integer.MAX_VALUE});
			c[0]++;
			c[1] = Math.min(c[1], d);
		}
		List<Group> newGroups = new ArrayList<>(counts.size());
		counts.forEach((type, c) -> newGroups.add(
				new Group(type.getDescription(), Kind.of(type.getCategory()), c[0], c[1])));
		newGroups.sort(Comparator.comparingInt(Group::count).reversed()
				.thenComparingInt(Group::nearest));

		entries = newEntries;
		groups = newGroups;
	}
}
