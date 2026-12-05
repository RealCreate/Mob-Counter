package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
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

	/**
	 * One line of the list: a mob type and how many are nearby. {@code sample} is used to draw the head (may be null).
	 * With "Babies separately" on, babies get their own line ({@code baby} = true) right below the adults.
	 */
	record Group(EntityType<?> type, Component name, MobKind kind, int count, @Nullable Mob sample, boolean baby) {
		Group(EntityType<?> type, Component name, MobKind kind, int count, @Nullable Mob sample) {
			this(type, name, kind, count, sample, false);
		}
	}

	/** Mob type + baby or not: what one line of the list counts. */
	private record Key(EntityType<?> type, boolean baby) {}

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
		MobEsp.clear();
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

		MobCounterConfig cfg = MobCounterConfig.get();
		int range = cfg.range;
		int espRange = cfg.espEnabled ? cfg.espRange : 0;
		int searchRange = Math.max(range, espRange);
		AABB box = client.player.getBoundingBox().inflate(searchRange);
		List<Mob> found = client.level.getEntitiesOfClass(Mob.class, box,
				mob -> mob.isAlive() && mob.distanceTo(client.player) <= searchRange);

		List<Mob> mobs = new ArrayList<>(found.size());
		List<Mob> espTargets = new ArrayList<>();
		for (Mob mob : found) {
			float distance = mob.distanceTo(client.player);
			if (distance <= range) mobs.add(mob);
			if (distance <= espRange && MobEsp.wants(mob)) espTargets.add(mob);
		}
		MobEsp.setTargets(espTargets);

		// Count per type (and adult/baby), remembering the nearest mob of each to draw its head.
		boolean splitBabies = cfg.splitBabies;
		Map<Key, Mob> nearest = new LinkedHashMap<>();
		Map<Key, Integer> counts = new LinkedHashMap<>();
		Map<EntityType<?>, Integer> typeTotals = new HashMap<>();
		for (Mob mob : mobs) {
			Key key = new Key(mob.getType(), splitBabies && mob.isBaby());
			counts.merge(key, 1, Integer::sum);
			typeTotals.merge(key.type(), 1, Integer::sum);
			Mob current = nearest.get(key);
			if (current == null || mob.distanceToSqr(client.player) < current.distanceToSqr(client.player)) {
				nearest.put(key, mob);
			}
		}

		List<Group> newGroups = new ArrayList<>(counts.size());
		counts.forEach((key, count) -> {
			EntityType<?> type = key.type();
			Component name = key.baby() ? Component.translatable("mobcounter.hud.baby", type.getDescription()) : type.getDescription();
			newGroups.add(new Group(type, name, MobKind.of(type.getCategory()), count, nearest.get(key), key.baby()));
		});
		// Hostile mobs first (so they are never pushed into "+N more types"), then the most common type
		// (adults and babies together), then A-Z; a type's baby line comes right after its adult line.
		newGroups.sort(Comparator.<Group>comparingInt(g -> g.kind() == MobKind.HOSTILE ? 0 : 1)
				.thenComparing(Comparator.<Group>comparingInt(g -> typeTotals.get(g.type())).reversed())
				.thenComparing(g -> g.type().getDescription().getString())
				.thenComparing(g -> String.valueOf(EntityType.getKey(g.type())))
				.thenComparing(Group::baby));

		groups = newGroups;
		total = mobs.size();
	}
}
