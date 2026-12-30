package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * One of your own potions: a name, and what goes in step by step. Click an item in the grid to add it as the next
 * step; click a step to take it out, right-click to move it one place earlier. The grid shows what you carry and the
 * usual ingredients; typing searches every item in the game.
 */
public class BrewPotionScreen extends ModScreen {
	private static final int CELL = 18;

	private final Screen parent;
	/** The potion being changed, or null for a new one. */
	private final MobCounterConfig.@Nullable BrewPotion editing;
	private String name, query = "";
	private final List<Item> steps;
	private List<Item> items = List.of();
	private int left, w, stepsY, gridY, columns, gridRows, scroll;
	private @Nullable Button save;

	BrewPotionScreen(Screen parent, MobCounterConfig.@Nullable BrewPotion editing, List<Item> steps) {
		super(Component.translatable(editing != null ? "mobcounter.brew.edit_title" : "mobcounter.brew.new_title"));
		this.parent = parent;
		this.editing = editing;
		this.name = editing != null ? editing.name : "";
		this.steps = new ArrayList<>(steps);
	}

	@Override
	protected void init() {
		w = Math.min(320, this.width - 16);
		left = this.width / 2 - w / 2;
		int gap = 4, bh = 20;
		EditBox nameBox = new EditBox(this.font, left, 22, w, 18, Component.translatable("mobcounter.brew.name"));
		nameBox.setHint(Component.translatable("mobcounter.brew.name"));
		nameBox.setMaxLength(40);
		nameBox.setValue(name);
		nameBox.setResponder(v -> {
			name = v;
			refresh();
		});
		addRenderableWidget(nameBox);
		stepsY = 56;
		EditBox search = new EditBox(this.font, left, stepsY + 36, w, 18, Component.translatable("mobcounter.brew.search"));
		search.setHint(Component.translatable("mobcounter.brew.search"));
		search.setMaxLength(60);
		search.setValue(query);
		search.setResponder(v -> {
			query = v;
			scroll = 0;
			items = search();
		});
		addRenderableWidget(search);
		int bottom = this.height - bh - 4;
		gridY = stepsY + 58;
		columns = w / CELL;
		gridRows = Math.max(1, (bottom - 4 - gridY) / CELL);

		int n = editing != null ? 3 : 2, bw = (w - gap * (n - 1)) / n;
		save = addRenderableWidget(Button.builder(Component.translatable("mobcounter.brew.save"), b -> save()).bounds(left, bottom, bw, bh).build());
		if (editing != null) {
			addRenderableWidget(Button.builder(Component.translatable("mobcounter.brew.delete"), b -> {
				MobCounterConfig cfg = MobCounterConfig.get();
				cfg.brewPotions.remove(editing);
				if (cfg.brewSelected.equals(BrewPotions.OWN + editing.name)) cfg.brewSelected = new MobCounterConfig().brewSelected;
				onClose();
			}).bounds(left + bw + gap, bottom, bw, bh).build());
		}
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(left + w - bw, bottom, bw, bh).build());
		if (name.isEmpty()) setInitialFocus(nameBox);
		items = search();
		refresh();
	}

	private boolean nameTaken() {
		return MobCounterConfig.get().brewPotions.stream().anyMatch(p -> p != editing && p.name.equalsIgnoreCase(name.trim()));
	}

	private void refresh() {
		if (save == null) return;
		String why = name.isBlank() ? "mobcounter.brew.need_name" : nameTaken() ? "mobcounter.brew.name_taken" : steps.isEmpty() ? "mobcounter.brew.need_steps" : null;
		save.active = why == null;
		save.setTooltip(why == null ? null : Tooltip.create(Component.translatable(why)));
	}

	private void save() {
		MobCounterConfig cfg = MobCounterConfig.get();
		MobCounterConfig.BrewPotion p = editing != null ? editing : new MobCounterConfig.BrewPotion();
		p.name = name.trim();
		p.steps = new ArrayList<>(steps.stream().map(BrewPotions::id).toList());
		if (!cfg.brewPotions.contains(p)) cfg.brewPotions.add(p);
		cfg.brewSelected = BrewPotions.OWN + p.name;
		onClose();
	}

	private List<Item> search() {
		if (!Ui.itemsReady()) return List.of();
		List<Item> out = new ArrayList<>();
		String q = query.trim().toLowerCase(Locale.ROOT);
		if (!q.isEmpty()) {
			for (Item item : BuiltInRegistries.ITEM) {
				if (item == Items.AIR) continue;
				if (BrewPotions.id(item).contains(q) || new ItemStack(item).getHoverName().getString().toLowerCase(Locale.ROOT).contains(q)) out.add(item);
			}
			return out;
		}
		if (this.minecraft.player != null) {
			for (int i = 0; i < 36; i++) {
				ItemStack s = this.minecraft.player.getInventory().getItem(i);
				if (!s.isEmpty() && !out.contains(s.getItem())) out.add(s.getItem());
			}
		}
		for (Item item : BrewPotions.usualIngredients()) if (!out.contains(item)) out.add(item);
		return out;
	}

	/** Middle of a step / of an item in the grid (used by the game test to click it), or null if it isn't shown. */
	double @Nullable [] centerOf(Item item) {
		int i = items.indexOf(item) - scroll * columns;
		return i < 0 || i >= gridRows * columns ? null
				: new double[]{left + i % columns * CELL + CELL / 2.0, gridY + (double) (i / columns) * CELL + CELL / 2.0};
	}

	private int stepWidth() {
		return Math.min(26, w / BrewPotions.MAX_STEPS);
	}

	private int stepAt(double x, double y) {
		if (x < left || y < stepsY || y >= stepsY + CELL) return -1;
		int i = (int) ((x - left) / stepWidth());
		return i < steps.size() ? i : -1;
	}

	private @Nullable Item itemAt(double x, double y) {
		if (x < left || x >= left + columns * CELL || y < gridY || y >= gridY + gridRows * CELL) return null;
		int i = ((int) (y - gridY) / CELL + scroll) * columns + (int) (x - left) / CELL;
		return i < items.size() ? items.get(i) : null;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int s = stepAt(event.x(), event.y());
		Item item = itemAt(event.x(), event.y());
		if (s >= 0 && Ui.isLeftClick(event)) {
			steps.remove(s);
		} else if (s >= 0 && Ui.isRightClick(event)) {
			if (s > 0) steps.add(s - 1, steps.remove(s));
		} else if (item != null && Ui.isLeftClick(event)) {
			if (steps.size() < BrewPotions.MAX_STEPS) steps.add(item);
		} else {
			return super.mouseClicked(event, doubleClick);
		}
		UiCompat.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f);
		refresh();
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int rows = (items.size() + columns - 1) / columns;
		scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, rows - gridRows));
		return true;
	}

	@Override
	protected void drawScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.drawScreen(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, this.title, this.width / 2, 8, Ui.WHITE);
		graphics.text(this.font, Component.translatable("mobcounter.brew.steps"), left, stepsY - 11, Ui.HEADER, true);
		if (steps.isEmpty()) graphics.text(this.font, Component.translatable("mobcounter.brew.steps_empty"), left, stepsY + 5, Ui.GRAY, false);
		if (!Ui.itemsReady()) return;
		int sw = stepWidth(), over = stepAt(mouseX, mouseY);
		for (int i = 0; i < steps.size(); i++) {
			int x = left + i * sw;
			graphics.fill(x, stepsY, x + CELL, stepsY + CELL, i == over ? 0x80FFFFFF : 0x60000000);
			ItemStack stack = new ItemStack(steps.get(i));
			graphics.item(stack, x + 1, stepsY + 1);
			graphics.centeredText(this.font, String.valueOf(i + 1), x + CELL / 2, stepsY + CELL + 2, Ui.GRAY);
			if (i == over) {
				graphics.setComponentTooltipForNextFrame(this.font, List.of(stack.getHoverName(),
						Component.translatable("mobcounter.brew.step_tip").withColor(0xAAAAAA)), mouseX, mouseY);
			}
		}
		Item hovered = itemAt(mouseX, mouseY);
		for (int i = 0; i < gridRows * columns && i + scroll * columns < items.size(); i++) {
			Item item = items.get(i + scroll * columns);
			int x = left + i % columns * CELL, y = gridY + i / columns * CELL;
			if (item == hovered) graphics.fill(x, y, x + CELL, y + CELL, 0x60FFFFFF);
			graphics.item(new ItemStack(item), x + 1, y + 1);
		}
		if (items.isEmpty()) graphics.centeredText(this.font, Component.translatable("mobcounter.brew.no_items"), this.width / 2, gridY + 6, Ui.GRAY);
		if (hovered != null) graphics.setTooltipForNextFrame(new ItemStack(hovered).getHoverName(), mouseX, mouseY);
	}

	@Override
	public void onClose() {
		MobCounterConfig.save();
		GameCompat.setScreen(parent);
	}
}
