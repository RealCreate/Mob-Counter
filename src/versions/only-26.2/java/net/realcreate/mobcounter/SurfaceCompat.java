package net.realcreate.mobcounter;

import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.blending.Blender;

/** One step of {@link VanillaOrePredictor} that is not the same in 26.1 and 26.2. */
final class SurfaceCompat {
	private SurfaceCompat() {}

	/** The surface step of world generation: grass, sand, deepslate, bedrock... */
	static void buildSurface(NoiseBasedChunkGenerator generator, ChunkAccess chunk, WorldGenerationContext context, RandomState random,
			StructureManager structures, BiomeManager biomes) {
		generator.buildSurface(chunk, context, random, structures, biomes, Blender.empty(), null);
	}
}
