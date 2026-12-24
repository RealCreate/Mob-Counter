package net.realcreate.mobcounter;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Draws the mob counter box: a total, then one row per mob type with its head and count. */
public final class MobListHud {
	static final int PADDING = 4;
	static final int ICON = 14;
	static final int ROW_GAP = 2;
	private static final int BACKGROUND = 0x90000000;
	private static final int WHITE = Ui.WHITE;
	private static final int GRAY = Ui.GRAY;

	private static boolean headWarned;

	private MobListHud() {}

	/** HUD callback. */
	static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		if (!MobCounterConfig.get().enabled || client.player == null || GameCompat.hudHidden()
				|| GameCompat.screen() instanceof HudPositionScreen
				// The F3 screen fills the top corners with text; hide the box instead of drawing over it.
				|| client.getDebugOverlay().showDebugScreen()) {
			return;
		}
		Layout layout = layout(client.font, graphics.guiWidth(), graphics.guiHeight(), MobScanner.groups(), MobScanner.total());
		layout = layout.at(layout.x(), LivingSeasons.belowDial(graphics.guiWidth(), layout.x(), layout.y(), layout.width()));
		draw(graphics, client.font, layout, delta.getGameTimeDeltaPartialTick(false));
	}

	/**
	 * Everything needed to draw the box at a given place. {@code chunkLine} is the optional "This chunk: ..."
	 * line; {@code kindCounts} is set in compact mode (count per mob type, in {@link MobKind} order).
	 */
	record Layout(int x, int y, int width, int height, List<MobScanner.Group> rows, int total, int hiddenTypes,
			@Nullable Component chunkLine, int @Nullable [] kindCounts) {
		Layout at(int newX, int newY) {
			return new Layout(newX, newY, width, height, rows, total, hiddenTypes, chunkLine, kindCounts);
		}
	}

	/** Size of the coloured square before each count in compact mode. */
	private static final int CHIP = 7;

	static int rowHeight(Font font) {
		return Math.max(MobCounterConfig.get().showHeads ? ICON : 0, font.lineHeight) + ROW_GAP;
	}

	/** Works out the box size and position for the current settings and screen size. */
	static Layout layout(Font font, int screenW, int screenH, List<MobScanner.Group> groups, int total) {
		MobCounterConfig cfg = MobCounterConfig.get();
		Component chunkLine = cfg.showChunkCount
				? Component.translatable("mobcounter.hud.chunk", MobScanner.chunkMobs(), MobScanner.chunkEntities()) : null;
		if (cfg.compact) return compactLayout(font, screenW, screenH, groups, total, chunkLine);

		int rowH = rowHeight(font);
		int titleH = font.lineHeight + ROW_GAP + 1;
		if (chunkLine != null) titleH += font.lineHeight + ROW_GAP;

		int maxRows = Math.max(1, (screenH - 2 * PADDING - titleH) / rowH);
		List<MobScanner.Group> rows = groups;
		int hidden = 0;
		if (groups.size() > maxRows) {
			// One line is kept for "+N more types" (with room for a single line only, that is all that shows).
			rows = groups.subList(0, Math.max(0, maxRows - 1));
			hidden = groups.size() - rows.size();
		}

		int countW = 0, nameW = 0;
		for (MobScanner.Group g : rows) {
			countW = Math.max(countW, font.width(countText(g.count())));
			if (cfg.showNames) nameW = Math.max(nameW, font.width(g.name()));
		}
		int rowW = (cfg.showHeads ? ICON + 4 : 0) + countW + (cfg.showNames ? 6 + nameW : 0);
		int width = Math.max(font.width(title(total)), rowW);
		if (chunkLine != null) width = Math.max(width, font.width(chunkLine));
		if (hidden > 0) width = Math.max(width, font.width(more(hidden)));
		if (rows.isEmpty()) width = Math.max(width, font.width(none()));
		width += 2 * PADDING;

		int lines = rows.isEmpty() ? 1 : rows.size() + (hidden > 0 ? 1 : 0);
		int height = 2 * PADDING + titleH + lines * rowH - ROW_GAP;

		int x = Math.round(cfg.hudX * Math.max(0, screenW - width));
		int y = Math.round(cfg.hudY * Math.max(0, screenH - height));
		return new Layout(x, y, width, height, rows, total, hidden, chunkLine, null);
	}

	/** Compact mode: "Mobs 26  ■12 ■8 ■3" on one line (plus the chunk line if it is on). */
	private static Layout compactLayout(Font font, int screenW, int screenH, List<MobScanner.Group> groups, int total,
			@Nullable Component chunkLine) {
		int[] counts = new int[MobKind.values().length];
		for (MobScanner.Group g : groups) counts[g.kind().ordinal()] += g.count();
		int width = font.width(compactTitle(total));
		for (int c : counts) {
			if (c > 0) width += 6 + CHIP + 2 + font.width(String.valueOf(c));
		}
		int height = font.lineHeight;
		if (chunkLine != null) {
			width = Math.max(width, font.width(chunkLine));
			height += ROW_GAP + font.lineHeight;
		}
		width += 2 * PADDING;
		height += 2 * PADDING;
		MobCounterConfig cfg = MobCounterConfig.get();
		int x = Math.round(cfg.hudX * Math.max(0, screenW - width));
		int y = Math.round(cfg.hudY * Math.max(0, screenH - height));
		return new Layout(x, y, width, height, groups, total, 0, chunkLine, counts);
	}

	private static Component compactTitle(int total) {
		return Component.translatable("mobcounter.hud.compact", total);
	}

	static void draw(GuiGraphicsExtractor graphics, Font font, Layout l, float partialTick) {
		MobCounterConfig cfg = MobCounterConfig.get();
		if (cfg.showBackground) {
			graphics.fill(l.x(), l.y(), l.x() + l.width(), l.y() + l.height(), BACKGROUND);
		}

		int tx = l.x() + PADDING;
		int ty = l.y() + PADDING;
		if (l.kindCounts() != null) {
			drawCompact(graphics, font, l, tx, ty);
			return;
		}
		graphics.text(font, title(l.total()), tx, ty, cfg.titleColor(), true);
		ty += font.lineHeight + ROW_GAP + 1;
		if (l.chunkLine() != null) {
			graphics.text(font, l.chunkLine(), tx, ty, GRAY, true);
			ty += font.lineHeight + ROW_GAP;
		}

		int rowH = rowHeight(font);
		if (l.rows().isEmpty()) {
			graphics.text(font, l.hiddenTypes() > 0 ? more(l.hiddenTypes()) : none(), tx, ty, GRAY, true);
			return;
		}

		int countW = 0;
		for (MobScanner.Group g : l.rows()) countW = Math.max(countW, font.width(countText(g.count())));

		for (MobScanner.Group g : l.rows()) {
			int cx = tx;
			int textY = ty + (rowH - ROW_GAP - font.lineHeight) / 2 + 1;
			int color = g.sample() != null ? MobEsp.colorOf(g.sample()) : cfg.color(g.kind());
			if (cfg.showHeads) {
				drawIcon(graphics, g, cx, ty, color, partialTick);
				cx += ICON + 4;
			}
			String count = countText(g.count());
			// Right-align the counts so the names line up.
			graphics.text(font, count, cx + countW - font.width(count), textY, cfg.showNames ? WHITE : color, true);
			cx += countW + 6;
			if (cfg.showNames) {
				graphics.text(font, g.name(), cx, textY, color, true);
			}
			ty += rowH;
		}
		if (l.hiddenTypes() > 0) {
			graphics.text(font, more(l.hiddenTypes()), tx, ty + (rowH - ROW_GAP - font.lineHeight) / 2 + 1, GRAY, true);
		}
	}

	/**
	 * The icon for one row: the mob's head for vanilla mobs; the spawn egg for modded or invisible
	 * mobs (drawing a modded mob outside the world could crash, and an invisible one would be blank);
	 * a colour square if there is neither (e.g. the preview on the title screen).
	 */
	static void drawIcon(GuiGraphicsExtractor graphics, MobScanner.Group g, int x, int y, int color, float partialTick) {
		// A light slot behind the icon, so dark heads (Enderman, Wither Skeleton) stay visible.
		graphics.fill(x, y, x + ICON, y + ICON, 0x30FFFFFF);
		Mob sample = g.sample();
		if (sample != null && !sample.isInvisible() && hasHead(g.type())) {
			drawHead(graphics, sample, x, y, ICON, partialTick);
			return;
		}
		Optional<ItemStack> egg = Ui.spawnEgg(g.type());
		if (egg != null && egg.isPresent()) {
			graphics.pose().pushMatrix();
			graphics.pose().translate(x - 1, y - 1);
			graphics.pose().scale((ICON + 2) / 16.0f);
			graphics.item(egg.get(), 0, 0);
			graphics.pose().popMatrix();
		} else {
			graphics.fill(x + 2, y + 2, x + ICON - 2, y + ICON - 2, color);
		}
	}

	/**
	 * Hand-tuned framing for mobs whose head doesn't look right with the automatic zoom (checked one by one with
	 * the head gallery game test). {@code zoom} > 1 zooms in, {@code dy} moves the view up (in blocks, at full
	 * size), {@code headYaw} turns the head to show its side. {@code icon}: draw this item instead (a mob that
	 * can't look good as a head: fish seen from the front are a thin line, a phantom is a flat wing...).
	 */
	private record HeadTweak(float zoom, float dy, float headYaw, @Nullable Item icon) {
		static HeadTweak zoom(float zoom, float dy) {
			return new HeadTweak(zoom, dy, 0, null);
		}
	}

	/** Marker for "use the spawn egg". */
	private static final Item EGG = Items.EGG;

	private static final Map<String, HeadTweak> TWEAKS = Map.ofEntries(
			Map.entry("iron_golem", HeadTweak.zoom(1.7f, 0.05f)),
			Map.entry("cat", HeadTweak.zoom(1.8f, 0.08f)),
			Map.entry("parrot", new HeadTweak(1.6f, 0.05f, 45f, null)),
			Map.entry("pufferfish", HeadTweak.zoom(1.6f, 0f)),
			Map.entry("rabbit", HeadTweak.zoom(1.3f, 0.02f)),
			Map.entry("strider", HeadTweak.zoom(0.55f, -0.35f)),
			Map.entry("ravager", HeadTweak.zoom(1.0f, -0.75f)),
			Map.entry("horse", new HeadTweak(1.15f, 0f, 40f, null)),
			Map.entry("donkey", new HeadTweak(1.15f, 0f, 40f, null)),
			Map.entry("mule", new HeadTweak(1.15f, 0f, 40f, null)),
			Map.entry("skeleton_horse", new HeadTweak(1.15f, 0f, 40f, null)),
			Map.entry("zombie_horse", new HeadTweak(1.15f, 0f, 40f, null)),
			Map.entry("ender_dragon", new HeadTweak(1, 0, 0, Items.DRAGON_HEAD)),
			Map.entry("cod", new HeadTweak(1, 0, 0, EGG)),
			Map.entry("salmon", new HeadTweak(1, 0, 0, EGG)),
			Map.entry("tropical_fish", new HeadTweak(1, 0, 0, EGG)),
			Map.entry("tadpole", new HeadTweak(1, 0, 0, EGG)),
			Map.entry("dolphin", new HeadTweak(1, 0, 0, EGG)),
			Map.entry("phantom", new HeadTweak(1, 0, 0, EGG)),
			Map.entry("endermite", new HeadTweak(1, 0, 0, EGG)),
			// Babies have big heads for their size: the automatic zoom goes too close for these.
			Map.entry("baby:llama", HeadTweak.zoom(0.6f, 0.1f)),
			Map.entry("baby:trader_llama", HeadTweak.zoom(0.6f, 0.1f)),
			Map.entry("baby:camel", HeadTweak.zoom(0.9f, 0.1f)),
			Map.entry("baby:horse", new HeadTweak(0.8f, 0.05f, 40f, null)),
			Map.entry("baby:donkey", new HeadTweak(0.65f, 0.1f, 25f, null)),
			Map.entry("baby:mule", new HeadTweak(0.65f, 0.1f, 25f, null)),
			Map.entry("baby:skeleton_horse", new HeadTweak(0.8f, 0.05f, 40f, null)),
			Map.entry("baby:zombie_horse", new HeadTweak(0.7f, 0.1f, 30f, null)),
			Map.entry("baby:turtle", new HeadTweak(1, 0, 0, EGG)),
			Map.entry("baby:strider", HeadTweak.zoom(0.9f, -0.35f)),
			Map.entry("baby:cat", HeadTweak.zoom(1.4f, 0.1f)));

	/** True for mobs that are drawn by their head: the game's own, and those of Living Seasons without a spawn egg. */
	static boolean hasHead(EntityType<?> type) {
		Identifier id = EntityType.getKey(type);
		return "minecraft".equals(id.getNamespace()) || LivingSeasons.drawsHead(id);
	}

	private static @Nullable HeadTweak tweak(Mob mob) {
		Identifier id = EntityType.getKey(mob.getType());
		if (!"minecraft".equals(id.getNamespace())) return null;
		HeadTweak baby = mob.isBaby() ? TWEAKS.get("baby:" + id.getPath()) : null;
		return baby != null ? baby : TWEAKS.get(id.getPath());
	}

	/** Draws an item (spawn egg, dragon head) filling a square of {@code size}. */
	private static boolean drawItemIcon(GuiGraphicsExtractor graphics, ItemStack stack, int x, int y, int size) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x - 1, y - 1);
		graphics.pose().scale((size + 2) / 16.0f);
		graphics.item(stack, 0, 0);
		graphics.pose().popMatrix();
		return true;
	}

	/** A head's prepared model, reused for a while instead of being rebuilt every frame. */
	private record CachedHead(EntityRenderState state, long madeAt) {}

	/**
	 * Prepared head models per mob. Rebuilding a mob's model state every frame for every row is wasted work,
	 * and model/animation mods (EMF/ETF and the like) can react badly to a mob being "rendered" extra times,
	 * so each head is rebuilt at most a few times per second. Weak keys: a mob that is gone is forgotten.
	 */
	private static final Map<Mob, CachedHead> HEADS = new java.util.WeakHashMap<>();
	private static final long HEAD_REFRESH_NANOS = 250_000_000L;

	private static EntityRenderState headState(Mob mob, float partialTick) {
		long now = System.nanoTime();
		CachedHead cached = HEADS.get(mob);
		if (cached != null && now - cached.madeAt() < HEAD_REFRESH_NANOS) return cached.state();
		EntityRenderState state = makeHeadState(mob, partialTick);
		HEADS.put(mob, new CachedHead(state, now));
		return state;
	}

	private static EntityRenderState makeHeadState(Mob mob, float partialTick) {
		HeadTweak tweak = tweak(mob);
		Minecraft client = Minecraft.getInstance();
		@SuppressWarnings("unchecked")
		EntityRenderer<? super Mob, ?> renderer = (EntityRenderer<? super Mob, ?>) client.getEntityRenderDispatcher().getRenderer(mob);
		EntityRenderState state = renderer.createRenderState(mob, partialTick);
		state.shadowPieces.clear();
		state.outlineColor = 0;
		state.nameTag = null;

		float modelScale = 1.0f;
		if (state instanceof LivingEntityRenderState living) {
			modelScale = living.scale;
			living.bodyRot = 180.0f + (LivingSeasons.headFrame(mob) != null ? LivingSeasons.DRAGON_YAW : 0.0f);
			living.yRot = tweak != null ? tweak.headYaw() : 0.0f;
			living.xRot = 0.0f;
			living.scale = 1.0f;
			// A still pose: no swinging legs, no red hurt flash, not falling over, not upside down.
			living.walkAnimationSpeed = 0.0f;
			living.walkAnimationPos = 0.0f;
			living.deathTime = 0.0f;
			living.hasRedOverlay = false;
			living.isUpsideDown = false;
			living.boundingBoxWidth /= modelScale;
			living.boundingBoxHeight /= modelScale;
			living.eyeHeight /= modelScale;
		}

		return state;
	}

	/**
	 * Draws a mob zoomed in on its head, facing the viewer. Uses the same picture-in-picture
	 * entity renderer as the player model in the inventory, clipped to a small square.
	 */
	static void drawHead(GuiGraphicsExtractor graphics, Mob mob, int x, int y, int size, float partialTick) {
		HeadTweak tweak = tweak(mob);
		if (tweak != null && tweak.icon() != null) {
			Optional<ItemStack> egg = tweak.icon() == EGG ? Ui.spawnEgg(mob.getType()) : Optional.of(new ItemStack(tweak.icon()));
			if (egg != null && egg.isPresent()) {
				drawItemIcon(graphics, egg.get(), x, y, size);
				return;
			}
		}
		try {
			EntityRenderState state = headState(mob, partialTick);

			// Rough size of the head in blocks, used to zoom so the head fills the square.
			float headSize = Math.max(0.4f, Math.max(
					2.0f * (state.boundingBoxHeight - state.eyeHeight),
					Math.min(state.boundingBoxWidth, 1.2f) * 0.85f));
			float dy = 0;
			if (tweak != null) {
				headSize /= tweak.zoom();
				// Babies are drawn smaller, so the offset shrinks with them.
				dy = tweak.dy() * (state.boundingBoxHeight / Math.max(0.01f, mob.getType().getDimensions().height()));
			}
			LivingSeasons.HeadFrame dragon = LivingSeasons.headFrame(mob);
			if (dragon != null) headSize = dragon.size();
			float pixelsPerBlock = size / headSize;

			Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI);
			Vector3f translation = dragon != null ? new Vector3f(dragon.left(), dragon.up(), 0.0f)
					: new Vector3f(0.0f, state.eyeHeight + dy, 0.0f);
			graphics.entity(state, pixelsPerBlock, translation, rotation, new Quaternionf(), x, y, x + size, y + size);
		} catch (RuntimeException e) {
			// Some modded mobs may not render outside the world; fall back to the spawn egg or a plain square.
			if (!headWarned) {
				headWarned = true;
				MobCounterClient.LOGGER.warn("Couldn't draw the head of {}", mob.getType(), e);
			}
			Optional<ItemStack> egg = Ui.spawnEgg(mob.getType());
			if (egg != null && egg.isPresent()) drawItemIcon(graphics, egg.get(), x, y, size);
			else graphics.fill(x + 2, y + 2, x + size - 2, y + size - 2, MobCounterConfig.get().color(MobKind.of(mob.getType())));
		}
	}

	private static void drawCompact(GuiGraphicsExtractor graphics, Font font, Layout l, int x, int y) {
		MobCounterConfig cfg = MobCounterConfig.get();
		Component title = compactTitle(l.total());
		graphics.text(font, title, x, y, cfg.titleColor(), true);
		x += font.width(title);
		MobKind[] kinds = MobKind.values();
		for (int i = 0; i < kinds.length; i++) {
			int c = l.kindCounts()[i];
			if (c == 0) continue;
			x += 6;
			int color = cfg.color(kinds[i]);
			graphics.fill(x, y, x + CHIP, y + CHIP, color);
			x += CHIP + 2;
			graphics.text(font, String.valueOf(c), x, y, color, true);
			x += font.width(String.valueOf(c));
		}
		if (l.chunkLine() != null) {
			graphics.text(font, l.chunkLine(), l.x() + PADDING, y + font.lineHeight + ROW_GAP, GRAY, true);
		}
	}

	private static String countText(int count) {
		return count + "×"; // "5×"
	}

	private static Component title(int total) {
		return Component.translatable("mobcounter.hud.title", total, MobCounterConfig.get().range);
	}

	private static Component none() {
		return Component.translatable("mobcounter.hud.none");
	}

	private static Component more(int hidden) {
		return Component.translatable("mobcounter.hud.more", hidden);
	}
}
