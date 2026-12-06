package net.realcreate.mobcounter;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Chest tracker: type to search the remembered containers for an item, click a result to highlight where it
 * is (boxes, a tracer line, Xaero waypoints). With an empty search box it lists the nearest containers.
 */
public class ChestSearchScreen extends Screen {
	private static final int ROW_H = 20;
	private static final int MAX_W = 440;
	private static String lastQuery = "";

	private final @Nullable Screen parent;
	private final KeyBinder keys = new KeyBinder();
	private EditBox search;
	private int left, panelW, listTop, listBottom, scroll;
	private List<ChestTracker.ItemHit> hits = List.of();
	private List<ChestTracker.Record> nearest = List.of();
	private int remembered;

	public ChestSearchScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.chests.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		keys.clear();
		MobCounterConfig cfg = MobCounterConfig.get();
		panelW = Math.min(MAX_W, this.width - 16);
		left = this.width / 2 - panelW / 2;

		search = new EditBox(this.font, left, 30, panelW - 64, 18, Component.translatable("mobcounter.chests.search"));
		search.setHint(Component.translatable("mobcounter.chests.search_hint"));
		search.setMaxLength(50);
		search.setValue(lastQuery);
		search.setResponder(v -> {
			lastQuery = v;
			scroll = 0;
			refresh();
		});
		addRenderableWidget(search);
		Button clear = addRenderableWidget(Button.builder(Component.translatable("mobcounter.chests.clear"), b -> {
					ChestHighlights.clear();
					b.active = false;
				}).tooltip(Tooltip.create(Component.translatable("mobcounter.chests.clear.tip")))
				.bounds(left + panelW - 60, 29, 60, 20).build());
		clear.active = !ChestHighlights.entries().isEmpty();

		int bh = 20;
		int row2 = this.height - bh - 4;
		int row1 = row2 - bh - 4;
		listTop = 64;
		listBottom = row1 - 6;
		int bw = (panelW - 8) / 3;
		addRenderableWidget(CycleButton.onOffBuilder(cfg.chestTracker)
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.chests.tracking.tip")))
				.create(left, row1, bw, bh, Component.translatable("mobcounter.chests.tracking"), (b, v) -> {
					cfg.chestTracker = v;
					MobCounterConfig.save();
				}));
		addRenderableWidget(CycleButton.<Integer>builder(s -> Component.translatable("mobcounter.chests.seconds", s), cfg.chestHighlightSeconds)
				.withValues(Arrays.stream(MobCounterConfig.HIGHLIGHT_SECONDS).boxed().toArray(Integer[]::new))
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.chests.highlight.tip")))
				.create(left + bw + 4, row1, bw, bh, Component.translatable("mobcounter.chests.highlight"), (b, v) -> {
					cfg.chestHighlightSeconds = v;
					MobCounterConfig.save();
				}));
		CycleButton<Integer> xaero = addRenderableWidget(CycleButton.<Integer>builder(
						v -> Component.translatable("mobcounter.chests.xaero." + v), cfg.chestXaero)
				.withValues(MobCounterConfig.XAERO_OFF, MobCounterConfig.XAERO_FOUND, MobCounterConfig.XAERO_ALL)
				.withTooltip(v -> Tooltip.create(Component.translatable(XaeroBridge.PRESENT
						? "mobcounter.chests.xaero.tip" : "mobcounter.chests.xaero.missing")))
				.create(left + 2 * (bw + 4), row1, panelW - 2 * (bw + 4), bh, Component.translatable("mobcounter.chests.xaero"), (b, v) -> {
					cfg.chestXaero = v;
					MobCounterConfig.save();
					XaeroBridge.showFound(ChestHighlights.entries());
				}));
		xaero.active = XaeroBridge.PRESENT;

