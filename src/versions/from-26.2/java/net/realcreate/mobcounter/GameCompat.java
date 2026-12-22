package net.realcreate.mobcounter;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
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
	public static final EntityType<? extends Mob> ZOMBIE = EntityTypes.ZOMBIE, SKELETON = EntityTypes.SKELETON, SQUID = EntityTypes.SQUID,
			VILLAGER = EntityTypes.VILLAGER;
	public static final EntityType<?> ARMOR_STAND = EntityTypes.ARMOR_STAND;
	public static final EntityType<Cow> COW = EntityTypes.COW;
	public static final EntityType<Pig> PIG = EntityTypes.PIG;

	private GameCompat() {}

	private static Minecraft mc() {
		return Minecraft.getInstance();
	}

	public static @Nullable Screen screen() {
		return mc().gui.screen();
	}

	public static void setScreen(@Nullable Screen screen) {
		mc().gui.setScreen(screen);
	}

	/** True if the HUD is hidden (F1). */
	static boolean hudHidden() {
		return mc().gui.hud.isHidden();
	}

	static BossHealthOverlay bossOverlay() {
		return mc().gui.hud.getBossOverlay();
	}

	static ToastManager toasts() {
		return mc().gui.toastManager();
	}

	static Camera camera() {
		return mc().gameRenderer.mainCamera();
	}

	/** Builds every chunk again (X-ray was switched on or off). */
	static void rebuildChunks() {
		mc().levelExtractor.allChanged();
	}

	/** While this is open, {@link Gizmos} shapes are collected for this frame. */
	static Gizmos.TemporaryCollection gizmos() {
		return mc().levelRenderer.collectPerFrameRenderThreadGizmos();
	}

	/** The surface step of world generation: grass, sand, deepslate, bedrock... (see {@link OrePredictor}). */
	static void buildSurface(NoiseBasedChunkGenerator generator, ChunkAccess chunk, WorldGenerationContext context, RandomState random,
			StructureManager structures, BiomeManager biomes) {
		generator.buildSurface(chunk, context, random, structures, biomes, Blender.empty(), null);
	}
}
