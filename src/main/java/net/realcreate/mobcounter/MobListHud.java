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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.IdentityHashMap;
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

	private MobListHud() {}

	/** HUD callback. */
	static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		if (!MobCounterConfig.get().enabled || client.player == null || client.gui.hud.isHidden()
				|| client.gui.screen() instanceof HudPositionScreen
				// The F3 screen fills the top corners with text; hide the box instead of drawing over it.
				|| client.getDebugOverlay().showDebugScreen()) {
			return;
		}
		Layout layout = layout(client.font, graphics.guiWidth(), graphics.guiHeight(), MobScanner.groups(), MobScanner.total());
		draw(graphics, client.font, layout, delta.getGameTimeDeltaPartialTick(false));
	}

	/** Everything needed to draw the box at a given place. */
	record Layout(int x, int y, int width, int height, List<MobScanner.Group> rows, int total, int hiddenTypes) {}

	static int rowHeight(Font font) {
		return Math.max(MobCounterConfig.get().showHeads ? ICON : 0, font.lineHeight) + ROW_GAP;
	}

	/** Works out the box size and position for the current settings and screen size. */
	static Layout layout(Font font, int screenW, int screenH, List<MobScanner.Group> groups, int total) {
		MobCounterConfig cfg = MobCounterConfig.get();
		int rowH = rowHeight(font);
		int titleH = font.lineHeight + ROW_GAP + 1;

		int maxRows = Math.max(1, (screenH - 2 * PADDING - titleH) / rowH);
		List<MobScanner.Group> rows = groups;
		int hidden = 0;
		if (groups.size() > maxRows) {
			rows = groups.subList(0, maxRows - 1);
			hidden = groups.size() - rows.size();
		}

		int countW = 0, nameW = 0;
		for (MobScanner.Group g : rows) {
			countW = Math.max(countW, font.width(countText(g.count())));
			if (cfg.showNames) nameW = Math.max(nameW, font.width(g.name()));
		}
		int rowW = (cfg.showHeads ? ICON + 4 : 0) + countW + (cfg.showNames ? 6 + nameW : 0);
		int width = Math.max(font.width(title(total)), rowW);
		if (hidden > 0) width = Math.max(width, font.width(more(hidden)));
		if (rows.isEmpty()) width = Math.max(width, font.width(none()));
		width += 2 * PADDING;

		int lines = rows.isEmpty() ? 1 : rows.size() + (hidden > 0 ? 1 : 0);
		int height = 2 * PADDING + titleH + lines * rowH - ROW_GAP;

		int x = Math.round(cfg.hudX * Math.max(0, screenW - width));
		int y = Math.round(cfg.hudY * Math.max(0, screenH - height));
		return new Layout(x, y, width, height, rows, total, hidden);
	}

	static void draw(GuiGraphicsExtractor graphics, Font font, Layout l, float partialTick) {
		MobCounterConfig cfg = MobCounterConfig.get();
		if (cfg.showBackground) {
			graphics.fill(l.x(), l.y(), l.x() + l.width(), l.y() + l.height(), BACKGROUND);
		}

		int tx = l.x() + PADDING;
		int ty = l.y() + PADDING;
		graphics.text(font, title(l.total()), tx, ty, cfg.titleColor(), true);
		ty += font.lineHeight + ROW_GAP + 1;

		int rowH = rowHeight(font);
		if (l.rows().isEmpty()) {
			graphics.text(font, none(), tx, ty, GRAY, true);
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

	/** Spawn eggs per mob type, for mobs whose head can't be drawn. */
	private static final Map<EntityType<?>, Optional<ItemStack>> EGGS = new IdentityHashMap<>();

	/**
	 * The icon for one row: the mob's head for vanilla mobs; the spawn egg for modded or invisible
	 * mobs (drawing a modded mob outside the world could crash, and an invisible one would be blank);
	 * a colour square if there is neither (e.g. the preview on the title screen).
	 */
	static void drawIcon(GuiGraphicsExtractor graphics, MobScanner.Group g, int x, int y, int color, float partialTick) {
		// A light slot behind the icon, so dark heads (Enderman, Wither Skeleton) stay visible.
		graphics.fill(x, y, x + ICON, y + ICON, 0x30FFFFFF);
		Mob sample = g.sample();
		if (sample != null && !sample.isInvisible() && "minecraft".equals(EntityType.getKey(g.type()).getNamespace())) {
			drawHead(graphics, sample, x, y, ICON, partialTick);
			return;
		}
		Optional<ItemStack> egg = EGGS.computeIfAbsent(g.type(), t -> SpawnEggItem.byId(t).map(ItemStack::new));
		if (egg.isPresent()) {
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
	 * Draws a mob zoomed in on its head, facing the viewer. Uses the same picture-in-picture
	 * entity renderer as the player model in the inventory, clipped to a small square.
	 */
	static void drawHead(GuiGraphicsExtractor graphics, Mob mob, int x, int y, int size, float partialTick) {
		try {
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
				living.bodyRot = 180.0f;
				living.yRot = 0.0f;
				living.xRot = 0.0f;
				living.scale = 1.0f;
				living.boundingBoxWidth /= modelScale;
				living.boundingBoxHeight /= modelScale;
				living.eyeHeight /= modelScale;
			}

			// Rough size of the head in blocks, used to zoom so the head fills the square.
			float headSize = Math.max(0.4f, Math.max(
					2.0f * (state.boundingBoxHeight - state.eyeHeight),
					Math.min(state.boundingBoxWidth, 1.2f) * 0.85f));
			float pixelsPerBlock = size / headSize;

			Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI);
			Vector3f translation = new Vector3f(0.0f, state.eyeHeight, 0.0f);
			graphics.entity(state, pixelsPerBlock, translation, rotation, new Quaternionf(), x, y, x + size, y + size);
		} catch (RuntimeException e) {
			// Some modded mobs may not render outside the world; fall back to a plain square.
			graphics.fill(x + 2, y + 2, x + size - 2, y + size - 2, MobCounterConfig.get().color(MobKind.of(mob.getType().getCategory())));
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
