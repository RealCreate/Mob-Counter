package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Finds the blocks around the player where hostile mobs can spawn: the block below can be spawned on,
 * there is room for a 2-block-tall mob, and it is dark enough. Red = can spawn at any time,
 * yellow = only at night (open to the sky). Drawn by {@link WorldOverlay}.
 */
final class SpawnSpots {
	/** One spot: block position (the air block the mob would stand in) and whether it is "any time". */
	record Spot(int x, int y, int z, boolean always) {}

	/** Recompute twice a second; light and blocks don't change that fast. */
	private static final int INTERVAL = 10;
	/** How far above and below the player to look. */
	private static final int VERTICAL = 12;
	/** At most this many spots are drawn (the nearest ones). */
	static final int MAX_SPOTS = 3000;
	/** Sky light drops by about 11 levels at night. */
	private static final int NIGHT_DARKENING = 11;

	private static List<Spot> spots = List.of();
	private static int ticksUntilScan = 0;

	private SpawnSpots() {}

	static List<Spot> spots() {
		return spots;
	}

	static void clear() {
		spots = List.of();
		ticksUntilScan = 0;
	}

	static void tick(Minecraft client) {
		if (!MobCounterConfig.get().spawnSpots || client.player == null || client.level == null) {
			if (!spots.isEmpty()) clear();
			return;
		}
		if (--ticksUntilScan > 0) return;
		ticksUntilScan = INTERVAL;
		spots = scan(client.level, client.player.blockPosition(), MobCounterConfig.get().spawnRange);
	}

	static List<Spot> scan(ClientLevel level, BlockPos center, int range) {
		DimensionType dim = level.dimensionType();
		int blockLimit = dim.monsterSpawnBlockLightLimit();
		int lightTest = dim.monsterSpawnLightTest().maxInclusive();
		boolean sky = dim.hasSkyLight();
		int minY = Math.max(level.getMinY() + 1, center.getY() - VERTICAL);
		int maxY = Math.min(level.getMaxY() - 1, center.getY() + VERTICAL);

		List<Spot> found = new ArrayList<>();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos below = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos head = new BlockPos.MutableBlockPos();
		for (int x = center.getX() - range; x <= center.getX() + range; x++) {
			for (int z = center.getZ() - range; z <= center.getZ() + range; z++) {
				if (!level.hasChunk(x >> 4, z >> 4)) continue;
				for (int y = minY; y <= maxY; y++) {
					pos.set(x, y, z);
					BlockState feet = level.getBlockState(pos);
					if (!NaturalSpawner.isValidEmptySpawnBlock(level, pos, feet, feet.getFluidState(), EntityTypes.ZOMBIE)) continue;
					head.set(x, y + 1, z);
					BlockState headState = level.getBlockState(head);
					if (!NaturalSpawner.isValidEmptySpawnBlock(level, head, headState, headState.getFluidState(), EntityTypes.ZOMBIE)) continue;
					below.set(x, y - 1, z);
					if (!level.getBlockState(below).isValidSpawn(level, below, EntityTypes.ZOMBIE)) continue;

					int blockLight = level.getBrightness(LightLayer.BLOCK, pos);
					if (blockLight > blockLimit) continue;
					int skyLight = sky ? level.getBrightness(LightLayer.SKY, pos) : 0;
					if (Math.max(blockLight, skyLight) <= lightTest) {
						found.add(new Spot(x, y, z, true));
					} else if (sky && Math.max(blockLight, skyLight - NIGHT_DARKENING) <= lightTest) {
						found.add(new Spot(x, y, z, false));
					}
				}
			}
		}
		if (found.size() > MAX_SPOTS) {
			found.sort(Comparator.comparingDouble(s -> center.distSqr(new BlockPos(s.x(), s.y(), s.z()))));
			found = new ArrayList<>(found.subList(0, MAX_SPOTS));
		}
		return found;
	}
}
