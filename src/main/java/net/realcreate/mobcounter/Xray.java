package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * X-ray (from the old XrayMod): while it is on, only the blocks in the list are drawn, so ores, spawners and
 * chests show up through the stone around them. Every other block is left out when the game builds the chunk
 * meshes ({@code SectionCompilerMixin}), and the listed blocks draw all their sides ({@code BlockMixin}).
 * The world is always fully lit while X-ray is on.
 *
 * <p>The second part, "boxes through walls", works without hiding anything: it looks for the listed blocks near
 * you and draws a box in each block's colour around them, visible through walls ({@link WorldOverlay}).
 */
public final class Xray {
	public static final String DEFAULT_COLOR = "#FFFFFF";

	/** A found block for the boxes: position and colour. */
	record Found(int x, int y, int z, int color) {}

	/** Ready-made lists (the "Load preset" buttons): id -> block ids and colours. */
	public enum Preset {
		ORES("ores"), VALUABLES("valuables"), REDSTONE("redstone"), STORAGE("storage");

		public final String id;

		Preset(String id) {
			this.id = id;
		}

		Map<String, String> blocks() {
			Map<String, String> m = new LinkedHashMap<>();
			switch (this) {
				case ORES -> {
					put(m, "#555555", "coal_ore", "deepslate_coal_ore");
					put(m, "#D8AF93", "iron_ore", "deepslate_iron_ore", "raw_iron_block");
					put(m, "#E77C56", "copper_ore", "deepslate_copper_ore", "raw_copper_block");
					put(m, "#FCEE4B", "gold_ore", "deepslate_gold_ore", "nether_gold_ore", "raw_gold_block");
					put(m, "#FF3030", "redstone_ore", "deepslate_redstone_ore");
					put(m, "#3355FF", "lapis_ore", "deepslate_lapis_ore");
					put(m, "#55FFFF", "diamond_ore", "deepslate_diamond_ore");
					put(m, "#17DD62", "emerald_ore", "deepslate_emerald_ore");
					put(m, "#EEE6DE", "nether_quartz_ore");
					put(m, "#A0522D", "ancient_debris");
					put(m, "#FF55FF", "spawner", "trial_spawner", "vault");
					put(m, "#FFAA00", "chest", "trapped_chest", "barrel");
					put(m, "#AA00FF", "amethyst_cluster", "budding_amethyst");
					put(m, "#FF7700", "lava");
				}
				case VALUABLES -> {
					put(m, "#55FFFF", "diamond_ore", "deepslate_diamond_ore", "diamond_block");
					put(m, "#17DD62", "emerald_ore", "deepslate_emerald_ore", "emerald_block");
					put(m, "#A0522D", "ancient_debris", "netherite_block");
					put(m, "#FCEE4B", "gold_block", "raw_gold_block");
					put(m, "#FF55FF", "spawner", "trial_spawner", "vault");
				}
				case REDSTONE -> {
					put(m, "#FF3030", "redstone_wire", "redstone_block", "redstone_torch", "redstone_wall_torch", "repeater",
							"comparator", "observer", "redstone_lamp", "target", "daylight_detector", "lever", "tripwire_hook",
							"tripwire", "sculk_sensor", "calibrated_sculk_sensor");
					put(m, "#AAAAAA", "piston", "sticky_piston", "piston_head", "moving_piston", "dispenser", "dropper",
							"hopper", "crafter", "note_block", "tnt");
					put(m, "#FFAA00", "chest", "trapped_chest", "barrel");
					put(m, "#55FFFF", "rail", "powered_rail", "detector_rail", "activator_rail");
				}
				case STORAGE -> {
					put(m, "#FFAA00", "chest", "trapped_chest", "barrel", "copper_chest", "exposed_copper_chest",
							"weathered_copper_chest", "oxidized_copper_chest", "waxed_copper_chest", "waxed_exposed_copper_chest",
							"waxed_weathered_copper_chest", "waxed_oxidized_copper_chest");
					put(m, "#AA00FF", "ender_chest");
					put(m, "#FF55FF", "shulker_box", "white_shulker_box", "orange_shulker_box", "magenta_shulker_box",
							"light_blue_shulker_box", "yellow_shulker_box", "lime_shulker_box", "pink_shulker_box",
							"gray_shulker_box", "light_gray_shulker_box", "cyan_shulker_box", "purple_shulker_box",
							"blue_shulker_box", "brown_shulker_box", "green_shulker_box", "red_shulker_box", "black_shulker_box");
					put(m, "#AAAAAA", "hopper", "dispenser", "dropper", "furnace", "blast_furnace", "smoker", "brewing_stand", "crafter");
				}
			}
			return m;
		}

