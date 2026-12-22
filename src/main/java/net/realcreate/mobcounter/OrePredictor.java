package net.realcreate.mobcounter;

import com.mojang.serialization.Lifecycle;
import it.unimi.dsi.fastutil.ints.IntRBTreeSet;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.IdMapper;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.ticks.ProtoChunkTicks;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Works out where a world's seed puts the ores, by running Minecraft's own world generation for a chunk: the
 * terrain (with the big copper and iron veins), the surface, the caves, and then the ores, in the game's order and
 * with its random numbers. Nothing is asked from the server, so what the server hides doesn't matter.
 *
 * <p>Left out because they hardly change where ores end up: structures, geodes, lakes and everything that grows. Only
 * right for normal worlds: not for data packs that change ores, amplified or large biomes, or chunks made before 1.18.
 *
 * <p>Slow (about 50 ms per chunk), and not thread safe: {@link SeedOres} uses it on a thread of its own.
 */
final class OrePredictor {
	/** Which vanilla world generation to follow. */
	enum Dimension { OVERWORLD, NETHER }

	/** A predicted ore. */
	record Ore(int x, int y, int z, Block block) {}

	/** Keep the terrain of at most this many chunks (an ore range of 64 blocks needs 13 x 13). */
	private static final int MAX_TERRAIN = 400;

	/** The game's built-in world generation data; the same for every seed, and slow to make. */
	private static HolderLookup.Provider vanilla;

	private final long seed;
	private final LevelHeightAccessor heights;
	private final NoiseBasedChunkGenerator generator;
	private final RandomState random;
	private final PalettedContainerFactory containers;
	private final RegistryAccess registries;
	private final BiomeManager biomes;
	private final List<FeatureSorter.StepFeatureData> steps;
	/** Every block the ore features and the big veins place. */
	private final Set<Block> oreBlocks = Collections.newSetFromMap(new IdentityHashMap<>());
	private final StructureManager noStructures = new NoStructures();
	private final WorldGenLevel level;
	/** The biome that decides which caves start in a chunk. */
	private final Long2ObjectOpenHashMap<Holder<Biome>> carverBiomes = new Long2ObjectOpenHashMap<>();
	private final Long2ObjectOpenHashMap<Terrain> terrain = new Long2ObjectOpenHashMap<>();

	/** One generated chunk. {@code floor}: the height of the ground per column (also under water), before the ores. */
	private static final class Terrain {
		final ProtoChunk chunk;
		final int[] floor;
		/** Whether the ores that start in this chunk were placed (they can reach into the chunks next to it). */
		boolean oresPlaced;

		Terrain(ProtoChunk chunk, int[] floor) {
			this.chunk = chunk;
			this.floor = floor;
		}
	}

