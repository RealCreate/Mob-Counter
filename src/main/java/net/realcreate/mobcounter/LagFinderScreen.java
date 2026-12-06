package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Lag finder: the chunks with the most entities among the ones your game has loaded, with a "Mark" button
 * that draws a box and a tracer line to the chunk, and buttons to refresh and export.
 */
public class LagFinderScreen extends Screen {
	private static final int ROW_H = 22;
	private static final int MAX_W = 420;

	private final @Nullable Screen parent;
	private List<LagFinder.ChunkReport> reports = List.of();
	private int total;
	private int left, panelW, listTop, rowsShown;

	public LagFinderScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.lag.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		reports = LagFinder.scan(this.minecraft);
		total = reports.stream().mapToInt(LagFinder.ChunkReport::entities).sum();
		panelW = Math.min(MAX_W, this.width - 16);
		left = this.width / 2 - panelW / 2;
		listTop = 40;
		int bottom = this.height - 26;
		rowsShown = Math.max(0, Math.min(reports.size(), (bottom - 4 - listTop) / ROW_H));

		for (int i = 0; i < rowsShown; i++) {
			LagFinder.ChunkReport r = reports.get(i);
			addRenderableWidget(Button.builder(Component.translatable("mobcounter.lag.mark"), b -> {
						LagFinder.mark(this.minecraft, r);
						this.onClose();
					})
					.tooltip(Tooltip.create(Component.translatable("mobcounter.lag.mark.tip")))
					.bounds(left + panelW - 44, listTop + i * ROW_H, 44, 18).build());
		}

		int bw = Math.min(100, (panelW - 12) / 4);
		int bx = this.width / 2 - (4 * bw + 12) / 2;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.lag.refresh"), b -> rebuildWidgets())
				.bounds(bx, bottom, bw, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.lag.export"), b -> {
					Exporter.export(this.minecraft);
					b.setMessage(Component.translatable("mobcounter.features.export.done"));
				}).tooltip(Tooltip.create(Component.translatable("mobcounter.features.export.tip")))
				.bounds(bx + bw + 4, bottom, bw, 20).build());
		Button clear = addRenderableWidget(Button.builder(Component.translatable("mobcounter.lag.clear"), b -> {
					Marker.clear();
					b.active = false;
				}).bounds(bx + 2 * (bw + 4), bottom, bw, 20).build());
		clear.active = Marker.get() != null;
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(bx + 3 * (bw + 4), bottom, bw, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, this.title, this.width / 2, 8, Ui.WHITE);
		graphics.centeredText(this.font, Component.translatable("mobcounter.lag.summary", total, reports.size()),
				this.width / 2, 22, Ui.GRAY);
		if (reports.isEmpty()) {
			graphics.centeredText(this.font, Component.translatable("mobcounter.lag.none"), this.width / 2, listTop + 6, Ui.GRAY);
			return;
		}
		double px = this.minecraft.player != null ? this.minecraft.player.getX() : 0;
		double pz = this.minecraft.player != null ? this.minecraft.player.getZ() : 0;
		int textRight = left + panelW - 50;
		for (int i = 0; i < rowsShown; i++) {
			LagFinder.ChunkReport r = reports.get(i);
			int y = listTop + i * ROW_H;
			if (i % 2 == 0) graphics.fill(left - 2, y - 2, left + panelW + 2, y + ROW_H - 2, 0x30FFFFFF);
			int color = r.entities() >= 100 ? 0xFFFF5555 : r.entities() >= 40 ? 0xFFFFAA00 : 0xFFFFFFFF;
			String count = String.valueOf(r.entities());
			graphics.text(this.font, count, left + 24 - this.font.width(count), y + 1, color, true);
			long distance = Math.round(Math.hypot(r.avgX() - px, r.avgZ() - pz));
			Component where = Component.translatable("mobcounter.lag.where", (int) r.avgX(), (int) r.avgY(), (int) r.avgZ(), distance);
			int room = textRight - (left + 30);
			String whereText = where.getString();
			if (this.font.width(whereText) > room) whereText = this.font.plainSubstrByWidth(whereText, room - this.font.width("...")) + "...";
			graphics.text(this.font, whereText, left + 30, y + 1, Ui.WHITE, true);
			Component types = r.topTypesText(3);
			String typesText = types.getString();
			if (this.font.width(typesText) > room) typesText = this.font.plainSubstrByWidth(typesText, room - this.font.width("...")) + "...";
			graphics.text(this.font, typesText, left + 30, y + 10, Ui.GRAY, false);
		}
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}
}
