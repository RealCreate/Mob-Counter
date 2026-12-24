package net.realcreate.mobcounter;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.levelgen.WorldOptions;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * X-ray boxes for servers that hide ores (Paper's anti-xray): instead of looking for ores in the chunks the server
 * sends, an {@link OrePredictor} works out where the world's seed puts them. The seed is one the player typed in for
 * this world ({@link SeedScreen}); the mod never tries to find it out.
 *
 * <p>Predictions are made on a thread of their own, nearest chunk first. What the server does show is used to leave
 * out ores that are gone: a block that touches air is never hidden, so there the world is right.
 */
final class SeedOres {
	/** Whether a typed seed is the world's: servers up to 26.3 send a fingerprint of it. */
	enum Match { RIGHT, WRONG, UNKNOWN }

	/** The boxes are made again this often (half a second), as you move and blocks change. */
	private static final int REFRESH_TICKS = 10;

	/** One world being predicted. Replaced as a whole when the seed or the world changes. */
	private static final class Job {
		final ClientLevel level;
		final long seed;
		final OrePredictor.Dimension dimension;
		final int minY, height;
		/** The finished chunks, by position. */
		final Map<Long, List<OrePredictor.Ore>> chunks = new ConcurrentHashMap<>();
		/** Only used on the prediction thread. */
		@Nullable OrePredictor predictor;
		volatile boolean busy, failed;
		boolean failureShown;

		Job(ClientLevel level, long seed, OrePredictor.Dimension dimension) {
			this.level = level;
			this.seed = seed;
			this.dimension = dimension;
			this.minY = level.getMinY();
			this.height = level.getHeight();
		}
	}

	private static final ExecutorService THREAD = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Mob Counter ore prediction");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});

	private static volatile @Nullable Job job;
	private static List<Xray.Found> found = List.of();
	private static int refreshIn;

	private SeedOres() {}

	static List<Xray.Found> found() {
		return found;
	}

	/** Stops predicting and removes the boxes. */
	static void clear() {
		job = null;
		found = List.of();
	}

	/** Makes the boxes again on the next tick (the block list or the range changed). */
	static void refresh() {
		refreshIn = 0;
	}

	/**
	 * Which entry of {@link MobCounterConfig#xraySeeds} belongs to the world you are in; null when not in a world. The
	 * Overworld and the Nether share a seed. A server's extra worlds usually have their own, so they get their own entry.
	 */
	static @Nullable String seedKey(Minecraft client) {
		if (client.level == null) return null;
		String key = ChestTracker.worldKey(client);
		var dim = client.level.dimension();
		return dim == Level.OVERWORLD || dim == Level.NETHER || dim == Level.END ? key : key + "|" + ChestTracker.dimId(client.level);
	}

	/** Whether a seed was typed in for the world you are in. */
	static boolean hasSeed(Minecraft client) {
		String key = seedKey(client);
		return key != null && MobCounterConfig.get().xraySeeds.containsKey(key);
	}

	/** A typed seed as a number; text becomes a number like in the Create World screen. Empty if nothing was typed. */
	static OptionalLong parse(String text) {
		return WorldOptions.parseSeed(text.trim());
	}

	static Match check(Minecraft client, long seed) {
		long fingerprint;
		try {
			fingerprint = UiCompat.worldSeed(client);
		} catch (RuntimeException e) {
			return Match.UNKNOWN;
		}
		if (fingerprint == 0) return Match.UNKNOWN;
		return fingerprint == BiomeManager.obfuscateSeed(seed) ? Match.RIGHT : Match.WRONG;
	}

	/** The world generation of this dimension, or null if it has no ores (the End) or isn't a normal one. */
	private static OrePredictor.@Nullable Dimension dimension(ClientLevel level) {
		if (level.dimensionTypeRegistration().is(BuiltinDimensionTypes.OVERWORLD)) return OrePredictor.Dimension.OVERWORLD;
		if (level.dimensionTypeRegistration().is(BuiltinDimensionTypes.NETHER)) return OrePredictor.Dimension.NETHER;
		return null;
	}

	static void tick(Minecraft client) {
		MobCounterConfig cfg = MobCounterConfig.get();
		if (!cfg.xraySeedOres || !OrePredictors.available() || client.level == null || client.player == null) {
			if (job != null || !found.isEmpty()) clear();
			return;
		}
		String typed = cfg.xraySeeds.get(seedKey(client));
		OptionalLong seed = typed == null ? OptionalLong.empty() : parse(typed);
		OrePredictor.Dimension dimension = dimension(client.level);
		if (seed.isEmpty() || dimension == null) {
			if (job != null || !found.isEmpty()) clear();
			return;
		}
		Job now = job;
		if (now == null || now.level != client.level || now.seed != seed.getAsLong()) {
			found = List.of();
			refreshIn = 0;
			job = now = new Job(client.level, seed.getAsLong(), dimension);
		}
		if (now.failed) {
			if (!now.failureShown) {
				now.failureShown = true;
				client.player.sendSystemMessage(Component.translatable("mobcounter.msg.seed_ores_failed").withStyle(ChatFormatting.YELLOW));
			}
			return;
		}
		BlockPos center = client.player.blockPosition();
		int range = cfg.xrayBoxRange;
		if (!now.busy) predictNext(now, center, range);
		if (--refreshIn <= 0) {
			refreshIn = REFRESH_TICKS;
			found = boxes(now, center, range, cfg.xrayBoxes);
		}
	}

	/** Starts on the nearest chunk in range that isn't done yet. */
	private static void predictNext(Job job, BlockPos center, int range) {
		int cx = center.getX() >> 4, cz = center.getZ() >> 4;
		int reach = (range >> 4) + 1;
		int bestX = 0, bestZ = 0, best = Integer.MAX_VALUE;
		for (int x = (center.getX() - range) >> 4; x <= (center.getX() + range) >> 4; x++) {
			for (int z = (center.getZ() - range) >> 4; z <= (center.getZ() + range) >> 4; z++) {
				int distance = (x - cx) * (x - cx) + (z - cz) * (z - cz);
				if (distance < best && !job.chunks.containsKey(ChunkPos.pack(x, z))) {
					best = distance;
					bestX = x;
					bestZ = z;
				}
			}
		}
		if (best == Integer.MAX_VALUE) return;
		// Forget chunks far behind you.
		job.chunks.keySet().removeIf(c -> Math.abs(ChunkPos.getX(c) - cx) > reach + 8 || Math.abs(ChunkPos.getZ(c) - cz) > reach + 8);
		job.busy = true;
		int x = bestX, z = bestZ;
		THREAD.execute(() -> predict(job, x, z));
	}

	private static void predict(Job job, int chunkX, int chunkZ) {
		if (job != SeedOres.job) return; // another world or seed by now
		try {
			if (job.predictor == null) job.predictor = OrePredictors.create(job.seed, job.dimension, job.minY, job.height);
			job.chunks.put(ChunkPos.pack(chunkX, chunkZ), job.predictor.ores(chunkX, chunkZ));
		} catch (Exception | LinkageError e) {
			// LinkageError: another mod or a small update changed the world generation.
			MobCounterClient.LOGGER.error("Could not work out the ores of chunk {}, {}", chunkX, chunkZ, e);
			job.failed = true;
		} finally {
			job.busy = false;
		}
	}

	/** The predicted ores in range that are on the X-ray list and can still be there, nearest first. */
	private static List<Xray.Found> boxes(Job job, BlockPos center, int range, boolean normalBoxes) {
		Map<Block, Integer> colours = Xray.colours();
		List<Xray.Found> boxes = new ArrayList<>();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
		for (int x = (center.getX() - range) >> 4; x <= (center.getX() + range) >> 4; x++) {
			for (int z = (center.getZ() - range) >> 4; z <= (center.getZ() + range) >> 4; z++) {
				List<OrePredictor.Ore> ores = job.chunks.get(ChunkPos.pack(x, z));
				if (ores == null) continue;
				for (OrePredictor.Ore ore : ores) {
					Integer colour = colours.get(ore.block());
					if (colour == null || center.distSqr(pos.set(ore.x(), ore.y(), ore.z())) > (double) range * range) continue;
					if (canBeThere(job.level, pos, next, ore.block(), normalBoxes)) boxes.add(new Xray.Found(ore.x(), ore.y(), ore.z(), colour));
				}
			}
		}
		boxes.sort(Comparator.comparingDouble(f -> center.distToLowCornerSqr(f.x(), f.y(), f.z())));
		return boxes.size() > Xray.MAX_BOXES ? List.copyOf(boxes.subList(0, Xray.MAX_BOXES)) : boxes;
	}

	/** False if the world shows that the ore isn't there (any more), or if the normal X-ray boxes already show it. */
	private static boolean canBeThere(ClientLevel level, BlockPos pos, BlockPos.MutableBlockPos next, Block ore, boolean normalBoxes) {
		if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return true;
		BlockState here = level.getBlockState(pos);
		if (here.is(ore)) return !normalBoxes;
		if (!here.canOcclude()) return false; // air, water, a torch...: mined
		for (Direction side : Direction.values()) {
			next.setWithOffset(pos, side);
			if (!level.hasChunk(next.getX() >> 4, next.getZ() >> 4)) continue;
			// Open on one side: servers don't hide those, so this really is another block.
			if (!level.getBlockState(next).canOcclude()) return false;
		}
		return true;
	}
}
