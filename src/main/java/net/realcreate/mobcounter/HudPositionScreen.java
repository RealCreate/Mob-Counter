package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Lets the player drag the mob counter box anywhere on screen. Arrow keys nudge it by one pixel. */
public class HudPositionScreen extends Screen {
	private static final int OUTLINE = 0xFFFFFF55;

	private final @Nullable Screen parent;
	private final List<MobScanner.Group> previewGroups = new ArrayList<>();
	private boolean dragging;
	private double grabX, grabY;
	private MobListHud.Layout layout;
	private Button resetButton;
	private Button doneButton;

	public HudPositionScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.position.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		previewGroups.clear();
		addPreview(EntityTypes.ZOMBIE, 5);
		addPreview(EntityTypes.SKELETON, 3);
		addPreview(EntityTypes.COW, 2);
		addPreview(EntityTypes.SQUID, 1);

		resetButton = addRenderableWidget(Button.builder(Component.translatable("mobcounter.position.reset"), b -> {
			MobCounterConfig.get().hudX = 0;
			MobCounterConfig.get().hudY = 0;
		}).bounds(this.width / 2 - 154, 0, 150, 20).build());
		doneButton = addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
				.bounds(this.width / 2 + 4, 0, 150, 20).build());
		placeControls();
	}

	/** Sample rows shown when there are no real mobs nearby, so there is something to drag. */
	private void addPreview(EntityType<? extends Mob> type, int count) {
		Mob sample = null;
		if (this.minecraft.level != null) {
			try {
				sample = type.create(this.minecraft.level, EntitySpawnReason.LOAD);
			} catch (RuntimeException ignored) {
			}
		}
		previewGroups.add(new MobScanner.Group(type.getDescription(), MobKind.of(type.getCategory()), count, sample));
	}

	private MobListHud.Layout currentLayout() {
		boolean real = MobCounterConfig.get().enabled && !MobScanner.groups().isEmpty();
		List<MobScanner.Group> groups = real ? MobScanner.groups() : previewGroups;
		int total = real ? MobScanner.total() : previewGroups.stream().mapToInt(MobScanner.Group::count).sum();
		return MobListHud.layout(this.font, this.width, this.height, groups, total);
	}

	/** True when the box is in the lower half, so the buttons and hint go at the top instead. */
	private boolean boxIsLow() {
		MobListHud.Layout l = layout != null ? layout : currentLayout();
		return l.y() + l.height() / 2 > this.height / 2;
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
		int x0 = layout.x() - 1, y0 = layout.y() - 1, x1 = layout.x() + layout.width() + 1, y1 = layout.y() + layout.height() + 1;
		graphics.fill(x0, y0, x1, y0 + 1, OUTLINE);
		graphics.fill(x0, y1 - 1, x1, y1, OUTLINE);
		graphics.fill(x0, y0, x0 + 1, y1, OUTLINE);
		graphics.fill(x1 - 1, y0, x1, y1, OUTLINE);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) {
			return true;
		}
		MobListHud.Layout l = layout != null ? layout : currentLayout();
		if (event.x() >= l.x() && event.x() <= l.x() + l.width() && event.y() >= l.y() && event.y() <= l.y() + l.height()) {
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
		String name = com.mojang.blaze3d.platform.InputConstants.getKey(event).getName();
		int step = event.hasShiftDown() ? 10 : 1;
		switch (name) {
			case "key.keyboard.left" -> { moveTo(l.x() - step, l.y()); return true; }
			case "key.keyboard.right" -> { moveTo(l.x() + step, l.y()); return true; }
			case "key.keyboard.up" -> { moveTo(l.x(), l.y() - step); return true; }
			case "key.keyboard.down" -> { moveTo(l.x(), l.y() + step); return true; }
			default -> { return super.keyPressed(event); }
		}
	}

	/** Moves the box so its top-left corner is at (x, y), stored as a fraction of the free space. */
	private void moveTo(double x, double y) {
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