	/** @param minY the world's lowest block, @param height how many blocks high it is */
	OrePredictor(long seed, Dimension dimension, int minY, int height) {
		this.seed = seed;
		this.heights = LevelHeightAccessor.create(minY, height);
		HolderLookup.Provider data = vanilla();
		boolean nether = dimension == Dimension.NETHER;
		var settingsKey = nether ? NoiseGeneratorSettings.NETHER : NoiseGeneratorSettings.OVERWORLD;
		var source = MultiNoiseBiomeSource.createFromPreset(data.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
				.getOrThrow(nether ? MultiNoiseBiomeSourceParameterLists.NETHER : MultiNoiseBiomeSourceParameterLists.OVERWORLD));
		this.generator = new NoiseBasedChunkGenerator(source, data.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(settingsKey));
		this.random = RandomState.create(data, settingsKey, seed);
		this.containers = containers(data);
		this.registries = registries(data);
		this.biomes = new BiomeManager((x, y, z) -> terrain(QuartPos.toSection(x), QuartPos.toSection(z)).chunk.getNoiseBiome(x, y, z),
				BiomeManager.obfuscateSeed(seed));
		this.steps = FeatureSorter.buildFeaturesPerStep(List.copyOf(source.possibleBiomes()),
				biome -> generator.getBiomeGenerationSettings(biome).features(), true);
		for (FeatureSorter.StepFeatureData step : steps) {
			for (PlacedFeature feature : step.features()) {
				if (isOre(feature) && feature.feature().value().config() instanceof OreConfiguration ore) {
					ore.targetStates.forEach(t -> oreBlocks.add(t.state.getBlock()));
				}
			}
		}
		if (!nether) {
			Collections.addAll(oreBlocks, Blocks.COPPER_ORE, Blocks.RAW_COPPER_BLOCK, Blocks.DEEPSLATE_IRON_ORE, Blocks.RAW_IRON_BLOCK);
		}
		this.level = (WorldGenLevel) Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(), new Class<?>[]{WorldGenLevel.class}, new FakeLevel());
	}

	private static synchronized HolderLookup.Provider vanilla() {
		if (vanilla == null) vanilla = VanillaRegistries.createLookup();
		return vanilla;
	}

	private static PalettedContainerFactory containers(HolderLookup.Provider data) {
		var biomes = data.lookupOrThrow(Registries.BIOME);
		IdMapper<Holder<Biome>> ids = new IdMapper<>();
		biomes.listElements().forEach(ids::add);
		Holder<Biome> plains = biomes.getOrThrow(Biomes.PLAINS);
		var blockStrategy = Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY);
		var biomeStrategy = Strategy.<Holder<Biome>>createForBiomes(ids);
		BlockState air = Blocks.AIR.defaultBlockState();
		return new PalettedContainerFactory(blockStrategy, air, PalettedContainer.codecRW(BlockState.CODEC, blockStrategy, air),
				biomeStrategy, plains, PalettedContainer.codecRO(Biome.CODEC, biomeStrategy, plains));
	}

	/** The registries carving asks for (Minecraft 26.1 looks up the biomes to put grass back on carved dirt). */
	private static RegistryAccess registries(HolderLookup.Provider data) {
		MappedRegistry<Biome> biomes = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
		data.lookupOrThrow(Registries.BIOME).listElements().forEach(b -> biomes.register(b.key(), b.value(), RegistrationInfo.BUILT_IN));
		return new RegistryAccess.ImmutableRegistryAccess(List.of(biomes.freeze()));
	}

	private static boolean isOre(PlacedFeature feature) {
		var type = feature.feature().value().feature();
		return type == Feature.ORE || type == Feature.SCATTERED_ORE;
	}

	/** Every block that {@link #ores} can report, also dirt, granite and the like. */
	Set<Block> oreBlocks() {
		return oreBlocks;
	}

	/** The ores in one chunk. */
	List<Ore> ores(int chunkX, int chunkZ) {
		if (carverBiomes.size() > 20_000) carverBiomes.clear();
		if (terrain.size() > MAX_TERRAIN) {
			terrain.long2ObjectEntrySet().removeIf(e ->
					Math.max(Math.abs(ChunkPos.getX(e.getLongKey()) - chunkX), Math.abs(ChunkPos.getZ(e.getLongKey()) - chunkZ)) > 8);
		}
		for (int x = chunkX - 1; x <= chunkX + 1; x++) {
			for (int z = chunkZ - 1; z <= chunkZ + 1; z++) placeOres(x, z);
		}
		List<Ore> found = new ArrayList<>();
		LevelChunkSection[] sections = terrain(chunkX, chunkZ).chunk.getSections();
		for (int i = 0; i < sections.length; i++) {
			LevelChunkSection section = sections[i];
			if (section.hasOnlyAir() || !section.maybeHas(s -> oreBlocks.contains(s.getBlock()))) continue;
			int baseY = heights.getSectionYFromSectionIndex(i) << 4;
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						Block block = section.getBlockState(x, y, z).getBlock();
						if (oreBlocks.contains(block)) found.add(new Ore((chunkX << 4) + x, baseY + y, (chunkZ << 4) + z, block));
					}
				}
			}
		}
		return found;
	}

	/** The chunk before ores: what the game's biomes, noise, surface and carvers steps make. */
	private Terrain terrain(int chunkX, int chunkZ) {
		long key = ChunkPos.pack(chunkX, chunkZ);
		Terrain known = terrain.get(key);
		if (known != null) return known;

		ChunkPos pos = new ChunkPos(chunkX, chunkZ);
		ProtoChunk chunk = new ProtoChunk(pos, UpgradeData.EMPTY, heights, containers, null);
		generator.createBiomes(random, Blender.empty(), noStructures, chunk).join();
		generator.fillFromNoise(Blender.empty(), random, noStructures, chunk).join();
		// The surface and the caves look at biomes a little outside the chunk. Those come straight from the noise: the
		// same as in the generated chunks next to it, without having to generate them first.
		BiomeManager noiseBiomes = biomes.withDifferentSource(new NoiseBiomes(chunkX, chunkZ));
		GameCompat.buildSurface(generator, chunk, new WorldGenerationContext(generator, heights), random, noStructures, noiseBiomes);
		carve(chunk, noiseBiomes);

		int[] floor = new int[256];
		for (int i = 0; i < 256; i++) floor[i] = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, i & 15, i >> 4) + 1;
		// A new chunk around the same blocks: the generated one also holds on to all its noise, which is a lot of memory.
		ProtoChunk slim = new ProtoChunk(pos, UpgradeData.EMPTY, chunk.getSections(), new ProtoChunkTicks<>(),
				new ProtoChunkTicks<>(), heights, containers, null);
		slim.setPersistedStatus(ChunkStatus.CARVERS); // without this it refuses to give its biomes
		Terrain made = new Terrain(slim, floor);
		terrain.put(key, made);
		return made;
	}

	/** The biomes in and just around one chunk, remembered: working one out is slow, and the surface asks for every block. */
	private final class NoiseBiomes implements BiomeManager.NoiseBiomeSource {
		private static final int SIZE = 8;
		private final int fromX, fromY, fromZ, sizeY;
		private final Holder<Biome>[] known;

		@SuppressWarnings("unchecked")
		NoiseBiomes(int chunkX, int chunkZ) {
			fromX = QuartPos.fromSection(chunkX) - 2;
			fromY = QuartPos.fromBlock(heights.getMinY());
			fromZ = QuartPos.fromSection(chunkZ) - 2;
			sizeY = QuartPos.fromBlock(heights.getHeight());
			known = new Holder[SIZE * SIZE * sizeY];
		}

		@Override
		public Holder<Biome> getNoiseBiome(int x, int y, int z) {
			// Above and below the world it is the biome at the edge, like in a chunk.
			int dx = x - fromX, dy = Math.clamp(y - fromY, 0, sizeY - 1), dz = z - fromZ;
			if (dx < 0 || dx >= SIZE || dz < 0 || dz >= SIZE) return biomeAt(x, fromY + dy, z);
			int i = (dy * SIZE + dz) * SIZE + dx;
			if (known[i] == null) known[i] = biomeAt(x, fromY + dy, z);
			return known[i];
		}
	}

	private Holder<Biome> biomeAt(int quartX, int quartY, int quartZ) {
		return generator.getBiomeSource().getNoiseBiome(quartX, quartY, quartZ, random.sampler());
	}

	/** Caves and canyons, like {@link NoiseBasedChunkGenerator#applyCarvers} (which needs a server world). */
	private void carve(ProtoChunk chunk, BiomeManager noiseBiomes) {
		ChunkPos pos = chunk.getPos();
		var noise = chunk.getOrCreateNoiseChunk(c -> {
			throw new IllegalStateException("The chunk has no noise");
		});
		var context = new CarvingContext(generator, registries, heights, noise, random, generator.generatorSettings().value().surfaceRule());
		var mask = chunk.getOrCreateCarvingMask();
		WorldgenRandom carverRandom = new WorldgenRandom(new LegacyRandomSource(0));
		for (int dx = -8; dx <= 8; dx++) {
			for (int dz = -8; dz <= 8; dz++) {
				ChunkPos from = new ChunkPos(pos.x() + dx, pos.z() + dz);
				Holder<Biome> biome = carverBiomes.computeIfAbsent(from.pack(),
						k -> biomeAt(QuartPos.fromSection(from.x()), 0, QuartPos.fromSection(from.z())));
				int index = 0;
				for (var carver : generator.getBiomeGenerationSettings(biome).getCarvers()) {
					carverRandom.setLargeFeatureSeed(seed + index, from.x(), from.z());
					if (carver.value().isStartChunk(carverRandom)) {
						carver.value().carve(context, chunk, noiseBiomes::getBiome, carverRandom, noise.aquifer(), from, mask);
					}
					index++;
				}
			}
		}
	}

	/** Places the ores that start in this chunk, like the ore part of the generator's applyBiomeDecoration. */
	private void placeOres(int chunkX, int chunkZ) {
		Terrain center = terrain(chunkX, chunkZ);
		if (center.oresPlaced) return;
		center.oresPlaced = true;
		BlockPos origin = SectionPos.of(center.chunk.getPos(), heights.getMinSectionY()).origin();
		WorldgenRandom oreRandom = new WorldgenRandom(new XoroshiroRandomSource(0));
		long decorationSeed = oreRandom.setDecorationSeed(seed, origin.getX(), origin.getZ());

		Set<Holder<Biome>> near = new HashSet<>();
		for (int x = chunkX - 1; x <= chunkX + 1; x++) {
			for (int z = chunkZ - 1; z <= chunkZ + 1; z++) {
				for (LevelChunkSection section : terrain(x, z).chunk.getSections()) section.getBiomes().getAll(near::add);
			}
		}
		for (int step = 0; step < steps.size(); step++) {
			FeatureSorter.StepFeatureData data = steps.get(step);
			IntRBTreeSet indexes = new IntRBTreeSet();
			for (Holder<Biome> biome : near) {
				List<HolderSet<PlacedFeature>> features = generator.getBiomeGenerationSettings(biome).features();
				if (step >= features.size()) continue;
				for (Holder<PlacedFeature> feature : features.get(step)) {
					if (isOre(feature.value())) indexes.add(data.indexMapping().applyAsInt(feature.value()));
				}
			}
			for (int index : indexes) {
				oreRandom.setFeatureSeed(decorationSeed, index, step);
				data.features().get(index).placeWithBiomeCheck(level, generator, oreRandom, origin);
			}
		}
	}

	/** A world without villages and other structures. */
	private static final class NoStructures extends StructureManager {
		NoStructures() {
			super(null, new WorldOptions(0, false, false), null);
		}

		@Override
		public List<StructureStart> startsForStructure(ChunkPos pos, Predicate<Structure> filter) {
			return List.of();
		}
	}

	/**
	 * The part of a world that ore features use, backed by {@link #terrain}. Made by name instead of as a class,
	 * because the many other methods a world must have are not the same in every Minecraft version.
	 */
	private final class FakeLevel implements InvocationHandler {
		@Override
		public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
			int count = args == null ? 0 : args.length;
			switch (method.getName()) {
				case "getChunk" -> {
					if (count >= 2) return terrain((int) args[0], (int) args[1]).chunk;
				}
				case "getHeight" -> {
					if (count == 0) return heights.getHeight();
					if (count == 3) {
						int x = (int) args[1], z = (int) args[2];
						// Only the ground height is known, which is the only one ores ask for.
						return terrain(x >> 4, z >> 4).floor[(x & 15) + (z & 15) * 16];
					}
				}
				case "getBlockState" -> {
					return chunkAt((BlockPos) args[0]).getBlockState((BlockPos) args[0]);
				}
				case "getFluidState" -> {
					return chunkAt((BlockPos) args[0]).getFluidState((BlockPos) args[0]);
				}
				case "setBlock" -> {
					BlockPos pos = (BlockPos) args[0];
					if (heights.isOutsideBuildHeight(pos.getY())) return false;
					chunkAt(pos).getSection(heights.getSectionIndex(pos.getY()))
							.setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, (BlockState) args[1], false);
					return true;
				}
				case "getMinY" -> {
					return heights.getMinY();
				}
				case "getBiomeManager" -> {
					return biomes;
				}
				case "getSeed" -> {
					return seed;
				}
				case "hashCode" -> {
					return System.identityHashCode(proxy);
				}
				case "equals" -> {
					return proxy == args[0];
				}
				case "toString" -> {
					return "Ore prediction";
				}
				default -> {
				}
			}
			if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, args);
			throw new UnsupportedOperationException("Ore prediction doesn't have " + method);
		}

		private ChunkAccess chunkAt(BlockPos pos) {
			return terrain(pos.getX() >> 4, pos.getZ() >> 4).chunk;
		}
	}
}
