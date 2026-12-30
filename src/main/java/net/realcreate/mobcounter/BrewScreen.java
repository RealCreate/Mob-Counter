package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything for a brewing run ({@link BrewRun}): choosing the lever and stands in the world, which potion to make
 * (your own ones on top, then the game's), and the Start button. "+ New potion" opens {@link BrewPotionScreen}.
 */
public class BrewScreen extends ModScreen {
	private static final int ROW_H = 22, EDIT_W = 40;

	private final @Nullable Screen parent;
	private int scroll, listTop, listBottom, listX, listW;
	private final List<AbstractWidget> rowWidgets = new ArrayList<>();
	private final List<Row> rows = new ArrayList<>();
	private List<BrewPotions.Potion> potions = List.of();

	private record Row(BrewPotions.Potion potion, int y) {}

	public BrewScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.brew.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		listW = Math.min(340, this.width - 16);
		listX = this.width / 2 - listW / 2;
		int gap = 4, bh = 20, half = (listW - gap) / 2;
		var setup = BrewRun.setup(this.minecraft);
		boolean inWorld = this.minecraft.level != null;

		int y = 22;
		Button pick = addRenderableWidget(Button.builder(Component.translatable("mobcounter.brew.pick"), b -> BrewRun.startPicking(this.minecraft))
				.tooltip(Tooltip.create(Component.translatable("mobcounter.brew.pick.tip"))).bounds(listX, y, half, bh).build());
		pick.active = inWorld;
		Button clear = addRenderableWidget(Button.builder(Component.translatable("mobcounter.brew.clear"), b -> {
			BrewRun.clearSetup(this.minecraft);
			rebuild();
		}).tooltip(Tooltip.create(Component.translatable("mobcounter.brew.clear.tip"))).bounds(listX + listW - 44, y, 44, bh).build());
		clear.active = setup.lever != null || !setup.stands.isEmpty();

		y += bh + gap;
		MobCounterConfig cfg = MobCounterConfig.get();
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.brew.extra." + cfg.brewExtra), b -> {
			cfg.brewExtra = (cfg.brewExtra + 1) % 3;
			rebuild();
		}).tooltip(Tooltip.create(Component.translatable("mobcounter.brew.extra.tip"))).bounds(listX, y, half, bh).build());
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.brew.thrown." + cfg.brewThrown), b -> {
			cfg.brewThrown = (cfg.brewThrown + 1) % 3;
			rebuild();
		}).tooltip(Tooltip.create(Component.translatable("mobcounter.brew.thrown.tip"))).bounds(listX + listW - half, y, half, bh).build());

		int bottom = this.height - bh - 4, third = (listW - gap * 2) / 3;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.brew.new"), b -> GameCompat.setScreen(new BrewPotionScreen(this, null, List.of())))
				.tooltip(Tooltip.create(Component.translatable("mobcounter.brew.new.tip"))).bounds(listX, bottom, third, bh).build());
		Button start = addRenderableWidget(Button.builder(Component.translatable("mobcounter.brew.start"), b -> {
			MobCounterConfig.save();
			BrewRun.start(this.minecraft);
		}).tooltip(Tooltip.create(Component.translatable("mobcounter.brew.start.tip"))).bounds(listX + third + gap, bottom, third, bh).build());
		start.active = inWorld && setup.lever != null && !setup.stands.isEmpty() && BrewPotions.selected() != null;
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(listX + listW - third, bottom, third, bh).build());

		listTop = y + bh + 6;
		listBottom = bottom - 4;
		refreshRows();
	}

	private void rebuild() {
		MobCounterConfig.save();
		clearWidgets();
		init();
	}

	private int visibleRows() {
		return Math.max(1, (listBottom - listTop) / ROW_H);
	}

	private void refreshRows() {
		for (AbstractWidget w : rowWidgets) removeWidget(w);
		rowWidgets.clear();
		rows.clear();
		potions = BrewPotions.all();
		scroll = Math.clamp(scroll, 0, Math.max(0, potions.size() - visibleRows()));
		int y = listTop;
		for (int i = scroll; i < potions.size() && i < scroll + visibleRows(); i++) {
			BrewPotions.Potion p = potions.get(i);
			rows.add(new Row(p, y));
			boolean chosen = p.key().equals(MobCounterConfig.get().brewSelected);
			Component name = Ui.fit(this.font, p.name(), nameWidth() - 8);
			Button choose = Button.builder(chosen ? name.copy().withColor(Setting.ON) : name, b -> {
				MobCounterConfig.get().brewSelected = p.key();
				rebuild();
			}).tooltip(Tooltip.create(steps(p))).bounds(listX, y, nameWidth(), 20).build();
			rowWidgets.add(addRenderableWidget(choose));
			// The game's potions can't be changed, but copied to start your own from.
			Button edit = Button.builder(Component.translatable(p.own() != null ? "mobcounter.brew.edit" : "mobcounter.brew.copy"),
							b -> GameCompat.setScreen(new BrewPotionScreen(this, p.own(), p.steps())))
					.tooltip(Tooltip.create(Component.translatable(p.own() != null ? "mobcounter.brew.edit.tip" : "mobcounter.brew.copy.tip")))
					.bounds(listX + listW - EDIT_W, y, EDIT_W, 20).build();
			rowWidgets.add(addRenderableWidget(edit));
			y += ROW_H;
		}
	}

	private int nameWidth() {
		return Math.min(150, listW * 9 / 20);
	}

	/** "1. Nether Wart, 2. Sugar". */
	private static Component steps(BrewPotions.Potion p) {
		if (p.steps().isEmpty() || !Ui.itemsReady()) return Component.translatable("mobcounter.brew.no_steps");
		var text = Component.empty();
		for (int i = 0; i < p.steps().size(); i++) {
			text.append((i > 0 ? "\n" : "") + (i + 1) + ". ").append(new ItemStack(p.steps().get(i)).getHoverName());
		}
		return text;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)) return true;
		int before = scroll;
		scroll = Math.clamp(scroll - (int) Math.signum(scrollY) * 2, 0, Math.max(0, potions.size() - visibleRows()));
		if (scroll != before) refreshRows();
		return true;
	}

	@Override
	protected void drawScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.drawScreen(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, this.title, this.width / 2, 8, Ui.WHITE);
		int half = (listW - 4) / 2;
		var setup = BrewRun.setup(this.minecraft);
		Component state = Component.translatable("mobcounter.brew.setup_state", setup.stands.size(),
				Component.translatable(setup.lever != null ? "mobcounter.brew.lever_yes" : "mobcounter.brew.lever_no"));
		graphics.text(this.font, Ui.fit(this.font, state, half - 48), listX + half + 6, 28,
				setup.lever != null && !setup.stands.isEmpty() ? 0xFF000000 | Setting.ON : Ui.GRAY, true);
		if (!Ui.itemsReady()) return;
		int x0 = listX + nameWidth() + 6, room = (listX + listW - EDIT_W - 4 - x0) / 17;
		for (Row r : rows) {
			List<Item> steps = r.potion().steps();
			int shown = steps.size() > room ? room - 1 : steps.size();
			for (int i = 0; i < shown; i++) graphics.item(new ItemStack(steps.get(i)), x0 + i * 17, r.y() + 2);
			if (shown < steps.size()) graphics.text(this.font, "+" + (steps.size() - shown), x0 + shown * 17 + 1, r.y() + 6, Ui.GRAY, true);
		}
	}

	@Override
	public void onClose() {
		MobCounterConfig.save();
		GameCompat.setScreen(parent);
	}
}
