package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Lets the player drag the mob counter box and the info panel anywhere on screen. Click one to select it;
 * arrow keys nudge the selected one by one pixel.
 */
public class HudPositionScreen extends Screen {
	private static final int OUTLINE = 0xFFFFFF55;
	private static final int OUTLINE_OTHER = 0x80FFFFFF;

	private final @Nullable Screen parent;
	private final List<MobScanner.Group> previewGroups = new ArrayList<>();
	private boolean dragging;
	/** True when the info panel is selected (dragged / nudged), false for the counter. */
	private boolean infoSelected;
	/** Where the sample info panel was drawn last frame: {x, y, width, height}. */
	private int[] infoRect = {0, 0, 0, 0};
	private double grabX, grabY;
	private MobListHud.Layout layout;
	private Button resetButton;
	private Button doneButton;

	public HudPositionScreen(@Nullable Screen parent) {
		this(parent, false);
	}

	/** {@code info}: start with the info panel selected. */
	public HudPositionScreen(@Nullable Screen parent, boolean info) {
		super(Component.translatable("mobcounter.position.title"));
		this.parent = parent;
		this.infoSelected = info;
	}

	@Override
	protected void init() {
		previewGroups.clear();
		previewGroups.addAll(Ui.previewGroups());

		resetButton = addRenderableWidget(Button.builder(Component.translatable("mobcounter.position.reset"), b -> {
			MobCounterConfig cfg = MobCounterConfig.get();
			if (infoSelected) {
				cfg.infoX = 0.5f;
				cfg.infoY = 0f;
			} else {
				cfg.hudX = 0;
				cfg.hudY = 0;
			}
			layout = currentLayout();
		}).bounds(this.width / 2 - 154, 0, Ui.BOTTOM_BUTTON_W, 20).build());
		doneButton = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
				.bounds(this.width / 2 + 4, 0, Ui.BOTTOM_BUTTON_W, 20).build());
		placeControls();
	}

	private MobListHud.Layout currentLayout() {
		List<MobScanner.Group> groups = Ui.rowsOrPreview(previewGroups);
		return MobListHud.layout(this.font, this.width, this.height, groups, Ui.total(groups));
	}

	/**
	 * True when the hint and buttons should go at the top: when something is in their way at the bottom and
	 * nothing is at the top (if both are busy, away from the selected box).
	 */
	private boolean boxIsLow() {
		MobListHud.Layout l = layout != null ? layout : currentLayout();
		int[][] boxes = {{l.x(), l.y(), l.width(), l.height()}, infoRect};
		boolean bottomBusy = false, topBusy = false;
		for (int[] b : boxes) {
			if (b[2] <= 0) continue;
			if (overlapsBand(b, this.height - 60, this.height)) bottomBusy = true;
			if (overlapsBand(b, 0, 60)) topBusy = true;
		}
		if (bottomBusy && !topBusy) return true;
		if (!bottomBusy) return false;
		int[] sel = infoSelected ? infoRect : boxes[0];
		return sel[1] + sel[3] / 2 > this.height / 2;
	}

	/** True if the box overlaps the strip between y0 and y1 where the centred hint and buttons go. */
	private boolean overlapsBand(int[] b, int y0, int y1) {
		int cx0 = this.width / 2 - 160, cx1 = this.width / 2 + 160;
		return b[1] < y1 && b[1] + b[3] > y0 && b[0] < cx1 && b[0] + b[2] > cx0;
	}

	/** Puts the buttons on the opposite side of the screen from the box so they never cover it. */
	private void placeControls() {
		int y = boxIsLow() ? 34 : this.height - 28;
		resetButton.setY(y);
		doneButton.setY(y);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		// Keep the game visible (no blur) so the box can be lined up with the rest of the HUD.
		if (this.minecraft.level == null) {
			super.extractBackground(graphics, mouseX, mouseY, partialTick);
		} else {
			graphics.fill(0, 0, this.width, this.height, 0x30000000);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		layout = currentLayout();
		placeControls();
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);

		int hintY = boxIsLow() ? 8 : this.height - 56;
		int hintW = Math.max(this.font.width(Component.translatable("mobcounter.position.hint")),
				this.font.width(Component.translatable("mobcounter.position.hint2"))) + 8;
		graphics.fill(this.width / 2 - hintW / 2, hintY - 3, this.width / 2 + hintW / 2, hintY + 22, 0xA0000000);
		graphics.centeredText(this.font, Component.translatable("mobcounter.position.hint"), this.width / 2, hintY, 0xFFFFFFFF);
		graphics.centeredText(this.font, Component.translatable("mobcounter.position.hint2"), this.width / 2, hintY + 12, 0xFFAAAAAA);

		MobListHud.draw(graphics, this.font, layout, partialTick);
		infoRect = InfoPanel.drawPreview(graphics, this.font, partialTick);
		outline(graphics, layout.x(), layout.y(), layout.width(), layout.height(), infoSelected ? OUTLINE_OTHER : OUTLINE);
		outline(graphics, infoRect[0], infoRect[1], infoRect[2], infoRect[3], infoSelected ? OUTLINE : OUTLINE_OTHER);
	}

	private static void outline(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
		int x0 = x - 1, y0 = y - 1, x1 = x + w + 1, y1 = y + h + 1;
		graphics.fill(x0, y0, x1, y0 + 1, color);
		graphics.fill(x0, y1 - 1, x1, y1, color);
		graphics.fill(x0, y0, x0 + 1, y1, color);
		graphics.fill(x1 - 1, y0, x1, y1, color);
	}

	private static boolean inside(double px, double py, int x, int y, int w, int h) {
		return px >= x && px <= x + w && py >= y && py <= y + h;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		if (!Ui.isLeftClick(event)) {
			return false;
		}
		MobListHud.Layout l = layout != null ? layout : currentLayout();
		// The info panel is drawn on top, so it gets the click first.
		if (inside(event.x(), event.y(), infoRect[0], infoRect[1], infoRect[2], infoRect[3])) {
			infoSelected = true;
			dragging = true;
			grabX = event.x() - infoRect[0];
			grabY = event.y() - infoRect[1];
			return true;
		}
		if (inside(event.x(), event.y(), l.x(), l.y(), l.width(), l.height())) {
			infoSelected = false;
			dragging = true;
			grabX = event.x() - l.x();
			grabY = event.y() - l.y();
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging) {
			moveTo(event.x() - grabX, event.y() - grabY);
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = false;
		return super.mouseReleased(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		MobListHud.Layout l = layout != null ? layout : currentLayout();
		int x = infoSelected ? infoRect[0] : l.x(), y = infoSelected ? infoRect[1] : l.y();
		String name = com.mojang.blaze3d.platform.InputConstants.getKey(event).getName();
		int step = event.hasShiftDown() ? 10 : 1;
		switch (name) {
			case "key.keyboard.left" -> { moveTo(x - step, y); return true; }
			case "key.keyboard.right" -> { moveTo(x + step, y); return true; }
			case "key.keyboard.up" -> { moveTo(x, y - step); return true; }
			case "key.keyboard.down" -> { moveTo(x, y + step); return true; }
			default -> { return super.keyPressed(event); }
		}
	}

	/** Moves the box so its top-left corner is at (x, y), stored as a fraction of the free space. */
	private void moveTo(double x, double y) {
		if (infoSelected) {
			InfoPanel.moveTo(x, y, this.width, this.height, infoRect[2], infoRect[3]);
			return;
		}
		MobListHud.Layout l = layout != null ? layout : currentLayout();
		MobCounterConfig cfg = MobCounterConfig.get();
		int freeW = this.width - l.width();
		int freeH = this.height - l.height();
		cfg.hudX = freeW > 0 ? (float) Math.clamp(x / freeW, 0.0, 1.0) : 0f;
		cfg.hudY = freeH > 0 ? (float) Math.clamp(y / freeH, 0.0, 1.0) : 0f;
		layout = currentLayout();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		MobCounterConfig.save();
		this.minecraft.gui.setScreen(parent);
	}
}
