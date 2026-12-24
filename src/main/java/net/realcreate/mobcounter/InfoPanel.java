package net.realcreate.mobcounter;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.realcreate.mobcounter.mixin.BossHealthOverlayAccessor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The info panel at the top of the screen (like WTHIT/Jade): what you are looking at, with its icon,
 * name, health bar and useful details, and the mod it comes from.
 */
final class InfoPanel {
	private static final int PADDING = 4;
	private static final int ICON = 16;
	/** Jade's dark theme: near-black background, a 1px border fading from grey at the top to darker grey. */
	private static final int BACKGROUND = 0xF0131313;
	private static final int BORDER_TOP = 0xFF383838;
	private static final int BORDER_BOTTOM = 0xFF242424;

	/** One line of the panel. */
	private sealed interface Line permits Text, Hearts, Contents, Tool {}

	private record Text(Component text) implements Line {}

	/** Health as hearts (and the numbers, small). {@code label} is the plain text version ("❤ 10 / 20"). */
	private record Hearts(float health, float max, float absorption, Component label) implements Line {}

	/** What a remembered container holds, as item icons with counts; {@code more} = kinds not shown. */
	private record Contents(List<ItemStack> items, int more, Component label) implements Line {}

	/**
	 * The weakest tool that harvests the block, drawn as an icon at the right end of the name line, with ✔/✖
	 * for the tool in your hand (null = no check: any tool works, this one is just fastest).
	 */
	private record Tool(ItemStack tool, @Nullable Boolean ok, Component label) implements Line {}

	/** Size of the tool icon next to the name. */
	private static final int TOOL_ICON = 12;
	/** Container contents: icons per row, rows, and the size of one cell. */
	private static final int ITEMS_PER_ROW = 8;
	private static final int ITEM_ROWS = 2;
	private static final int CELL = 17;
	/** Above this many hearts, show one heart and the numbers instead of a row of hearts. */
	private static final int MAX_HEARTS = 20;
	private static final int HEARTS_PER_ROW = 10;

	/** Tool tiers from weakest to strongest (golden mines like wooden, so it is left out). */
	private static final Item[][] TIERS = {
			{Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.COPPER_PICKAXE, Items.IRON_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE},
			{Items.WOODEN_AXE, Items.STONE_AXE, Items.COPPER_AXE, Items.IRON_AXE, Items.DIAMOND_AXE, Items.NETHERITE_AXE},
			{Items.WOODEN_SHOVEL, Items.STONE_SHOVEL, Items.COPPER_SHOVEL, Items.IRON_SHOVEL, Items.DIAMOND_SHOVEL, Items.NETHERITE_SHOVEL},
			{Items.WOODEN_HOE, Items.STONE_HOE, Items.COPPER_HOE, Items.IRON_HOE, Items.DIAMOND_HOE, Items.NETHERITE_HOE}};
	private static final List<TagKey<Block>> TOOL_TAGS = List.of(
			BlockTags.MINEABLE_WITH_PICKAXE, BlockTags.MINEABLE_WITH_AXE, BlockTags.MINEABLE_WITH_SHOVEL, BlockTags.MINEABLE_WITH_HOE);

	/** What to draw as the icon: a mob's head, an item, or nothing. */
	private record Icon(@Nullable Mob head, @Nullable ItemStack item) {
		static final Icon NONE = new Icon(null, null);
	}

	private record Info(Icon icon, List<Line> lines) {}

	private static final Map<String, String> MOD_NAMES = new HashMap<>();
	private static boolean warned;

	private InfoPanel() {}

	// ---------------------------------------------------------------- animation (like Jade)

	/** What is being shown (kept for a moment after you look away, so it can fade out). */
	private static @Nullable Info shown;
	private static long lastSeenNanos;
	private static long lastFrameNanos;
	/** 0 = invisible, 1 = fully shown. */
	private static float alpha;
	/** The box size right now, moving smoothly towards the size the contents need. */
	private static float boxW, boxH;
	/** The size setting as drawn right now: it glides to a new size instead of jumping. */
	private static float shownScale = -1;
	private static long lastScaleNanos;
	/** Top edge of the panel the last time it was drawn (used by the game test). */
	static int lastTop = -1;
	private static final long HOLD_NANOS = 150_000_000L;
	private static final float FADE_IN_SECONDS = 0.10f;
	private static final float FADE_OUT_SECONDS = 0.15f;