		addRenderableWidget(keys.button(left, row2, bw, bh, MobCounterClient.chestKey, "mobcounter.chests.key"));
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.chests.forget"), b -> confirmForget())
				.tooltip(Tooltip.create(Component.translatable("mobcounter.chests.forget.tip")))
				.bounds(left + bw + 4, row2, bw, bh).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(left + 2 * (bw + 4), row2, panelW - 2 * (bw + 4), bh).build());
		keys.refresh();

		setInitialFocus(search);
		refresh();
	}

	private void refresh() {
		if (this.minecraft.level == null || this.minecraft.player == null) {
			hits = List.of();
			nearest = List.of();
			return;
		}
		var records = ChestTracker.records(this.minecraft.level);
		remembered = records.size();
		hits = ChestTracker.search(this.minecraft, search.getValue());
		Vec3 me = this.minecraft.player.position();
		nearest = new ArrayList<>(records);
		nearest.sort(Comparator.comparingDouble(r -> r.center().distanceToSqr(me)));
	}

	private boolean searching() {
		return !search.getValue().isBlank();
	}

	private int rowCount() {
		return searching() ? hits.size() : nearest.size();
	}

	private int visibleRows() {
		return Math.max(0, (listBottom - listTop) / ROW_H);
	}

	/** Highlights the containers for a row and closes the screen so you can go there. */
	private void pick(int index) {
		List<ChestHighlights.Entry> entries = new ArrayList<>();
		if (searching()) {
			ChestTracker.ItemHit hit = hits.get(index);
			String name = hit.item().getHoverName().getString();
			for (ChestTracker.Record r : hit.chests()) {
				int n = r.count(hit.item());
				entries.add(new ChestHighlights.Entry(r, (n > 0 ? n + "× " : "") + name));
			}
		} else {
			ChestTracker.Record r = nearest.get(index);
			entries.add(new ChestHighlights.Entry(r, r.title().isEmpty() ? "Container" : r.title()));
		}
		ChestHighlights.show(this.minecraft, entries);
		this.minecraft.gui.setScreen(null);
	}

	/** Search and pick the first result (used by the game test, like typing and pressing Enter). */
	void searchAndPick(String query) {
		search.setValue(query);
		if (rowCount() > 0) pick(0);
	}

	private void confirmForget() {
		this.minecraft.gui.setScreen(new ConfirmScreen(yes -> {
			if (yes) ChestTracker.forgetAll();
			this.minecraft.gui.setScreen(this);
		}, Component.translatable("mobcounter.chests.forget.title"), Component.translatable("mobcounter.chests.forget.message")));
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (keys.keyPressed(event)) return true;
		if (event.isConfirmation() && search.isFocused() && rowCount() > 0) {
			pick(0);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (keys.mouseClicked(event)) return true;
		int row = rowAt(event.x(), event.y());
		if (row >= 0 && event.button() == 0) {
			pick(row);
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int max = Math.max(0, rowCount() - visibleRows());
		scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, max);
		return true;
	}

	private int rowAt(double x, double y) {
		if (x < left || x > left + panelW || y < listTop || y >= listTop + visibleRows() * ROW_H) return -1;
		int i = scroll + (int) ((y - listTop) / ROW_H);
		return i < rowCount() ? i : -1;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, keys.isListening() ? Component.translatable("mobcounter.settings.key_listening") : this.title,
				this.width / 2, 6, keys.isListening() ? 0xFFFFFF55 : Ui.WHITE);
		Component sub = !MobCounterConfig.get().chestTracker
				? Component.translatable("mobcounter.chests.off").withStyle(ChatFormatting.RED)
				: Component.translatable("mobcounter.chests.summary", remembered);
		graphics.centeredText(this.font, sub, this.width / 2, 18, Ui.GRAY);

		if (rowCount() == 0) {
			Component empty = Component.translatable(searching() ? "mobcounter.chests.no_match"
					: remembered == 0 ? "mobcounter.chests.none" : "mobcounter.chests.none_here");
			int y = listTop + 8;
			for (var line : this.font.split(empty, panelW - 20)) {
				graphics.centeredText(this.font, line, this.width / 2, y, Ui.GRAY);
				y += this.font.lineHeight + 2;
			}
			return;
		}
		if (!searching()) graphics.text(this.font, Component.translatable("mobcounter.chests.nearest"), left, listTop - 11, Ui.HEADER, true);

		Vec3 me = this.minecraft.player != null ? this.minecraft.player.position() : Vec3.ZERO;
		int hovered = rowAt(mouseX, mouseY);
		int end = Math.min(rowCount(), scroll + visibleRows());
		for (int i = scroll; i < end; i++) {
			int y = listTop + (i - scroll) * ROW_H;
			if (i == hovered) graphics.fill(left - 2, y, left + panelW + 2, y + ROW_H - 1, 0x40FFFFFF);
			else if (i % 2 == 0) graphics.fill(left - 2, y, left + panelW + 2, y + ROW_H - 1, 0x20FFFFFF);
			if (searching()) drawHit(graphics, hits.get(i), y, me);
			else drawRecord(graphics, nearest.get(i), y, me);
		}
		if (rowCount() > visibleRows()) {
			graphics.text(this.font, Component.translatable("mobcounter.chests.more", rowCount() - end + scroll),
					left, listTop + visibleRows() * ROW_H + 1, Ui.GRAY, false);
		}
		if (hovered >= 0) graphics.setComponentTooltipForNextFrame(this.font, tooltip(hovered, me), mouseX, mouseY);
	}

	private void drawHit(GuiGraphicsExtractor graphics, ChestTracker.ItemHit hit, int y, Vec3 me) {
		graphics.item(hit.item(), left, y + 1);
		Component name = hit.item().getHoverName();
		graphics.text(this.font, name, left + 20, y + 6, Ui.WHITE, true);
		double d = Math.sqrt(hit.chests().getFirst().center().distanceToSqr(me));
		Component right = Component.translatable(hit.chests().size() == 1 ? "mobcounter.chests.hit_one" : "mobcounter.chests.hit_many",
				hit.total(), hit.chests().size(), Math.round(d));
		graphics.text(this.font, right, left + panelW - this.font.width(right), y + 6, Ui.GRAY, true);
	}

	private void drawRecord(GuiGraphicsExtractor graphics, ChestTracker.Record r, int y, Vec3 me) {
		graphics.item(r.icon(), left, y + 1);
		String title = r.title().isEmpty() ? "Container" : r.title();
		BlockPosText pos = new BlockPosText(r.pos().getX(), r.pos().getY(), r.pos().getZ());
		graphics.text(this.font, Component.literal(title).append(Component.literal("  " + pos).withStyle(ChatFormatting.DARK_GRAY)),
				left + 20, y + 6, Ui.WHITE, true);
		double d = Math.sqrt(r.center().distanceToSqr(me));
		Component right = Component.translatable("mobcounter.chests.record", r.merged().size(), Math.round(d), ChestTracker.ago(r.updated()));
		graphics.text(this.font, right, left + panelW - this.font.width(right), y + 6, Ui.GRAY, true);
	}

	private record BlockPosText(int x, int y, int z) {
		@Override
		public String toString() {
			return x + " " + y + " " + z;
		}
	}

	private List<Component> tooltip(int row, Vec3 me) {
		List<Component> lines = new ArrayList<>();
		if (searching()) {
			ChestTracker.ItemHit hit = hits.get(row);
			lines.add(hit.item().getHoverName().copy().withStyle(ChatFormatting.WHITE));
			if (hit.insideShulker()) lines.add(Component.translatable("mobcounter.chests.in_shulker").withStyle(ChatFormatting.LIGHT_PURPLE));
			for (int i = 0; i < Math.min(8, hit.chests().size()); i++) {
				ChestTracker.Record r = hit.chests().get(i);
				lines.add(Component.literal(r.count(hit.item()) + "× · " + r.pos().getX() + " " + r.pos().getY() + " " + r.pos().getZ()
						+ " · " + Math.round(Math.sqrt(r.center().distanceToSqr(me))) + "m · " + ChestTracker.ago(r.updated()))
						.withStyle(ChatFormatting.GRAY));
			}
			if (hit.chests().size() > 8) lines.add(Component.literal("+" + (hit.chests().size() - 8) + "...").withStyle(ChatFormatting.GRAY));
		} else {
			ChestTracker.Record r = nearest.get(row);
			lines.add(Component.literal(r.title().isEmpty() ? "Container" : r.title()).withStyle(ChatFormatting.WHITE));
			List<ItemStack> items = r.merged();
			if (items.isEmpty()) lines.add(Component.translatable("mobcounter.chests.empty").withStyle(ChatFormatting.GRAY));
			for (int i = 0; i < Math.min(10, items.size()); i++) {
				ItemStack s = items.get(i);
				lines.add(Component.literal(s.getCount() + "× ").append(s.getHoverName()).withStyle(ChatFormatting.GRAY));
			}
			if (items.size() > 10) lines.add(Component.literal("+" + (items.size() - 10) + "...").withStyle(ChatFormatting.GRAY));
		}
		lines.add(Component.translatable("mobcounter.chests.click").withStyle(ChatFormatting.GREEN));
		return lines;
	}

	@Override
	public void onClose() {
		this.minecraft.options.save();
		this.minecraft.gui.setScreen(parent);
	}
}