		private static void put(Map<String, String> m, String colour, String... ids) {
			for (String id : ids) m.put("minecraft:" + id, colour);
		}
	}

	/** One full box scan is spread over this many ticks. */
	private static final int SCAN_TICKS = 10;
	/** At most this many boxes are drawn (the nearest ones). */
	static final int MAX_BOXES = 1500;

	/** The listed blocks with their colour, as Block objects; rebuilt when the list changes. */
	private static volatile Map<Block, Integer> blocks = new IdentityHashMap<>();
	private static @Nullable Map<String, String> builtFrom;
	/** Whether chunks are currently built with X-ray, so a change of the setting rebuilds them. */
	private static boolean meshesHaveXray;

	/** Whether chunks are currently built without the ores a server may have made up (see {@link SeedOres#maybeFake}). */
	private static volatile boolean meshesHideFakes;

	private static List<Found> found = List.of();
	private static @Nullable BlockPos scanCenter;
	private static int scanRange, scanChunkX;
	private static List<Found> scanFound = new ArrayList<>();

	private Xray() {}

	static Map<String, String> defaultBlocks() {
		return Preset.ORES.blocks();
	}

	/** Replaces the list with a preset (the chunks are rebuilt when the block list screen closes). */
	static void loadPreset(Preset preset) {
		MobCounterConfig.get().xrayBlocks = new LinkedHashMap<>(preset.blocks());
		listChanged();
		MobCounterConfig.save();
	}

	/** Call after the block list or the on/off setting changed: rebuilds the lookup and, if needed, the chunks. */
	static void changed() {
		listChanged();
		MobCounterConfig.save();
		Minecraft client = Minecraft.getInstance();
		boolean on = MobCounterConfig.get().xray;
		if (on || meshesHaveXray) {
			meshesHaveXray = on;
			if (client.level != null) GameCompat.rebuildChunks();
		}
	}

	/**
	 * The block list or a colour changed: the lookup and the boxes are made again right away, but the chunks are
	 * not rebuilt (that happens once, with {@link #changed()}, when the block list screen closes).
	 */
	static void listChanged() {
		builtFrom = null;
		// Built now, before any chunk is rebuilt: the chunk building threads read the lookup straight away.
		lookup();
		found = List.of();
		scanCenter = null;
		SeedOres.refresh();
	}

	/** The listed blocks with the colour of their boxes. */
	static Map<Block, Integer> colours() {
		return blocks;
	}

	private static Map<Block, Integer> lookup() {
		Map<String, String> list = MobCounterConfig.get().xrayBlocks;
		if (builtFrom != list) {
			Map<Block, Integer> m = new IdentityHashMap<>();
			list.forEach((id, colour) -> {
				Identifier key = Identifier.tryParse(id);
				if (key == null) return;
				BuiltInRegistries.BLOCK.getOptional(key).ifPresent(b -> {
					Integer c = MobCounterConfig.parseColor(colour);
					m.put(b, c != null ? c : 0xFFFFFFFF);
				});
			});
			blocks = m;
			builtFrom = list;
		}
		return blocks;
	}

	/** Whether chunks are being built with only the listed blocks. Called from the chunk building threads. */
	public static boolean active() {
		return meshesHaveXray;
	}

	/** Whether this block is in the X-ray list. Safe to call from the chunk building threads. */
	public static boolean shows(BlockState state) {
		return blocks.containsKey(state.getBlock());
	}

	/**
	 * Whether X-ray leaves this listed block out because the server may have made it up. The chunks leave out every
	 * closed in ore, also the ones the seed agrees with: those get a box. Safe to call from the chunk building threads.
	 */
	public static boolean hidesFake(BlockGetter level, BlockPos pos, BlockState state) {
		return meshesHideFakes && SeedOres.maybeFake(level, pos, state);
	}

	/** Whether {@link #hidesFake} can leave blocks out, so blocks next to each other need the sides between them. */
	public static boolean hidesFakes() {
		return meshesHideFakes;
	}

