package net.realcreate.mobcounter;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.jspecify.annotations.Nullable;

/** Game code that changed in 26.2: there is one of these for 26.1 and one for 26.2 and newer. */
public final class GameCompat {
	public static final EntityType<? extends Mob> ZOMBIE = EntityType.ZOMBIE, SKELETON = EntityType.SKELETON, SQUID = EntityType.SQUID,
			VILLAGER = EntityType.VILLAGER;
	public static final EntityType<?> ARMOR_STAND = EntityType.ARMOR_STAND;
	public static final EntityType<Cow> COW = EntityType.COW;
	public static final EntityType<Pig> PIG = EntityType.PIG;

	private GameCompat() {}

	private static Minecraft mc() {
		return Minecraft.getInstance();
	}

	public static @Nullable Screen screen() {
		return mc().screen;
	}

	public static void setScreen(@Nullable Screen screen) {
		mc().setScreen(screen);
	}

	/** True if the HUD is hidden (F1). */
	static boolean hudHidden() {
		return mc().options.hideGui;
	}

	static BossHealthOverlay bossOverlay() {
		return mc().gui.getBossOverlay();
	}

	static ToastManager toasts() {
		return mc().getToastManager();
	}

	static Camera camera() {
		return mc().gameRenderer.getMainCamera();
	}

	/** Builds every chunk again (X-ray was switched on or off). */
	static void rebuildChunks() {
		mc().levelRenderer.allChanged();
	}

	/** While this is open, {@link Gizmos} shapes are collected for this frame. */
	static Gizmos.TemporaryCollection gizmos() {
		return mc().levelRenderer.collectPerFrameGizmos();
	}

	/** The surface step of world generation: grass, sand, deepslate, bedrock... (see {@link OrePredictor}). */
	static void buildSurface(NoiseBasedChunkGenerator generator, ChunkAccess chunk, WorldGenerationContext context, RandomState random,
			StructureManager structures, BiomeManager biomes) {
		generator.buildSurface(chunk, context, random, structures, biomes, null, Blender.empty());
	}
}
