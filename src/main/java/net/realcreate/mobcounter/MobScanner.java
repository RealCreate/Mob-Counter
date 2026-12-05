package net.realcreate.mobcounter;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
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
import java.util.UUID;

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
	/** Mobs and all entities in the chunk the player is standing in (only worked out when that line is on). */
	private static int chunkMobs = 0, chunkEntities = 0;

	/** Alert mobs seen recently: mob -> game time it was last seen. A mob alerts again after being gone for a while. */
	private static final Map<UUID, Long> alertSeen = new HashMap<>();
	/** Mob type -> game time of its last alert, so a stream of the same mob doesn't flood the chat. */
	private static final Map<EntityType<?>, Long> lastAlert = new HashMap<>();
	private static final long ALERT_FORGET_TICKS = 30 * 20;
	private static final long ALERT_COOLDOWN_TICKS = 5 * 20;
	/** Number of alerts shown since the game started (used by the game test). */
	static int alertsShown = 0;

	private MobScanner() {}

	static List<Group> groups() {
		return groups;
	}

	static int total() {
		return total;
	}

	static int chunkMobs() {
		return chunkMobs;
	}

	static int chunkEntities() {
		return chunkEntities;
	}

	static void clear() {
		groups = Collections.emptyList();
		total = 0;
		chunkMobs = 0;
		chunkEntities = 0;
		alertSeen.clear();
		lastAlert.clear();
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
		int alertRange = cfg.hasAlerts() ? cfg.alertRange : 0;
		int searchRange = Math.max(range, Math.max(espRange, alertRange));
		AABB box = client.player.getBoundingBox().inflate(searchRange);
		List<Mob> found = client.level.getEntitiesOfClass(Mob.class, box,
				mob -> mob.isAlive() && mob.distanceTo(client.player) <= searchRange);

		List<Mob> mobs = new ArrayList<>(found.size());
		List<Mob> espTargets = new ArrayList<>();
		List<Mob> alertMobs = new ArrayList<>();
		for (Mob mob : found) {
			float distance = mob.distanceTo(client.player);
			if (distance <= range) mobs.add(mob);
			if (distance <= espRange && MobEsp.wants(mob)) espTargets.add(mob);
			if (distance <= alertRange && cfg.alertFor(MobEsp.id(mob.getType()))) alertMobs.add(mob);
		}
		MobEsp.setTargets(espTargets);
		checkAlerts(client, alertMobs);

		if (cfg.showChunkCount) {
			ChunkPos chunk = client.player.chunkPosition();
			AABB column = new AABB(chunk.getMinBlockX(), client.level.getMinY(), chunk.getMinBlockZ(),
					chunk.getMinBlockX() + 16, client.level.getMaxY() + 1, chunk.getMinBlockZ() + 16);
			chunkMobs = client.level.getEntitiesOfClass(Mob.class, column, Mob::isAlive).size();
			chunkEntities = client.level.getEntitiesOfClass(Entity.class, column, e -> e.isAlive() && e != client.player).size();
		}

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

	/** Chat message and sound for alert mobs that just came near (one line per mob type). */
	private static void checkAlerts(Minecraft client, List<Mob> alertMobs) {
		long now = client.level.getGameTime();
		Map<EntityType<?>, List<Mob>> fresh = new LinkedHashMap<>();
		for (Mob mob : alertMobs) {
			Long seen = alertSeen.put(mob.getUUID(), now);
			if (seen == null) fresh.computeIfAbsent(mob.getType(), t -> new ArrayList<>()).add(mob);
		}
		alertSeen.values().removeIf(t -> now - t > ALERT_FORGET_TICKS);

		boolean sound = false;
		for (Map.Entry<EntityType<?>, List<Mob>> e : fresh.entrySet()) {
			Long last = lastAlert.get(e.getKey());
			if (last != null && now - last < ALERT_COOLDOWN_TICKS) continue;
			lastAlert.put(e.getKey(), now);
			Mob nearest = e.getValue().get(0);
			for (Mob m : e.getValue()) if (m.distanceToSqr(client.player) < nearest.distanceToSqr(client.player)) nearest = m;
			int color = MobEsp.colorOf(nearest) & 0xFFFFFF;
			Component name = e.getValue().size() > 1
					? Component.literal(e.getValue().size() + "× ").append(e.getKey().getDescription())
					: e.getKey().getDescription();
			client.player.sendSystemMessage(Component.translatable("mobcounter.alert",
					name.copy().withColor(color), Math.round(nearest.distanceTo(client.player)), direction(client, nearest))
					.withStyle(ChatFormatting.GOLD));
			alertsShown++;
			sound = true;
		}
		if (sound && MobCounterConfig.get().alertSound) {
			client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1.6f));
		}
	}

	/** Compass direction from the player to a mob: "N", "NE", "E"... (north is -Z in Minecraft). */
	static String direction(Minecraft client, Entity target) {
		double dx = target.getX() - client.player.getX();
		double dz = target.getZ() - client.player.getZ();
		String[] names = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
		double angle = Math.toDegrees(Math.atan2(-dx, dz)); // 0 = south, 90 = west
		int i = (int) Math.floorMod(Math.round(angle / 45.0), 8);
		return names[i];
	}
}
