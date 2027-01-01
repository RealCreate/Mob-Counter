package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.realcreate.mobcounter.mixin.ContainerScreenAccessor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Crafting help:
 * <ul>
 * <li><b>Continuous crafting:</b> when crafting uses up what is in the grid, it is filled again from your
 * inventory, spread evenly.</li>
 * <li><b>Saved recipes:</b> a panel next to a crafting table that remembers {@link #RECIPES} recipes. A click fills
 * the grid for one craft, Shift + click fills it up, Ctrl + click crafts as many as possible (with Alt too: throws
 * them on the ground).</li>
 * <li><b>Craft all key:</b> the same "as many as possible" for what is in the grid now.</li>
 * </ul>
 * Everything is done with normal slot clicks. The server works out what a grid makes, so crafting many goes step by
 * step in {@link #tick}, waiting for its answers.
 */
public final class CraftHelper {
	static final int RECIPES = 18;
	private static final int COLUMNS = 2, CELL = 18;

	/** How much goes in the grid: one item per slot, enough that no slot is empty, or as much as possible. */
	private enum Fill { ONE, EMPTY, MAX }

	/** Ticks to wait for the server before giving up. */
	private static final int PATIENCE = 30;

	private static @Nullable AbstractContainerMenu lastMenu;
	/** What the grid held when it last made something (one stack of 1 per grid slot, or EMPTY). */
	private static @Nullable List<ItemStack> pattern;
	/** The result was taken: fill the grid again once it runs out. */
	private static boolean refill, refillMax;
	private static int waited;
	/** True while this class clicks, so its own clicks don't count as yours. */
	private static boolean busy;

	/** "Craft as many as possible", in progress: what to craft and whether the results are thrown. */
	private static @Nullable List<ItemStack> job;
	private static boolean jobThrows;
	private static int takes, gridBefore;

	private CraftHelper() {}

	// ------------------------------------------------------------------ the grid

	private static List<Slot> grid(AbstractContainerMenu menu) {
		List<Slot> out = new ArrayList<>();
		for (Slot s : menu.slots) if (s.container instanceof CraftingContainer && !(s instanceof ResultSlot)) out.add(s);
		return out;
	}

	private static int count(List<Slot> grid) {
		int n = 0;
		for (Slot s : grid) n += s.getItem().getCount();
		return n;
	}

	/** True if something of the recipe isn't in the grid (any more). */
	private static boolean missing(List<Slot> grid, List<ItemStack> recipe) {
		for (int i = 0; i < grid.size(); i++) {
			if (!recipe.get(i).isEmpty() && !InventoryTools.same(grid.get(i).getItem(), recipe.get(i))) return true;
		}
		return false;
	}

	/**
	 * Puts a recipe in the grid from your inventory (not from locked slots). Other items in the grid go back first.
	 * Returns false if something is missing.
	 */
	private static boolean fill(Minecraft mc, AbstractContainerMenu menu, List<ItemStack> recipe, Fill how) {
		List<Slot> grid = grid(menu);
		if (grid.size() != recipe.size() || !menu.getCarried().isEmpty()) return false;
		busy = true;
		try {
			for (int i = 0; i < grid.size(); i++) {
				Slot s = grid.get(i);
				if (!s.hasItem() || InventoryTools.same(s.getItem(), recipe.get(i))) continue;
				InventoryTools.click(mc, menu, s, 0, ContainerInput.QUICK_MOVE); // e.g. the empty buckets of a cake
				if (s.hasItem()) return false;
			}
			List<Slot> sources = InventoryTools.unlocked(InventoryTools.playerSlots(menu, true));
			List<ItemStack> done = new ArrayList<>();
			for (ItemStack want : recipe) {
				if (want.isEmpty() || done.stream().anyMatch(d -> InventoryTools.same(d, want))) continue;
				done.add(want);
				List<Slot> cells = new ArrayList<>();
				for (int i = 0; i < grid.size(); i++) if (InventoryTools.same(recipe.get(i), want)) cells.add(grid.get(i));
				for (Slot source : sources) {
					if (!InventoryTools.same(source.getItem(), want)) continue;
					List<Slot> open = new ArrayList<>(cells);
					open.removeIf(c -> how == Fill.MAX ? c.getItem().getCount() >= InventoryTools.max(c, want) : c.hasItem());
					if (open.isEmpty()) break;
					open.sort(Comparator.comparingInt(c -> c.getItem().getCount()));
					InventoryTools.click(mc, menu, source, 0, ContainerInput.PICKUP);
					open = open.subList(0, Math.min(open.size(), menu.getCarried().getCount()));
					if (how == Fill.ONE) {
						for (Slot c : open) InventoryTools.click(mc, menu, c, 1, ContainerInput.PICKUP);
					} else {
						spread(mc, menu, open);
					}
					if (!menu.getCarried().isEmpty()) InventoryTools.click(mc, menu, source, 0, ContainerInput.PICKUP);
					if (!menu.getCarried().isEmpty()) return false;
				}
			}
			return !missing(grid, recipe);
		} finally {
			busy = false;
		}
	}

	/** Spreads what is held evenly over these slots, like dragging over them with the left button. */
	private static void spread(Minecraft mc, AbstractContainerMenu menu, List<Slot> cells) {
		if (cells.size() == 1) {
			InventoryTools.click(mc, menu, cells.getFirst(), 0, ContainerInput.PICKUP);
			return;
		}
		int outside = AbstractContainerMenu.SLOT_CLICKED_OUTSIDE;
		int id = menu.containerId;
		mc.gameMode.handleContainerInput(id, outside, AbstractContainerMenu.getQuickcraftMask(0, 0), ContainerInput.QUICK_CRAFT, mc.player);
		for (Slot c : cells) {
			mc.gameMode.handleContainerInput(id, c.index, AbstractContainerMenu.getQuickcraftMask(1, 0), ContainerInput.QUICK_CRAFT, mc.player);
		}
		mc.gameMode.handleContainerInput(id, outside, AbstractContainerMenu.getQuickcraftMask(2, 0), ContainerInput.QUICK_CRAFT, mc.player);
	}

	private static void emptyGrid(Minecraft mc, AbstractContainerMenu menu) {
		busy = true;
		for (Slot s : grid(menu)) if (s.hasItem()) InventoryTools.click(mc, menu, s, 0, ContainerInput.QUICK_MOVE);
		busy = false;
	}

	// ------------------------------------------------------------------ every tick

	private static void reset(@Nullable AbstractContainerMenu menu) {
		lastMenu = menu;
		pattern = null;
		job = null;
		refill = false;
	}

	static void tick(Minecraft mc) {
		if (mc.player == null || mc.gameMode == null || InventoryTools.otherModInstalled()
				|| !(GameCompat.screen() instanceof AbstractContainerScreen<?>)
				|| !(mc.player.containerMenu instanceof AbstractCraftingMenu menu)) {
			if (lastMenu != null) reset(null);
			return;
		}
		if (menu != lastMenu) reset(menu);
		if (job != null) {
			runJob(mc, menu, job);
			return;
		}
		List<Slot> grid = grid(menu);
		if (refill && pattern != null && MobCounterConfig.get().craftContinuous) {
			if (missing(grid, pattern)) {
				refill(mc, menu, pattern);
				return;
			}
			if (++waited > PATIENCE) refill = false;
		} else {
			refill = false;
		}
		if (menu.getResultSlot().hasItem()) {
			List<ItemStack> now = new ArrayList<>();
			for (Slot s : grid) now.add(s.hasItem() ? s.getItem().copyWithCount(1) : ItemStack.EMPTY);
			pattern = now;
		}
	}

	private static void refill(Minecraft mc, AbstractContainerMenu menu, List<ItemStack> recipe) {
		Slot parked = null;
		if (!menu.getCarried().isEmpty()) {
			// You hold the result: put it down for a moment.
			for (Slot s : InventoryTools.unlocked(InventoryTools.playerSlots(menu, true))) {
				if (!s.hasItem()) {
					parked = s;
					break;
				}
			}
			if (parked == null) return; // full inventory: try again when you put it down
			InventoryTools.click(mc, menu, parked, 0, ContainerInput.PICKUP);
		}
		fill(mc, menu, recipe, refillMax ? Fill.MAX : Fill.EMPTY);
		if (parked != null) InventoryTools.click(mc, menu, parked, 0, ContainerInput.PICKUP);
		refill = false;
	}

	/** One step of "craft as many as possible": take the result, or fill the grid again, or wait for the server. */
	private static void runJob(Minecraft mc, AbstractCraftingMenu menu, List<ItemStack> recipe) {
		if (!menu.getCarried().isEmpty()) {
			job = null;
			return;
		}
		List<Slot> grid = grid(menu);
		Slot result = menu.getResultSlot();
		if (result.hasItem()) {
			int now = count(grid);
			takes = now == gridBefore ? takes + 1 : 0;
			gridBefore = now;
			if (takes > 10) { // nothing is used up any more: your inventory is full
				job = null;
				return;
			}
			waited = 0;
			busy = true;
			InventoryTools.click(mc, menu, result, jobThrows ? 1 : 0, jobThrows ? ContainerInput.THROW : ContainerInput.QUICK_MOVE);
			busy = false;
		} else if (missing(grid, recipe)) {
			waited = 0;
			gridBefore = -1;
			if (!fill(mc, menu, recipe, Fill.MAX)) {
				emptyGrid(mc, menu);
				job = null;
			}
		} else if (++waited > PATIENCE) {
			job = null;
		}
	}

	/** Starts crafting as many of this recipe as possible. */
	private static void start(Minecraft mc, AbstractContainerMenu menu, List<ItemStack> recipe, boolean throwOut) {
		if (!fill(mc, menu, recipe, Fill.MAX)) return;
		job = recipe;
		jobThrows = throwOut;
		takes = waited = 0;
		gridBefore = -1;
		refill = false;
	}

	/** The craft all key: as many as possible of what is in the grid (or was, when it last made something). */
	static boolean craftCurrent(AbstractContainerMenu menu, boolean throwOut) {
		if (!(menu instanceof AbstractCraftingMenu) || menu != lastMenu || pattern == null) return false;
		start(Minecraft.getInstance(), menu, pattern, throwOut);
		return true;
	}

	static boolean working() {
		return job != null;
	}

	/** Shift or Ctrl + wheel over the crafting result: down fills the grid again, up takes the result. */
	static boolean onScroll(AbstractContainerMenu menu, boolean down) {
		if (InventoryTools.otherModInstalled() || !(menu instanceof AbstractCraftingMenu crafting) || menu != lastMenu || job != null) return false;
		Minecraft mc = Minecraft.getInstance();
		if (!down) {
			if (crafting.getResultSlot().hasItem()) InventoryTools.click(mc, menu, crafting.getResultSlot(), 0, ContainerInput.QUICK_MOVE);
		} else if (pattern != null) {
			fill(mc, menu, pattern, Fill.MAX);
		}
		return true;
	}

	/** A slot was clicked (by you or by the mod), from {@code MultiPlayerGameModeMixin}. */
	public static void onSlotClicked(int containerId, int slotId, ContainerInput input) {
		if (busy || QuickCraft.crafting() || lastMenu == null || lastMenu.containerId != containerId || slotId < 0 || slotId >= lastMenu.slots.size()) return;
		Slot slot = lastMenu.slots.get(slotId);
		if (slot instanceof ResultSlot) {
			if (input == ContainerInput.QUICK_CRAFT || input == ContainerInput.PICKUP_ALL) return;
			refill = true;
			refillMax = input == ContainerInput.QUICK_MOVE;
			waited = 0;
		} else if (slot.container instanceof CraftingContainer) {
			refill = false; // you are changing the grid yourself
		}
	}

	// ------------------------------------------------------------------ saved recipes

	private static List<String> saved(int i) {
		List<List<String>> all = MobCounterConfig.get().craftRecipes;
		return i < all.size() ? all.get(i) : List.of();
	}

	private static ItemStack stack(String id) {
		Identifier key = id.isEmpty() ? null : Identifier.tryParse(id);
		if (key == null) return ItemStack.EMPTY;
		Item item = BuiltInRegistries.ITEM.getValue(key);
		return item.getDefaultInstance();
	}

	static void save(int i, List<String> recipe) {
		List<List<String>> all = MobCounterConfig.get().craftRecipes;
		while (all.size() <= i) all.add(new ArrayList<>());
		all.set(i, new ArrayList<>(recipe));
		MobCounterConfig.save();
	}

	/** The recipe in the grid now, ready to save; empty if it makes nothing or needs special items (named, enchanted...). */
	static List<String> current(AbstractContainerMenu menu) {
		if (!(menu instanceof CraftingMenu crafting) || !crafting.getResultSlot().hasItem()) return List.of();
		List<String> out = new ArrayList<>();
		out.add(id(crafting.getResultSlot().getItem()));
		for (Slot s : grid(menu)) {
			if (s.hasItem() && !s.getItem().getComponentsPatch().isEmpty()) return List.of();
			out.add(s.hasItem() ? id(s.getItem()) : "");
		}
		return out.size() == 10 ? out : List.of();
	}

	private static String id(ItemStack stack) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
	}

	private static boolean hasPanel(AbstractContainerScreen<?> screen) {
		return MobCounterConfig.get().craftRecipePanel && screen.getMenu() instanceof CraftingMenu;
	}

	private static int panelX(AbstractContainerScreen<?> screen) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		return acc.mobcounter$left() + acc.mobcounter$imageWidth() + 4;
	}

	private static int panelY(AbstractContainerScreen<?> screen) {
		return ((ContainerScreenAccessor) screen).mobcounter$top() + 2;
	}

	private static int cellAt(AbstractContainerScreen<?> screen, double x, double y) {
		int col = (int) Math.floor((x - panelX(screen)) / CELL), row = (int) Math.floor((y - panelY(screen)) / CELL);
		return col >= 0 && col < COLUMNS && row >= 0 && row < RECIPES / COLUMNS ? row * COLUMNS + col : -1;
	}

	static void extract(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (!hasPanel(screen)) return;
		int px = panelX(screen), py = panelY(screen), hovered = cellAt(screen, mouseX, mouseY);
		g.fill(px - 2, py - 2, px + COLUMNS * CELL + 2, py + RECIPES / COLUMNS * CELL + 2, 0xFFC6C6C6);
		for (int i = 0; i < RECIPES; i++) {
			int x = px + i % COLUMNS * CELL, y = py + i / COLUMNS * CELL;
			g.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, i == hovered ? 0xFFB0B8D8 : 0xFF8B8B8B);
			List<String> recipe = saved(i);
			if (!recipe.isEmpty()) g.item(stack(recipe.getFirst()), x + 1, y + 1);
		}
		if (hovered < 0) return;
		List<String> recipe = saved(hovered);
		g.setTooltipForNextFrame(recipe.isEmpty() ? Component.translatable("mobcounter.refill.recipe_empty")
				: Component.translatable("mobcounter.refill.recipe", stack(recipe.getFirst()).getHoverName()), mouseX, mouseY);
	}

	/** A click on the recipe panel. True = it was on the panel. */
	static boolean onClick(AbstractContainerScreen<?> screen, double x, double y, int button) {
		if (!hasPanel(screen)) return false;
		int i = cellAt(screen, x, y);
		if (i < 0) return false;
		Minecraft mc = Minecraft.getInstance();
		click(mc, screen.getMenu(), i, button, mc.hasShiftDown(), mc.hasControlDown(), mc.hasAltDown());
		return true;
	}

	static void click(Minecraft mc, AbstractContainerMenu menu, int i, int button, boolean shift, boolean ctrl, boolean alt) {
		List<String> recipe = saved(i);
		if (button == 1) {
			if (!recipe.isEmpty()) save(i, List.of());
		} else if (button == 2 || recipe.isEmpty()) {
			List<String> now = current(menu);
			if (now.isEmpty()) return;
			save(i, now);
		} else if (button == 0) {
			if (!menu.getCarried().isEmpty() || job != null) return;
			List<ItemStack> items = new ArrayList<>();
			for (String id : recipe.subList(1, 10)) items.add(stack(id));
			if (ctrl) start(mc, menu, items, alt);
			else fill(mc, menu, items, shift ? Fill.MAX : Fill.ONE);
		} else {
			return;
		}
		UiCompat.playSound(SoundEvents.UI_BUTTON_CLICK, 1.0f);
	}
}