	static void tick(Minecraft client) {
		MobCounterConfig cfg = MobCounterConfig.get();
		if (SeedOres.working() != meshesHideFakes) {
			meshesHideFakes = !meshesHideFakes;
			found = List.of();
			scanCenter = null;
			if (meshesHaveXray && client.level != null) GameCompat.rebuildChunks();
		}
		if (builtFrom != cfg.xrayBlocks) {
			// Another list (e.g. a profile was loaded): X-ray chunks have to be built again with it.
			listChanged();
			if (meshesHaveXray && client.level != null) GameCompat.rebuildChunks();
		}
		if (cfg.xray != meshesHaveXray) changed();
		if (!cfg.xrayBoxes || client.player == null || client.level == null || blocks.isEmpty()) {
			if (!found.isEmpty() || scanCenter != null) {
				found = List.of();
				scanCenter = null;
			}
			return;
		}
		if (scanCenter == null) {
			scanCenter = client.player.blockPosition();
			scanRange = cfg.xrayBoxRange;
			scanChunkX = (scanCenter.getX() - scanRange) >> 4;
			scanFound = new ArrayList<>();
		}
		int lastChunkX = (scanCenter.getX() + scanRange) >> 4;
		int perTick = Math.max(1, (lastChunkX - ((scanCenter.getX() - scanRange) >> 4) + 1 + SCAN_TICKS - 1) / SCAN_TICKS);
		for (int i = 0; i < perTick && scanChunkX <= lastChunkX; i++, scanChunkX++) {
			scanChunkColumn(client, scanChunkX);
		}
		if (scanChunkX > lastChunkX) {
			BlockPos c = scanCenter;
			scanFound.sort(Comparator.comparingDouble(f -> c.distSqr(new BlockPos(f.x(), f.y(), f.z()))));
			found = scanFound.size() > MAX_BOXES ? List.copyOf(scanFound.subList(0, MAX_BOXES)) : List.copyOf(scanFound);
			scanCenter = null;
		}
	}

	/** Looks through one row of chunks (same chunk x) for listed blocks within range. */
	private static void scanChunkColumn(Minecraft client, int chunkX) {
		var level = client.level;
		BlockPos c = scanCenter;
		int r = scanRange;
		long r2 = (long) r * r;
		Map<Block, Integer> wanted = blocks;
		boolean checkFakes = meshesHideFakes;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int chunkZ = (c.getZ() - r) >> 4; chunkZ <= (c.getZ() + r) >> 4; chunkZ++) {
			if (!level.hasChunk(chunkX, chunkZ)) continue;
			LevelChunk chunk = level.getChunk(chunkX, chunkZ);
			LevelChunkSection[] sections = chunk.getSections();
			for (int si = 0; si < sections.length; si++) {
				LevelChunkSection section = sections[si];
				if (section == null || section.hasOnlyAir()) continue;
				int baseY = level.getSectionYFromSectionIndex(si) << 4;
				if (baseY + 15 < c.getY() - r || baseY > c.getY() + r) continue;
				if (!section.maybeHas(s -> wanted.containsKey(s.getBlock()))) continue;
				for (int y = 0; y < 16; y++) {
					int wy = baseY + y;
					long dy = wy - c.getY();
					for (int z = 0; z < 16; z++) {
						int wz = (chunkZ << 4) + z;
						long dz = wz - c.getZ();
						for (int x = 0; x < 16; x++) {
							int wx = (chunkX << 4) + x;
							long dx = wx - c.getX();
							if (dx * dx + dy * dy + dz * dz > r2) continue;
							BlockState state = section.getBlockState(x, y, z);
							Block block = state.getBlock();
							// No boxes around lava/water: a lava lake would use up all the boxes and hide the ores.
							if (block instanceof LiquidBlock) continue;
							Integer colour = wanted.get(block);
							if (colour == null) continue;
							// Made up by the server's anti-xray? Then the seed doesn't have it.
							if (checkFakes && !SeedOres.predicted(pos.set(wx, wy, wz), block) && SeedOres.maybeFake(level, pos, state)) continue;
							scanFound.add(new Found(wx, wy, wz, colour));
						}
					}
				}
			}
		}
	}

	static List<Found> found() {
		return found;
	}

	static void clear() {
		found = List.of();
		scanCenter = null;
	}
}
