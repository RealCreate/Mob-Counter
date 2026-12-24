package net.realcreate.mobcounter;

import net.minecraft.world.level.block.Block;

import java.util.List;
import java.util.Set;

/** Works out where a world's seed puts the ores. Made by {@code OrePredictors}, on versions where the mod can do that. */
interface OrePredictor {
	/** Which vanilla world generation to follow. */
	enum Dimension { OVERWORLD, NETHER }

	/** A predicted ore. */
	record Ore(int x, int y, int z, Block block) {}

	/** Every block that {@link #ores} can report, also dirt, granite and the like. */
	Set<Block> oreBlocks();

	/** The ores in one chunk. Slow (about 50 ms), and only for one thread at a time. */
	List<Ore> ores(int chunkX, int chunkZ);
}
