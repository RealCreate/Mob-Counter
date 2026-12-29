package net.realcreate.mobcounter;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Makes Mob Counter fit the Living Seasons mod: room for its season dial at the top of the screen, and its mobs,
 * danger levels and winters in the counter and the info panel. Living Seasons is optional and not needed to compile:
 * its methods are looked up by name, and when one is missing (another version) only that part is left out.
 */
final class LivingSeasons {
	static final String ID = "livingseasons";
	static final boolean LOADED = FabricLoader.getInstance().isModLoaded(ID);

	/** Half the width of the season dial at its largest. */
	private static final int DIAL_HALF = 108;
	private static final int GAP = 3;
	/** Mobs of Living Seasons whose own head is the icon: those without a spawn egg, and the dragons, which come in many looks. */
	private static final Set<String> HEADS = Set.of("dragon", "elder_dragon", "guard", "ally", "marauder", "robber");
	/** Mobs that are as strong everywhere. */
	private static final TagKey<EntityType<?>> KEEPS_STRENGTH =
			TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(ID, "keeps_own_strength"));

	private static final Identifier ELDER_SIGHT = Identifier.fromNamespaceAndPath(ID, "elder_sight");

	private static final @Nullable Method DIAL_HEIGHT = find("client.hud.SeasonDial", "height");
	private static final @Nullable Method DANGER = find("danger.Danger", "level", ServerLevel.class, BlockPos.class);
	private static final @Nullable Method ROMAN = find("danger.Danger", "roman", int.class);
	private static final @Nullable Method CAN_GROW = find("world.Climate", "canGrow", Level.class, BlockPos.class);
	private static final @Nullable Method DRAGON_KIND = find("dragon.Dragon", "kind");
	private static final @Nullable Method DRAGON_GROWTH = find("dragon.Dragon", "growth");
	private static final @Nullable Method DRAGON_SIZE = find("dragon.Dragon", "size");

	private LivingSeasons() {}

	private static @Nullable Method find(String type, String name, Class<?>... parameters) {
		if (!LOADED) return null;
		try {
			return Class.forName("net.livingseasons." + type).getMethod(name, parameters);
		} catch (ReflectiveOperationException | LinkageError e) {
			MobCounterClient.LOGGER.warn("This version of Living Seasons has no {}.{}, leaving that out", type, name);
			return null;
		}
	}

	private static @Nullable Object call(@Nullable Method method, @Nullable Object on, Object... arguments) {
		if (method == null) return null;
		try {
			return method.invoke(on, arguments);
		} catch (ReflectiveOperationException | RuntimeException e) {
			return null;
		}
	}

	/** How far the season dial hangs into the screen right now. Living Seasons moves the boss bars down by this much. */
	static int dialHeight() {
		return call(DIAL_HEIGHT, null) instanceof Integer height ? height : 0;
	}

	/** Where a box has to start to stay clear of the season dial: {@code y}, or lower if the dial is in the way. */
	static int belowDial(int screenW, int x, int y, int w) {
		int dial = dialHeight();
		boolean covers = dial > 0 && y < dial + GAP && x < screenW / 2 + DIAL_HALF && x + w > screenW / 2 - DIAL_HALF;
		return covers ? dial + GAP : y;
	}

	/** True for mobs of Living Seasons that are drawn by their head, like the game's own. */
	static boolean drawsHead(Identifier type) {
		return ID.equals(type.getNamespace()) && HEADS.contains(type.getPath());
	}

	/** Where a dragon's head is in a picture of it: how large a square it fills, and its middle, left of and above the feet. */
	record HeadFrame(float size, float left, float up) {}

	/** How far a dragon turns away from the viewer in that picture, so that its snout shows. */
	static final float DRAGON_YAW = 45f;

	/** The frame for the head of a dragon, in blocks, or null for other mobs. Hatchlings have larger heads on shorter necks. */
	static @Nullable HeadFrame headFrame(Mob mob) {
		if (DRAGON_SIZE == null || !DRAGON_SIZE.getDeclaringClass().isInstance(mob)
				|| !(call(DRAGON_SIZE, mob) instanceof Float size) || !(call(DRAGON_GROWTH, mob) instanceof Float growth)) return null;
		if (isBoss(mob.getType())) return new HeadFrame(3.0f * size, 2.5f * size, 3.6f * size);
		float grown = Math.clamp((growth - 0.02f) / 0.8f, 0f, 1f);
		return new HeadFrame((2.2f - 0.4f * grown) * size, (2.2f - 0.1f * grown) * size, (2.85f + 0.45f * grown) * size);
	}

	/** The elder dragon is a boss, but the game only knows it as "other". */
	static boolean isBoss(EntityType<?> type) {
		return LOADED && EntityType.getKey(type).equals(Identifier.fromNamespaceAndPath(ID, "elder_dragon"));
	}

	/**
	 * True for an elder dragon that this player can't see. It is a secret: only the Potion of Elder Sight shows it, or
	 * its friendship. So the counter, ESP, alerts and the info panel must not give it away.
	 */
	static boolean hidden(Entity entity) {
		if (!isBoss(entity.getType())) return false;
		if (entity instanceof TamableAnimal dragon && dragon.isTame()) return false;
		LocalPlayer me = Minecraft.getInstance().player;
		return me != null && !me.isSpectator()
				&& me.getActiveEffects().stream().noneMatch(effect -> effect.getEffect().is(ELDER_SIGHT));
	}

	/** Lines for the info panel: a dragon's kind and growth, and how dangerous this place makes a monster. */
	static List<MutableComponent> describe(Minecraft client, Entity entity) {
		List<MutableComponent> lines = new ArrayList<>();
		if (!LOADED) return lines;
		if (DRAGON_KIND != null && DRAGON_KIND.getDeclaringClass().isInstance(entity) && !isBoss(entity.getType())) {
			if (call(DRAGON_KIND, entity) instanceof StringRepresentable kind) {
				lines.add(Component.translatable("livingseasons.dragon.kind." + kind.getSerializedName()).withStyle(ChatFormatting.LIGHT_PURPLE));
			}
			if (call(DRAGON_GROWTH, entity) instanceof Float growth && growth < 1f) {
				lines.add(Component.translatable("mobcounter.info.growth", (int) (growth * 100)).withStyle(ChatFormatting.YELLOW));
			}
		}
		if (entity instanceof Mob && entity instanceof Enemy && !entity.getType().builtInRegistryHolder().is(KEEPS_STRENGTH)) {
			// Only the server knows the danger, so this shows in singleplayer (and for the host of a LAN world).
			MinecraftServer server = client.getSingleplayerServer();
			ServerLevel level = server == null ? null : server.getLevel(entity.level().dimension());
			if (level != null && call(DANGER, null, level, entity.blockPosition()) instanceof Integer danger && danger > 0
					&& call(ROMAN, null, danger) instanceof String roman) {
				lines.add(Component.translatable("mobcounter.info.danger", roman).withStyle(ChatFormatting.GOLD));
			}
		}
		return lines;
	}

	/** True for a crop that stands still because it is freezing outdoors. */
	static boolean tooColdToGrow(Level level, BlockPos pos, Block block) {
		boolean crop = block instanceof CropBlock || block instanceof StemBlock || block instanceof SweetBerryBushBlock || block instanceof CocoaBlock;
		return crop && Boolean.FALSE.equals(call(CAN_GROW, null, level, pos));
	}
}
