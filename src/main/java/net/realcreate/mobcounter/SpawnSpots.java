package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;

import org.jspecify.annotations.Nullable;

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

	/**
	 * One full scan is spread over this many ticks (half a second), a few columns of blocks per tick, so a big
	 * range doesn't make the game stutter. The spots shown are from the last finished scan.
	 */
	private static final int SCAN_TICKS = 10;
	/** How far above and below the player to look. */
	private static final int VERTICAL = 12;
	/** At most this many spots are drawn (the nearest ones). */
	static final int MAX_SPOTS = 2000;
	/** Sky light drops by about 11 levels at night. */
	private static final int NIGHT_DARKENING = 11;

	private static List<Spot> spots = List.of();
	/** The scan in progress: centre, range, next x column, and what it found so far (null = none running). */
	private static @Nullable BlockPos scanCenter;
	private static int scanRange, scanX;
	private static List<Spot> scanFound = new ArrayList<>();

	private SpawnSpots() {}

	static List<Spot> spots() {
		return spots;
	}

	static void clear() {
		spots = List.of();
		scanCenter = null;
	}

	static void tick(Minecraft client) {
		if (!MobCounterConfig.get().spawnSpots || client.player == null || client.level == null) {
			if (!spots.isEmpty() || scanCenter != null) clear();
			return;
		}
		if (scanCenter == null) {
			scanCenter = client.player.blockPosition();
			scanRange = MobCounterConfig.get().spawnRange;
			scanX = scanCenter.getX() - scanRange;
			scanFound = new ArrayList<>();
		}
		int width = 2 * scanRange + 1;
		int columns = (width + SCAN_TICKS - 1) / SCAN_TICKS;
		int endX = Math.min(scanX + columns - 1, scanCenter.getX() + scanRange);
		scanColumns(client.level, scanCenter, scanRange, scanX, endX, scanFound);
		scanX = endX + 1;
		if (scanX > scanCenter.getX() + scanRange) {
			spots = nearest(scanFound, scanCenter);
			scanCenter = null; // the next tick starts a new scan around where the player is then
		}
	}

	/** Scans the whole area at once (used by the game test and for a fresh result). */
	static List<Spot> scan(ClientLevel level, BlockPos center, int range) {
		List<Spot> found = new ArrayList<>();
		scanColumns(level, center, range, center.getX() - range, center.getX() + range, found);
		return nearest(found, center);
	}

	private static List<Spot> nearest(List<Spot> found, BlockPos center) {
		if (found.size() <= MAX_SPOTS) return List.copyOf(found);
		List<Spot> sorted = new ArrayList<>(found);
		sorted.sort(Comparator.comparingDouble(s -> center.distSqr(new BlockPos(s.x(), s.y(), s.z()))));
		return List.copyOf(sorted.subList(0, MAX_SPOTS));
	}

	private static void scanColumns(ClientLevel level, BlockPos center, int range, int fromX, int toX, List<Spot> found) {
		DimensionType dim = level.dimensionType();
		int blockLimit = dim.monsterSpawnBlockLightLimit();
		int lightTest = dim.monsterSpawnLightTest().maxInclusive();
		boolean sky = dim.hasSkyLight();
		int minY = Math.max(level.getMinY() + 1, center.getY() - VERTICAL);
		int maxY = Math.min(level.getMaxY() - 1, center.getY() + VERTICAL);

		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos below = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos head = new BlockPos.MutableBlockPos();
		for (int x = fromX; x <= toX; x++) {
			for (int z = center.getZ() - range; z <= center.getZ() + range; z++) {
				if (!level.getChunkSource().hasChunk(x >> 4, z >> 4)) continue;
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
	}
}
