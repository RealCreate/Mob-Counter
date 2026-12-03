package net.realcreate.mobcounter;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Draws the mob list in the top-left corner of the screen. */
final class MobListHud {
	private static final int MARGIN = 4;
	private static final int PADDING = 3;
	private static final int BACKGROUND = 0x90000000;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFAAAAAA;
	private static final int GOLD = 0xFFFFAA00;

	private MobListHud() {}

	/** A row is drawn as up to four columns: name, kind, distance/count. */
	private record Row(Component name, int nameColor, Component kind, int kindColor, String right) {}

	static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		if (!MobCounterClient.enabled) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.gui.hud.isHidden()) {
			return;
		}
		Font font = client.font;

		List<Row> rows = new ArrayList<>();
		int total = MobScanner.entries().size();
		if (MobCounterClient.grouped) {
			for (MobScanner.Group g : MobScanner.groups()) {
				rows.add(new Row(g.typeName(), WHITE,
						Component.translatable(g.kind().key), g.kind().color,
						"x" + g.count() + "  " + g.nearest() + "m"));
			}
		} else {
			for (MobScanner.Entry e : MobScanner.entries()) {
				Component name = e.customName() == null
						? e.typeName()
						: Component.empty().append(e.typeName()).append(" \"").append(e.customName()).append("\"");
				rows.add(new Row(name, WHITE,
						Component.translatable(e.kind().key), e.kind().color,
						e.distance() + "m"));
			}
		}

		Component title = Component.translatable("mobcounter.hud.title", total, MobCounterClient.range());
		int lineH = font.lineHeight + 1;

		// Only show as many rows as fit on screen.
		int maxRows = Math.max(1, (graphics.guiHeight() - 2 * MARGIN - 2 * PADDING) / lineH - 2);
		int hidden = 0;
		if (rows.size() > maxRows) {
			hidden = rows.size() - (maxRows - 1);
			rows = rows.subList(0, maxRows - 1);
		}

		// Column widths.
		int nameW = 0, kindW = 0, rightW = 0;
		for (Row r : rows) {
			nameW = Math.max(nameW, font.width(r.name()));
			kindW = Math.max(kindW, font.width(r.kind()));
			rightW = Math.max(rightW, font.width(r.right()));
		}
		int gap = 8;
		int width = Math.max(font.width(title), nameW + gap + kindW + gap + rightW);
		Component more = hidden > 0 ? Component.translatable("mobcounter.hud.more", hidden) : null;
		Component empty = rows.isEmpty() ? Component.translatable("mobcounter.hud.none") : null;
		if (more != null) width = Math.max(width, font.width(more));
		if (empty != null) width = Math.max(width, font.width(empty));

		int lines = 1 + rows.size() + (more != null ? 1 : 0) + (empty != null ? 1 : 0);
		int x = MARGIN, y = MARGIN;
		graphics.fill(x, y, x + width + 2 * PADDING, y + lines * lineH + 2 * PADDING - 1, BACKGROUND);

		int tx = x + PADDING;
		int ty = y + PADDING;
		graphics.text(font, title, tx, ty, GOLD, true);
		ty += lineH;

		if (empty != null) {
			graphics.text(font, empty, tx, ty, GRAY, true);
		}
		for (Row r : rows) {
			graphics.text(font, r.name(), tx, ty, r.nameColor(), true);
			graphics.text(font, r.kind(), tx + nameW + gap, ty, r.kindColor(), true);
			int rx = tx + width - font.width(r.right());
			graphics.text(font, r.right(), rx, ty, GRAY, true);
			ty += lineH;
		}
		if (more != null) {
			graphics.text(font, more, tx, ty, GRAY, true);
		}
	}
}
