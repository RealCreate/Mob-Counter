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
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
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
	private static final int BAR_W = 80;
	private static final int BAR_H = 5;
	private static final int BACKGROUND = 0xE0100010;
	private static final int BORDER_TOP = 0x805000FF;
	private static final int BORDER_BOTTOM = 0x8028007F;

	/** One line of the panel: text, or a bar (health) with a label after it. */
	private sealed interface Line permits Text, Bar, Tool {}

	private record Text(Component text) implements Line {}

	private record Bar(float value, float max, float extra, int color, Component label) implements Line {}

	/** The weakest tool that harvests the block, as an icon, with ✔/✖ for the tool in your hand (null = no check). */
	private record Tool(ItemStack tool, @Nullable Boolean ok, Component label) implements Line {}

	/** Size of the tool icon (items are 16 px; drawn smaller to fit a text line). */
	private static final int TOOL_ICON = 12;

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

	/** HUD callback. */
	static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		if (!MobCounterConfig.get().infoPanel || client.player == null || client.level == null || client.gui.hud.isHidden()) {
			return;
		}
		Info info = describe(client, pick(client, delta.getGameTimeDeltaPartialTick(false)));
		if (info == null) return;
		draw(graphics, client.font, info, delta.getGameTimeDeltaPartialTick(false));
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
				e -> !e.isSpectator() && e.isPickable() && e != client.player, maxSq);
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
				case Bar b -> b.label().getString();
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
		if (entity instanceof Mob mob && "minecraft".equals(EntityType.getKey(mob.getType()).getNamespace()) && !mob.isInvisible()) {
			icon = new Icon(mob, null);
		} else {
			Optional<ItemStack> egg = Ui.spawnEgg(entity.getType());
			if (egg != null && egg.isPresent()) icon = new Icon(null, egg.get());
		}

		if (entity instanceof LivingEntity living) {
			lines.add(new Bar(living.getHealth(), living.getMaxHealth(), living.getAbsorptionAmount(), 0xFFE03030,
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

		if (entity instanceof OwnableEntity ownable) {
			String owner = ownerName(client, ownable);
			if (owner != null) {
				lines.add(new Text(Component.translatable("mobcounter.info.owner", owner).withStyle(ChatFormatting.GREEN)));
			}
		}

		if (entity instanceof AbstractHorse horse) {
			double speed = horse.getAttributeValue(Attributes.MOVEMENT_SPEED) * 42.157;
			double j = horse.getAttributeValue(Attributes.JUMP_STRENGTH);
			double jump = -0.1817584952 * j * j * j + 3.689713992 * j * j + 2.128599134 * j - 0.343930367;
			lines.add(new Text(Component.translatable("mobcounter.info.horse",
					String.format("%.1f", speed), String.format("%.1f", Math.max(0, jump))).withStyle(ChatFormatting.AQUA)));
		}

		addMod(lines, EntityType.getKey(entity.getType()).getNamespace());
		return new Info(icon, lines);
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
				case "age" -> lines.add(new Text(value >= max
						? Component.translatable("mobcounter.info.grown").withStyle(ChatFormatting.GREEN)
						: Component.translatable("mobcounter.info.growth", Math.round(100f * value / max)).withStyle(ChatFormatting.YELLOW)));
				case "power" -> lines.add(new Text(Component.translatable("mobcounter.info.power", value).withStyle(ChatFormatting.RED)));
				case "honey_level" -> lines.add(new Text(Component.translatable("mobcounter.info.honey", value, max).withStyle(ChatFormatting.GOLD)));
				default -> {}
			}
		}

		// A container the chest tracker remembers: what was in it, and when it was checked.
		ChestTracker.Record remembered = MobCounterConfig.get().chestTracker ? ChestTracker.find(client.level, pos) : null;
		if (remembered != null) {
			List<ItemStack> items = remembered.merged();
			MutableComponent has = Component.translatable("mobcounter.info.chest_has");
			if (items.isEmpty()) has.append(Component.translatable("mobcounter.chests.empty"));
			for (int i = 0; i < Math.min(3, items.size()); i++) {
				if (i > 0) has.append(", ");
				has.append(items.get(i).getCount() + "× ").append(items.get(i).getHoverName());
			}
			if (items.size() > 3) has.append(Component.translatable("mobcounter.info.chest_more", items.size() - 3));
			lines.add(new Text(has.withStyle(ChatFormatting.GOLD)));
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

	private static int lineWidth(Font font, Line line) {
		return switch (line) {
			case Text t -> font.width(t.text());
			case Bar b -> BAR_W + 4 + font.width(b.label());
			case Tool t -> TOOL_ICON + 7 + font.width(t.label());
		};
	}

	private static int lineHeight(Font font, Line line) {
		return line instanceof Tool ? TOOL_ICON + 1 : font.lineHeight + 1;
	}

	private static void draw(GuiGraphicsExtractor graphics, Font font, Info info, float partialTick) {
		int textX = info.icon() == Icon.NONE ? 0 : ICON + 5;
		int width = 0;
		for (Line l : info.lines()) width = Math.max(width, lineWidth(font, l));
		int linesH = -1;
		for (Line l : info.lines()) linesH += lineHeight(font, l);
		int height = Math.max(info.icon() == Icon.NONE ? 0 : ICON, linesH);
		width += textX + 2 * PADDING;
		height += 2 * PADDING;

		int x = (graphics.guiWidth() - width) / 2;
		int y = 3;
		graphics.fill(x + 1, y, x + width - 1, y + height, BACKGROUND);
		graphics.fill(x, y + 1, x + width, y + height - 1, BACKGROUND);
		graphics.fill(x + 1, y + 1, x + width - 1, y + 2, BORDER_TOP);
		graphics.fill(x + 1, y + height - 2, x + width - 1, y + height - 1, BORDER_BOTTOM);
		graphics.fill(x + 1, y + 2, x + 2, y + height - 2, BORDER_TOP);
		graphics.fill(x + width - 2, y + 2, x + width - 1, y + height - 2, BORDER_TOP);

		int ix = x + PADDING, iy = y + PADDING;
		if (info.icon().head() != null) {
			MobListHud.drawHead(graphics, info.icon().head(), ix, iy, ICON, partialTick);
		} else if (info.icon().item() != null) {
			graphics.item(info.icon().item(), ix, iy);
		}

		int ty = y + PADDING;
		int tx = x + PADDING + textX;
		for (Line l : info.lines()) {
			if (l instanceof Text t) {
				graphics.text(font, t.text(), tx, ty, Ui.WHITE, true);
			} else if (l instanceof Bar b) {
				int by = ty + (font.lineHeight - BAR_H) / 2;
				graphics.fill(tx, by, tx + BAR_W, by + BAR_H, 0xFF300808);
				float max = Math.max(1f, b.max());
				int filled = Math.round(BAR_W * Math.clamp(b.value() / max, 0f, 1f));
				graphics.fill(tx, by, tx + filled, by + BAR_H, b.color());
				if (b.extra() > 0) {
					int extra = Math.round(BAR_W * Math.clamp(b.extra() / max, 0f, 1f));
					graphics.fill(tx, by + BAR_H - 2, tx + extra, by + BAR_H, 0xFFFFD040);
				}
				graphics.outline(tx - 1, by - 1, BAR_W + 2, BAR_H + 2, 0xFF000000);
				graphics.text(font, b.label(), tx + BAR_W + 4, ty, 0xFFFF6060, true);
			} else if (l instanceof Tool t) {
				graphics.pose().pushMatrix();
				graphics.pose().translate(tx, ty);
				graphics.pose().scale(TOOL_ICON / 16.0f);
				graphics.item(t.tool(), 0, 0);
				graphics.pose().popMatrix();
				if (t.ok() != null) {
					// Small tick or cross in the corner of the icon, like WTHIT.
					String mark = t.ok() ? "✔" : "✖";
					graphics.text(font, mark, tx + TOOL_ICON - font.width(mark) + 1, ty + TOOL_ICON - font.lineHeight + 2,
							t.ok() ? 0xFF55FF55 : 0xFFFF5555, true);
				}
				graphics.text(font, t.label(), tx + TOOL_ICON + 7, ty + (TOOL_ICON - font.lineHeight) / 2 + 1, Ui.WHITE, true);
			}
			ty += lineHeight(font, l);
		}
	}
}
