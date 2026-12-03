package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Counts the mobs near the player, grouped by type. Runs a few times per second rather
 * than every frame so it stays cheap even next to big mob farms.
 */
final class MobScanner {
	/** How often to rescan, in client ticks (20 ticks = 1 second). */
	private static final int SCAN_INTERVAL = 5;

	/** One line of the list: a mob type and how many are nearby. {@code sample} is used to draw the head (may be null). */
	record Group(Component name, MobKind kind, int count, Mob sample) {}

	private static List<Group> groups = Collections.emptyList();
	private static int total = 0;
	private static int ticksUntilScan = 0;

	private MobScanner() {}

	static List<Group> groups() {
		return groups;
	}

	static int total() {
		return total;
	}

	static void clear() {
		groups = Collections.emptyList();
		total = 0;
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

		int range = MobCounterConfig.get().range;
		AABB box = client.player.getBoundingBox().inflate(range);
		List<Mob> mobs = client.level.getEntitiesOfClass(Mob.class, box,
				mob -> mob.isAlive() && mob.distanceTo(client.player) <= range);

		// Count per type, remembering the nearest mob of each type to draw its head.
		Map<EntityType<?>, Mob> nearest = new LinkedHashMap<>();
		Map<EntityType<?>, Integer> counts = new LinkedHashMap<>();
		for (Mob mob : mobs) {
			EntityType<?> type = mob.getType();
			counts.merge(type, 1, Integer::sum);
			Mob current = nearest.get(type);
			if (current == null || mob.distanceToSqr(client.player) < current.distanceToSqr(client.player)) {
				nearest.put(type, mob);
			}
		}

		List<Group> newGroups = new ArrayList<>(counts.size());
		counts.forEach((type, count) -> newGroups.add(new Group(
				type.getDescription(), MobKind.of(type.getCategory()), count, nearest.get(type))));
		newGroups.sort(Comparator.comparingInt(Group::count).reversed()
				.thenComparing(g -> g.name().getString()));

		groups = newGroups;
		total = mobs.size();
	}
}
