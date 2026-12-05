package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds the chunks with the most entities (mobs, items, minecarts...) among the ones your game has
 * loaded. Crowded chunks are what usually slows a server down (mob farms, item pile-ups).
 */
final class LagFinder {
	/** One crowded chunk: where it is, how many entities, the most common types, and where they are on average. */
	record ChunkReport(ChunkPos chunk, int entities, int mobs, List<Map.Entry<EntityType<?>, Integer>> topTypes,
			double avgX, double avgY, double avgZ) {
		Component topTypesText(int max) {
			Component out = Component.empty();
			for (int i = 0; i < Math.min(max, topTypes.size()); i++) {
				var e = topTypes.get(i);
				if (i > 0) out = out.copy().append(", ");
				out = out.copy().append(e.getValue() + "× ").append(e.getKey().getDescription());
			}
			return out;
		}
	}

	private LagFinder() {}

	/** All loaded chunks that have entities, most crowded first. */
	static List<ChunkReport> scan(Minecraft client) {
		if (client.level == null) return List.of();
		Map<ChunkPos, List<Entity>> byChunk = new HashMap<>();
		for (Entity e : client.level.entitiesForRendering()) {
			if (e == client.player || e.isRemoved()) continue;
			byChunk.computeIfAbsent(e.chunkPosition(), c -> new ArrayList<>()).add(e);
		}
		List<ChunkReport> reports = new ArrayList<>();
		for (var entry : byChunk.entrySet()) {
			List<Entity> list = entry.getValue();
			Map<EntityType<?>, Integer> types = new LinkedHashMap<>();
			int mobs = 0;
			double x = 0, y = 0, z = 0;
			for (Entity e : list) {
				types.merge(e.getType(), 1, Integer::sum);
				if (e instanceof net.minecraft.world.entity.Mob) mobs++;
				x += e.getX();
				y += e.getY();
				z += e.getZ();
			}
			List<Map.Entry<EntityType<?>, Integer>> top = new ArrayList<>(types.entrySet());
			top.sort(Map.Entry.<EntityType<?>, Integer>comparingByValue().reversed());
			int n = list.size();
			reports.add(new ChunkReport(entry.getKey(), n, mobs, top, x / n, y / n, z / n));
		}
		reports.sort(Comparator.comparingInt(ChunkReport::entities).reversed());
		return reports;
	}

	/** Puts a marker (box around the chunk, tracer line) on a chunk. */
	static void mark(Minecraft client, ChunkReport r) {
		ChunkPos c = r.chunk();
		double y = r.avgY();
		Marker.set(new Marker.Target(
				new net.minecraft.world.phys.Vec3(c.getMiddleBlockX() + 0.5, y + 1, c.getMiddleBlockZ() + 0.5),
				new net.minecraft.world.phys.AABB(c.getMinBlockX(), y - 2, c.getMinBlockZ(), c.getMinBlockX() + 16, y + 4, c.getMinBlockZ() + 16),
				Component.translatable("mobcounter.lag.marker", r.entities()), 0xFFFF5555, 8));
	}
}