	/** HUD callback. */
	static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		SmoothText.active = false; // in case a frame was cut off while drawing the panel
		long now = System.nanoTime();
		float dt = lastFrameNanos == 0 ? 0f : Math.min(0.1f, (now - lastFrameNanos) / 1e9f);
		lastFrameNanos = now;
		if (!MobCounterConfig.get().infoPanel || client.player == null || client.level == null || GameCompat.hudHidden()) {
			shown = null;
			alpha = 0;
			return;
		}
		float partialTick = delta.getGameTimeDeltaPartialTick(false);
		Info info = describe(client, pick(client, partialTick));
		boolean appearing = false;
		if (info != null) {
			appearing = shown == null || alpha <= 0;
			shown = info;
			lastSeenNanos = now;
			alpha = Math.min(1f, alpha + dt / FADE_IN_SECONDS);
		} else if (shown != null && now - lastSeenNanos > HOLD_NANOS) {
			alpha = Math.max(0f, alpha - dt / FADE_OUT_SECONDS);
		}
		if (shown == null) return;
		if (alpha <= 0 && info == null) {
			shown = null;
			return;
		}
		// The very first frame of a fade-in still draws a little, so it never skips a frame.
		draw(graphics, client.font, shown, partialTick, appearing, Math.max(alpha, 0.05f), dt);
	}

	/** How far the panel looks (further than you can reach, like WTHIT). */
	static final double REACH = 8.0;

	/**
	 * What the player is looking at, up to {@link #REACH} blocks away: the nearest mob/entity or block
	 * along the line of sight (fluids are looked through).
	 */
	static @Nullable HitResult pick(Minecraft client, float partialTick) {
		Entity viewer = client.getCameraEntity() != null ? client.getCameraEntity() : client.player;
		if (viewer == null || client.level == null) return null;
		Vec3 eye = viewer.getEyePosition(partialTick);
		Vec3 look = viewer.getViewVector(partialTick);
		Vec3 end = eye.add(look.scale(REACH));
		BlockHitResult block = client.level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, viewer));
		double maxSq = block.getType() == HitResult.Type.MISS ? REACH * REACH : block.getLocation().distanceToSqr(eye);
		AABB area = viewer.getBoundingBox().expandTowards(look.scale(REACH)).inflate(1.0);
		EntityHitResult entity = ProjectileUtil.getEntityHitResult(viewer, eye, end, area,
				// Invisible mobs and players are skipped like in Jade (unless you can see them, e.g. a teammate).
				e -> !e.isSpectator() && e.isPickable() && e != client.player && !LivingSeasons.hidden(e)
						&& (client.player == null || !e.isInvisibleTo(client.player)), maxSq);
		if (entity != null) return entity;
		return block.getType() == HitResult.Type.MISS ? null : block;
	}

	/** What the panel would show for this hit, or null for nothing (also used by the game test). */
	static @Nullable List<String> describeText(Minecraft client, @Nullable HitResult hit) {
		Info info = describe(client, hit);
		if (info == null) return null;
		List<String> out = new ArrayList<>();
		for (Line l : info.lines()) {
			out.add(switch (l) {
				case Text t -> t.text().getString();
				case Hearts h -> h.label().getString();
				case Contents i -> i.label().getString();
				case Tool t -> t.label().getString();
			});
		}
		return out;
	}

	private static @Nullable Info describe(Minecraft client, @Nullable HitResult hit) {
		if (hit == null || hit.getType() == HitResult.Type.MISS) return null;
		try {
			if (hit instanceof EntityHitResult e) return describeEntity(client, e.getEntity());
			if (hit instanceof BlockHitResult b) return describeBlock(client, b.getBlockPos());
		} catch (RuntimeException ex) {
			// A modded mob or block that doesn't like being looked at this way: just show nothing.
			if (!warned) {
				warned = true;
				MobCounterClient.LOGGER.warn("Info panel couldn't describe {}", hit, ex);
			}
		}
		return null;
	}

	// ---------------------------------------------------------------- mobs and other entities

	private static Info describeEntity(Minecraft client, Entity entity) {
		List<Line> lines = new ArrayList<>();
		Icon icon = Icon.NONE;

		if (entity instanceof ItemEntity item) {
			ItemStack stack = item.getItem();
			icon = new Icon(null, stack);
			MutableComponent name = stack.getHoverName().copy();
			if (stack.getCount() > 1) name.append(Component.literal(" ×" + stack.getCount()).withStyle(ChatFormatting.GRAY));
			lines.add(new Text(name.withStyle(ChatFormatting.WHITE)));
			addMod(lines, BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace());
			return new Info(icon, lines);
		}

		lines.add(new Text(entity.getDisplayName().copy().withStyle(ChatFormatting.WHITE)));
		if (entity instanceof Mob mob && MobListHud.hasHead(mob.getType()) && !mob.isInvisible()) {
			icon = new Icon(mob, null);
		} else {
			Optional<ItemStack> egg = Ui.spawnEgg(entity.getType());
			if (egg != null && egg.isPresent()) icon = new Icon(null, egg.get());
		}

		if (entity instanceof LivingEntity living) {
			lines.add(new Hearts(living.getHealth(), living.getMaxHealth(), living.getAbsorptionAmount(),
					Component.literal("❤ " + number(living.getHealth()) + " / " + number(living.getMaxHealth())
							+ (living.getAbsorptionAmount() > 0 ? " +" + number(living.getAbsorptionAmount()) : ""))));
			if (living.getArmorValue() > 0) {
				lines.add(new Text(Component.translatable("mobcounter.info.armor", living.getArmorValue()).withStyle(ChatFormatting.GRAY)));
			}
		}

		List<Component> tags = new ArrayList<>();
		if (entity instanceof LivingEntity living && living.isBaby()) tags.add(Component.translatable("mobcounter.info.baby"));
		if (entity instanceof Mob mob && mob.isSaddled()) tags.add(Component.translatable("mobcounter.info.saddled"));
		if (entity instanceof Villager villager) {
			VillagerData data = villager.getVillagerData();
			tags.add(data.profession().value().name().copy()
					.append(" · ").append(Component.translatable("merchant.level." + data.level())));
		}
		if (!tags.isEmpty()) lines.add(new Text(join(tags).withStyle(ChatFormatting.YELLOW)));

		for (Component line : LivingSeasons.describe(client, entity)) lines.add(new Text(line));

		if (entity instanceof OwnableEntity ownable) {
			String owner = ownerName(client, ownable);
			if (owner != null) {
				lines.add(new Text(Component.translatable("mobcounter.info.owner", owner).withStyle(ChatFormatting.GREEN)));
			}
		}

		// Llamas and camels are AbstractHorses too, but you can't steer a llama and camels dash instead of jumping.
		if (entity instanceof AbstractHorse horse && !(horse instanceof Llama) && !(horse instanceof Camel)) {
			double speed = horse.getAttributeValue(Attributes.MOVEMENT_SPEED) * SPEED_TO_MPS;
			double jump = jumpHeight(horse.getAttributeValue(Attributes.JUMP_STRENGTH));
			lines.add(new Text(Component.translatable("mobcounter.info.horse",
					tiered(String.format("%.1f", speed), speed, SPEED_MIN, SPEED_MAX),
					tiered(String.format("%.1f", jump), jump, JUMP_MIN, JUMP_MAX)).withStyle(ChatFormatting.GRAY)));
		}

		addMod(lines, EntityType.getKey(entity.getType()).getNamespace());
		return new Info(icon, lines);
	}

	/** Horse movement speed attribute to metres (blocks) per second. */
	private static final double SPEED_TO_MPS = 42.157;
	/** Range of a random horse: speed attribute 0.1125-0.3375, jump strength 0.4-1.0. */
	private static final double SPEED_MIN = 0.1125 * SPEED_TO_MPS, SPEED_MAX = 0.3375 * SPEED_TO_MPS;
	private static final double JUMP_MIN = jumpHeight(0.4), JUMP_MAX = jumpHeight(1.0);
	/** Worst to best: red, orange, yellow, green, aqua. */
	private static final ChatFormatting[] TIERS_COLOURS = {
			ChatFormatting.RED, ChatFormatting.GOLD, ChatFormatting.YELLOW, ChatFormatting.GREEN, ChatFormatting.AQUA};

	/** How high (in blocks) a horse with this jump strength jumps. */
	static double jumpHeight(double strength) {
		double j = strength;
		return Math.max(0, -0.1817584952 * j * j * j + 3.689713992 * j * j + 2.128599134 * j - 0.343930367);
	}

	/** The value coloured by where it lies between the worst and best horse (five equal steps). */
	static Component tiered(String text, double value, double min, double max) {
		double f = (value - min) / (max - min);
		int tier = (int) Math.clamp(Math.floor(f * TIERS_COLOURS.length), 0, TIERS_COLOURS.length - 1);
		return Component.literal(text).withStyle(TIERS_COLOURS[tier]);
	}

	private static @Nullable String ownerName(Minecraft client, OwnableEntity ownable) {
		EntityReference<LivingEntity> ref = ownable.getOwnerReference();
		if (ref == null) return null;
		if (client.getConnection() != null) {
			PlayerInfo info = client.getConnection().getPlayerInfo(ref.getUUID());
			if (info != null) return info.getProfile().name();
		}
		LivingEntity owner = ownable.getOwner();
		if (owner != null) return owner.getName().getString();
		return ref.getUUID().toString().substring(0, 8) + "…"; // owner not online
	}

	// ---------------------------------------------------------------- blocks

	private static @Nullable Info describeBlock(Minecraft client, BlockPos pos) {
		BlockState state = client.level.getBlockState(pos);
		if (state.isAir()) return null;
		Block block = state.getBlock();
		List<Line> lines = new ArrayList<>();
		lines.add(new Text(block.getName().copy().withStyle(ChatFormatting.WHITE)));

		ItemStack stack = ItemStack.EMPTY;
		try {
			stack = state.getCloneItemStack(client.level, pos, false);
		} catch (RuntimeException ignored) {
		}
		if (stack.isEmpty()) stack = new ItemStack(block.asItem());
		Icon icon = stack.isEmpty() ? Icon.NONE : new Icon(null, stack);

		// Growth, redstone power, honey...
		for (Property<?> property : state.getProperties()) {
			if (!(property instanceof IntegerProperty ip)) continue;
			int value = state.getValue(ip);
			int max = Collections.max(ip.getPossibleValues());
			switch (property.getName()) {
				case "age" -> {
					lines.add(new Text(value >= max
							? Component.translatable("mobcounter.info.grown").withStyle(ChatFormatting.GREEN)
							: Component.translatable("mobcounter.info.growth", Math.round(100f * value / max)).withStyle(ChatFormatting.YELLOW)));
					if (value < max && LivingSeasons.tooColdToGrow(client.level, pos, block)) {
						lines.add(new Text(Component.translatable("mobcounter.info.too_cold").withStyle(ChatFormatting.AQUA)));
					}
				}
				case "power" -> lines.add(new Text(Component.translatable("mobcounter.info.power", value).withStyle(ChatFormatting.RED)));
				case "honey_level" -> lines.add(new Text(Component.translatable("mobcounter.info.honey", value, max).withStyle(ChatFormatting.GOLD)));
				default -> {}
			}
		}

		// A container the chest tracker remembers: what was in it, and when it was checked.
		ChestTracker.Record remembered = MobCounterConfig.get().chestTracker ? ChestTracker.find(client.level, pos) : null;
		if (remembered != null) {
			List<ItemStack> items = remembered.merged();
			// Plain text version, for the game test and screen readers: "Has: 32× Iron Ingot, 5× Bread +1 more".
			MutableComponent has = Component.translatable("mobcounter.info.chest_has");
			if (items.isEmpty()) has.append(Component.translatable("mobcounter.chests.empty"));
			for (int i = 0; i < Math.min(3, items.size()); i++) {
				if (i > 0) has.append(", ");
				has.append(items.get(i).getCount() + "× ").append(items.get(i).getHoverName());
			}
			if (items.size() > 3) has.append(Component.translatable("mobcounter.info.chest_more", items.size() - 3));
			if (items.isEmpty()) {
				lines.add(new Text(Component.translatable("mobcounter.info.chest_empty").withStyle(ChatFormatting.GRAY)));
			} else {
				int max = ITEMS_PER_ROW * ITEM_ROWS;
				List<ItemStack> showList = items.size() <= max ? items : items.subList(0, max);
				lines.add(new Contents(showList, items.size() - showList.size(), has));
			}
			lines.add(new Text(Component.translatable("mobcounter.info.chest_checked", ChestTracker.ago(remembered.updated()))
					.withStyle(ChatFormatting.DARK_GRAY)));
		}

		// The weakest tool that gets the drop (as an icon), and whether the one in your hand does.
		Line toolLine = toolLine(client, state);
		if (toolLine != null) lines.add(toolLine);

		addMod(lines, BuiltInRegistries.BLOCK.getKey(block).getNamespace());
		return new Info(icon, lines);
	}

	private static @Nullable Line toolLine(Minecraft client, BlockState state) {
		int type = -1;
		for (int i = 0; i < TOOL_TAGS.size(); i++) {
			if (is(state, TOOL_TAGS.get(i))) {
				type = i;
				break;
			}
		}
		boolean needsTool = state.requiresCorrectToolForDrops();
		if (type < 0) {
			// Needs a special tool we don't know (modded): just say whether the one in hand works.
			if (!needsTool) return null;
			boolean ok = client.player.hasCorrectToolForDrops(state);
			return new Text(Component.translatable(ok ? "mobcounter.info.harvest_ok" : "mobcounter.info.harvest_unknown")
					.withStyle(ok ? ChatFormatting.GREEN : ChatFormatting.RED));
		}
		if (!needsTool) {
			// Any tool (or a hand) gets the drop; the tool type just makes it faster.
			ItemStack icon = new ItemStack(TIERS[type][0]);
			return new Tool(icon, null, Component.translatable("mobcounter.info.tool_fastest", toolTypeName(type)).withStyle(ChatFormatting.GRAY));
		}
		ItemStack weakest = null;
		for (Item tier : TIERS[type]) {
			ItemStack stack = new ItemStack(tier);
			if (stack.isCorrectToolForDrops(state)) {
				weakest = stack;
				break;
			}
		}
		boolean ok = client.player.hasCorrectToolForDrops(state);
		if (weakest == null) {
			// Not even netherite (modded block with a higher tier): show netherite as "at least".
			weakest = new ItemStack(TIERS[type][TIERS[type].length - 1]);
		}
		Component label = ok
				? Component.translatable("mobcounter.info.harvest_ok").withStyle(ChatFormatting.GREEN)
				: Component.translatable("mobcounter.info.harvest_no", weakest.getHoverName()).withStyle(ChatFormatting.RED);
		return new Tool(weakest, ok, label);
	}

	private static Component toolTypeName(int type) {
		return Component.translatable(switch (type) {
			case 0 -> "mobcounter.info.tool.pickaxe";
			case 1 -> "mobcounter.info.tool.axe";
			case 2 -> "mobcounter.info.tool.shovel";
			default -> "mobcounter.info.tool.hoe";
		});
	}

	private static boolean is(BlockState state, TagKey<Block> tag) {
		return state.is(tag, s -> true);
	}

	// ---------------------------------------------------------------- helpers

	private static void addMod(List<Line> lines, String namespace) {
		if (!MobCounterConfig.get().infoShowMod) return;
		String name = MOD_NAMES.computeIfAbsent(namespace, ns -> FabricLoader.getInstance().getModContainer(ns)
				.map(c -> c.getMetadata().getName())
				.orElse(Character.toUpperCase(ns.charAt(0)) + ns.substring(1)));
		lines.add(new Text(Component.literal(name).withStyle(ChatFormatting.BLUE, ChatFormatting.ITALIC)));
	}

	private static MutableComponent join(List<Component> parts) {
		MutableComponent out = Component.empty();
		for (int i = 0; i < parts.size(); i++) {
			if (i > 0) out.append(" · ");
			out.append(parts.get(i));
		}
		return out;
	}

	private static String number(float v) {
		return v == Math.floor(v) ? String.valueOf((int) v) : String.format("%.1f", v);
	}

	// ---------------------------------------------------------------- drawing

	private static @Nullable Tool toolOf(Info info) {
		for (Line l : info.lines()) if (l instanceof Tool t) return t;
		return null;
	}

	private static int heartsShown(Hearts h) {
		return (int) Math.ceil(Math.max(1f, h.max()) / 2f);
	}

	private static boolean heartsCompact(Hearts h) {
		return heartsShown(h) + (int) Math.ceil(h.absorption() / 2f) > MAX_HEARTS;
	}

	private static String heartsNumbers(Hearts h) {
		return number(h.health()) + "/" + number(h.max()) + (h.absorption() > 0 ? " +" + number(h.absorption()) : "");
	}

	private static int lineWidth(Font font, Line line) {
		return switch (line) {
			case Text t -> font.width(t.text());
			case Hearts h -> {
				if (heartsCompact(h)) yield 9 + 2 + font.width(heartsNumbers(h));
				int n = Math.min(HEARTS_PER_ROW, heartsShown(h) + (int) Math.ceil(h.absorption() / 2f));
				yield n * 8 + 1 + 3 + font.width(heartsNumbers(h));
			}
			case Contents i -> Math.max(Math.min(ITEMS_PER_ROW, i.items().size()) * CELL,
					i.more() > 0 ? font.width(more(i.more())) : 0);
			case Tool t -> 0; // drawn at the end of the first line
		};
	}

	private static int heartRows(Hearts h) {
		if (heartsCompact(h)) return 1;
		int n = heartsShown(h) + (int) Math.ceil(h.absorption() / 2f);
		return (n + HEARTS_PER_ROW - 1) / HEARTS_PER_ROW;
	}

	private static int lineHeight(Font font, Line line, boolean first, @Nullable Tool tool) {
		return switch (line) {
			case Text t -> first && tool != null ? Math.max(font.lineHeight + 1, TOOL_ICON + 1) : font.lineHeight + 1;
			case Hearts h -> heartRows(h) * 10;
			case Contents i -> {
				int rows = (i.items().size() + ITEMS_PER_ROW - 1) / ITEMS_PER_ROW;
				yield rows * CELL + 1 + (i.more() > 0 ? font.lineHeight + 1 : 0);
			}
			case Tool t -> 0;
		};
	}

	private static Component more(int n) {
		return Component.translatable("mobcounter.info.items_more", n);
	}

	/** Colour with its alpha multiplied (for fading). */
	private static int fade(int argb, float alpha) {
		int a = Math.round(((argb >>> 24) & 0xFF) * alpha);
		return (Math.max(a, 4) << 24) | (argb & 0xFFFFFF);
	}

	/** Size the contents need, without the size setting: {width, height}. */
	private static int[] size(Font font, Info info) {
		Tool tool = toolOf(info);
		boolean hasIcon = info.icon() != Icon.NONE;
		int textX = hasIcon ? ICON + 6 : 0;
		int contentW = 0, contentH = -1;
		for (int i = 0; i < info.lines().size(); i++) {
			Line l = info.lines().get(i);
			int w = lineWidth(font, l);
			if (i == 0 && tool != null) w += 6 + TOOL_ICON + 2;
			contentW = Math.max(contentW, w);
			contentH += lineHeight(font, l, i == 0, tool);
		}
		return new int[]{contentW + textX + 2 * PADDING, Math.max(hasIcon ? ICON : 0, contentH) + 2 * PADDING};
	}

	/** Margin from the screen edges. */
	private static final int EDGE = 3;

	/** Where the panel goes for its on-screen size (already scaled): {x, y}, from the position setting. */
	static int[] placeAt(int screenW, int screenH, int w, int h) {
		MobCounterConfig cfg = MobCounterConfig.get();
		int x = EDGE + Math.round(cfg.infoX * Math.max(0, screenW - w - 2 * EDGE));
		int y = EDGE + Math.round(cfg.infoY * Math.max(0, screenH - h - 2 * EDGE));
		return new int[]{x, y};
	}

	/** Sets the position setting so the panel's top-left corner is at (x, y) (used when dragging it). */
	static void moveTo(double x, double y, int screenW, int screenH, int w, int h) {
		MobCounterConfig cfg = MobCounterConfig.get();
		int freeW = screenW - w - 2 * EDGE, freeH = screenH - h - 2 * EDGE;
		cfg.infoX = freeW > 0 ? (float) Math.clamp((x - EDGE) / freeW, 0.0, 1.0) : 0.5f;
		cfg.infoY = freeH > 0 ? (float) Math.clamp((y - EDGE) / freeH, 0.0, 1.0) : 0f;
	}

	/**
	 * Bottom edge of the boss bars at the top of the screen (0 if there are none). Vanilla draws the first bar
	 * at y 12 and each next one 19 lower, until a third of the screen is used.
	 */
	static int bossBarsBottom(Minecraft client, int screenH) {
		int n;
		try {
			n = ((BossHealthOverlayAccessor) GameCompat.bossOverlay()).mobcounter$events().size();
		} catch (RuntimeException e) {
			return 0;
		}
		if (n == 0) return 0;
		int y = 12, last = 12;
		for (int i = 0; i < n; i++) {
			last = y;
			y += 19;
			if (y >= screenH / 3) break;
		}
		return last + 5 + LivingSeasons.dialHeight();
	}

	/** True if the box overlaps the boss bars area (182 wide, centred, from the top down to {@code bottom}). */
	private static boolean coversBossBars(int screenW, int bottom, int x, int y, int w) {
		return bottom > 0 && y < bottom && x < screenW / 2 + 92 && x + w > screenW / 2 - 92;
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, Info info, float partialTick, boolean appearing,
			float alpha, float dt) {
		int[] target = size(font, info);
		// The box slides smoothly to its new size when you look at something else.
		if (appearing || boxW <= 0) {
			boxW = target[0];
			boxH = target[1];
		} else {
			float k = 1f - (float) Math.exp(-dt * 20f);
			boxW += (target[0] - boxW) * k;
			boxH += (target[1] - boxH) * k;
			if (Math.abs(target[0] - boxW) < 0.5f) boxW = target[0];
			if (Math.abs(target[1] - boxH) < 0.5f) boxH = target[1];
		}
		int width = Math.round(boxW), height = Math.round(boxH);
		float scale = animatedScale(appearing);
		int sw = Math.round(width * scale), sh = Math.round(height * scale);
		int screenW = graphics.guiWidth(), screenH = graphics.guiHeight();
		int[] at = placeAt(screenW, screenH, sw, sh);
		at[1] = LivingSeasons.belowDial(screenW, at[0], at[1], sw);

		// Boss bars: move below them, hide while they show, or draw over them.
		int mode = MobCounterConfig.get().infoBossBar;
		if (mode != MobCounterConfig.BOSS_OVER) {
			int bottom = bossBarsBottom(Minecraft.getInstance(), screenH);
			if (coversBossBars(screenW, bottom, at[0], at[1], sw)) {
				if (mode == MobCounterConfig.BOSS_HIDE) return;
				at[1] = bottom + EDGE;
			}
		}
		lastTop = at[1];
		render(graphics, font, info, partialTick, alpha, at[0], at[1], width, height, scale);
	}

	/** A sample panel for the move screen. Returns where it was drawn: {x, y, width, height} (on screen). */
	static int[] drawPreview(GuiGraphicsExtractor graphics, Font font, float partialTick) {
		List<Line> lines = new ArrayList<>();
		lines.add(new Text(Component.translatable("entity.minecraft.zombie").withStyle(ChatFormatting.WHITE)));
		lines.add(new Hearts(17, 20, 0, Component.literal("❤ 17 / 20")));
		if (MobCounterConfig.get().infoShowMod) lines.add(new Text(Component.literal("Minecraft").withStyle(ChatFormatting.BLUE, ChatFormatting.ITALIC)));
		// Before any world was joined (settings opened from the title screen) items can't be made yet: no icon then.
		Icon icon = Items.ZOMBIE_HEAD.builtInRegistryHolder().areComponentsBound() ? new Icon(null, new ItemStack(Items.ZOMBIE_HEAD)) : Icon.NONE;
		Info info = new Info(icon, lines);
		int[] size = size(font, info);
		float scale = animatedScale(false);
		int sw = Math.round(size[0] * scale), sh = Math.round(size[1] * scale);
		int[] at = placeAt(graphics.guiWidth(), graphics.guiHeight(), sw, sh);
		render(graphics, font, info, partialTick, 1f, at[0], at[1], size[0], size[1], scale);
		return new int[]{at[0], at[1], sw, sh};
	}

	/**
	 * The panel size to draw this frame. When the size setting changes (e.g. while dragging the Size slider) the
	 * panel grows or shrinks smoothly to it over about a fifth of a second; when it {@code snap}s (the panel is
	 * just appearing) it is drawn at the set size straight away.
	 */
	static float animatedScale(boolean snap) {
		float target = MobCounterConfig.get().infoScale;
		long now = System.nanoTime();
		float dt = lastScaleNanos == 0 ? 0f : Math.min(0.1f, (now - lastScaleNanos) / 1e9f);
		lastScaleNanos = now;
		if (snap || shownScale <= 0 || dt <= 0) {
			shownScale = target;
		} else {
			shownScale += (target - shownScale) * (1f - (float) Math.exp(-dt * 18f));
			if (Math.abs(target - shownScale) < 0.002f) shownScale = target;
		}
		return shownScale;
	}

	/** Draws the box with its top-left corner at (x, y), {@code scale} times the size of width x height. */
	private static void render(GuiGraphicsExtractor graphics, Font font, Info info, float partialTick, float alpha,
			int px, int py, int width, int height, float scale) {
		Tool tool = toolOf(info);
		boolean hasIcon = info.icon() != Icon.NONE;
		int textX = hasIcon ? ICON + 6 : 0;
		int x = 0, y = 0;

		// Grows a little while it fades in or out (from the top middle).
		float eased = 1f - (1f - alpha) * (1f - alpha);
		float grow = 0.92f + 0.08f * eased;
		// At in-between sizes, text, items and hearts are drawn smoothly instead of jagged (see SmoothText).
		SmoothText.active = SmoothText.needed(scale * grow);
		graphics.pose().pushMatrix();
		graphics.pose().translate(px + width * scale / 2f, py);
		graphics.pose().scale(scale * grow);
		graphics.pose().translate(-width / 2f, 0);

		// Background with cut corners, and a border fading from the top colour to the bottom colour.
		graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, fade(BACKGROUND, alpha));
		graphics.fill(x + 1, y, x + width - 1, y + 1, fade(BORDER_TOP, alpha));
		graphics.fill(x + 1, y + height - 1, x + width - 1, y + height, fade(BORDER_BOTTOM, alpha));
		graphics.fillGradient(x, y + 1, x + 1, y + height - 1, fade(BORDER_TOP, alpha), fade(BORDER_BOTTOM, alpha));
		graphics.fillGradient(x + width - 1, y + 1, x + width, y + height - 1, fade(BORDER_TOP, alpha), fade(BORDER_BOTTOM, alpha));

		// While the box is still resizing, the new contents may be bigger than it: cut them off at the edge.
		graphics.enableScissor(x + 1, y + 1, x + width - 1, y + height - 1);
		// Items and mob heads can't be see-through, so they only appear once the box is mostly faded in.
		boolean solid = alpha >= 0.5f;
		float[] headAt = null;
		int contentTop = y + PADDING;
		int inner = height - 2 * PADDING;
		if (hasIcon && solid) {
			int ix = x + PADDING, iy = contentTop + Math.max(0, (inner - ICON) / 2);
			if (info.icon().head() != null) {
				// Drawn after the box (below), at its real place on screen: the 3D mob renderer ignores scaling.
				headAt = new float[]{ix, iy};
			} else if (info.icon().item() != null) {
				graphics.item(info.icon().item(), ix, iy);
			}
		}

		int ty = contentTop;
		int tx = x + PADDING + textX;
		int right = x + width - PADDING;
		for (int i = 0; i < info.lines().size(); i++) {
			Line l = info.lines().get(i);
			int lh = lineHeight(font, l, i == 0, tool);
			switch (l) {
				case Text t -> {
					int textY = ty + (lh - 1 - font.lineHeight) / 2 + 1;
					graphics.text(font, t.text(), tx, textY, fade(Ui.WHITE, alpha), true);
					if (i == 0 && tool != null) drawTool(graphics, font, tool, right - TOOL_ICON, ty, solid, alpha);
				}
				case Hearts h -> drawHearts(graphics, font, h, tx, ty, alpha);
				case Contents it -> {
					if (solid) {
						for (int k = 0; k < it.items().size(); k++) {
							int cx = tx + (k % ITEMS_PER_ROW) * CELL, cy = ty + (k / ITEMS_PER_ROW) * CELL;
							ItemStack stack = it.items().get(k);
							graphics.item(stack, cx, cy);
							Ui.itemCount(graphics, font, Ui.shortCount(stack.getCount()), cx, cy, Ui.WHITE);
						}
					}
					if (it.more() > 0) {
						int rows = (it.items().size() + ITEMS_PER_ROW - 1) / ITEMS_PER_ROW;
						graphics.text(font, more(it.more()), tx, ty + rows * CELL + 1, fade(Ui.GRAY, alpha), true);
					}
				}
				case Tool t -> {}
			}
			ty += lh;
		}
		graphics.disableScissor();
		graphics.pose().popMatrix();
		SmoothText.active = false;
		if (headAt != null) {
			float k = scale * grow;
			int size = Math.max(4, Math.round(ICON * k));
			int hx = Math.round(px + width * scale / 2f + (headAt[0] - width / 2f) * k);
			int hy = Math.round(py + headAt[1] * k);
			MobListHud.drawHead(graphics, info.icon().head(), hx, hy, size, partialTick);
		}
	}

	private static void drawTool(GuiGraphicsExtractor graphics, Font font, Tool t, int x, int y, boolean solid, float alpha) {
		if (!solid) return;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(TOOL_ICON / 16.0f);
		graphics.item(t.tool(), 0, 0);
		graphics.pose().popMatrix();
		if (t.ok() != null) {
			// Small tick or cross in the bottom-right corner of the icon, like WTHIT/Jade.
			String mark = t.ok() ? "✔" : "✖";
			graphics.pose().pushMatrix();
			graphics.pose().translate(x + TOOL_ICON + 2, y + TOOL_ICON + 1);
			graphics.pose().scale(0.75f);
			graphics.text(font, mark, -font.width(mark), -font.lineHeight + 1, fade(t.ok() ? 0xFF55FF55 : 0xFFFF5555, alpha), true);
			graphics.pose().popMatrix();
		}
	}

	private static final Identifier HEART_CONTAINER = Identifier.withDefaultNamespace("hud/heart/container");
	private static final Identifier HEART_FULL = Identifier.withDefaultNamespace("hud/heart/full");
	private static final Identifier HEART_HALF = Identifier.withDefaultNamespace("hud/heart/half");
	private static final Identifier GOLD_FULL = Identifier.withDefaultNamespace("hud/heart/absorbing_full");
	private static final Identifier GOLD_HALF = Identifier.withDefaultNamespace("hud/heart/absorbing_half");

	/** Hearts like the player's health bar (rows of 10), or one heart and the numbers for big mobs. */
	private static void drawHearts(GuiGraphicsExtractor graphics, Font font, Hearts h, int x, int y, float alpha) {
		String numbers = heartsNumbers(h);
		if (heartsCompact(h)) {
			heart(graphics, font, HEART_CONTAINER, x, y, alpha);
			heart(graphics, font, HEART_FULL, x, y, alpha);
			graphics.text(font, numbers, x + 11, y + 1, fade(0xFFFF8080, alpha), true);
			return;
		}
		int containers = heartsShown(h);
		int halves = h.health() <= 0 ? 0 : Math.max(1, (int) Math.ceil(h.health()));
		int goldHalves = (int) Math.ceil(h.absorption());
		int total = containers + (goldHalves + 1) / 2;
		for (int i = 0; i < total; i++) {
			int hx = x + (i % HEARTS_PER_ROW) * 8, hy = y + (i / HEARTS_PER_ROW) * 10;
			heart(graphics, font, HEART_CONTAINER, hx, hy, alpha);
			if (i < containers) {
				int left = halves - 2 * i;
				if (left >= 2) heart(graphics, font, HEART_FULL, hx, hy, alpha);
				else if (left == 1) heart(graphics, font, HEART_HALF, hx, hy, alpha);
			} else {
				int left = goldHalves - 2 * (i - containers);
				heart(graphics, font, left >= 2 ? GOLD_FULL : GOLD_HALF, hx, hy, alpha);
			}
		}
		int lastRow = (total - 1) / HEARTS_PER_ROW;
		int inLastRow = total - lastRow * HEARTS_PER_ROW;
		int nx = x + (lastRow == 0 ? inLastRow : HEARTS_PER_ROW) * 8 + 4;
		graphics.text(font, numbers, nx, y + lastRow * 10 + 1, fade(Ui.GRAY, alpha), true);
	}

	private static void heart(GuiGraphicsExtractor graphics, Font font, Identifier sprite, int x, int y, float alpha) {
		if (Ui.sprite(graphics, sprite, x, y, 9, 9, alpha)) return;
		// No sprites (shouldn't happen): a text heart instead.
		if (sprite != HEART_CONTAINER) {
			int color = sprite == GOLD_FULL || sprite == GOLD_HALF ? 0xFFFFD040 : 0xFFFF4040;
			graphics.text(font, "❤", x, y + 1, fade(color, alpha), true);
		}
	}
}
