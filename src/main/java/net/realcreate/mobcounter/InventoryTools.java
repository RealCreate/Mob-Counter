package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.realcreate.mobcounter.mixin.ContainerScreenAccessor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Inventory sorting and the saved inventory layout.
 * <ul>
 * <li><b>Sort:</b> a small button above a chest (barrel, shulker box, ender chest, dispenser, hopper) and above
 * your own inventory. Same items are put together into full stacks, then ordered. Done with normal slot clicks,
 * so it works on any server. Two more buttons sort in columns or in rows: each kind of item gets its own column or
 * row (see {@link LineLayout}).</li>
 * <li><b>Move:</b> puts everything that is already in the chest from your inventory into it (or the other way
 * round); with Shift, everything.</li>
 * <li><b>Locked slots</b> ({@link SlotLocks}) are left alone by all of this.</li>
 * <li><b>Saved layout:</b> in your own inventory, one button saves where your hotbar items, armour and offhand
 * item are; another puts them back there (pulling them from anywhere in your inventory). If the exact item is
 * gone, a similar one is used: another pickaxe, sword, food, helmet... There are {@link #GEAR_SETS} of these
 * layouts (gear sets) to switch between.</li>
 * </ul>
 * The buttons are drawn and clicked here (not real widgets), so they follow the inventory when the recipe book
 * moves it. Hidden if Inventory Profiles Next is installed (it has its own buttons in the same place).
 */
public final class InventoryTools {
	/** sortOrder values. */
	public static final int ORDER_TYPE = 0, ORDER_NAME = 1, ORDER_AMOUNT = 2, ORDER_ID = 3;
	/** How sorted stacks are laid out: one after the other, or each kind in its own column / row. */
	enum Shape { NORMAL, COLUMNS, ROWS }
	/** How many gear sets (saved layouts) there are. */
	public static final int GEAR_SETS = 9;
	/** Container slots of your inventory the layout covers: hotbar 0-8, armour 36-39 (feet..head), offhand 40. */
	static final int[] LAYOUT_SLOTS = {39, 38, 37, 36, 40, 0, 1, 2, 3, 4, 5, 6, 7, 8};

	private static final boolean OTHER_MOD = FabricLoader.getInstance().isModLoaded("inventoryprofilesnext");
	private static final int SIZE = 10;

	private enum Kind { SORT, COLUMNS, ROWS, MOVE, LOCK, SAVE, ARRANGE, CONTINUOUS, TRADE, FAVOURITE, TRADE_FAVOURITES }

	/** A button on screen: what it does, where it is, and the slots it is for (sorting, moving). */
	private record Button(Kind kind, int x, int y, List<Slot> slots) {
		boolean hit(double mx, double my) {
			return mx >= x && mx < x + SIZE && my >= y && my < y + SIZE;
		}
	}

	// 8x8 icons ('#' = drawn).
	private static final String[] ICON_SORT = {
			"########",
			"        ",
			"######  ",
			"        ",
			"####    ",
			"        ",
			"##      ",
			"        "};
	private static final String[] ICON_SAVE = {
			"   ##   ",
			"   ##   ",
			"   ##   ",
			" ###### ",
			"  ####  ",
			"   ##   ",
			"#      #",
			"########"};
	private static final String[] ICON_ARRANGE = {
			"        ",
			" ##  ## ",
			" ###### ",
			" ###### ",
			"  ####  ",
			"  ####  ",
			"  ####  ",
			"        "};

	private static final String[] ICON_COLUMNS = {
			"## ## ##",
			"## ## ##",
			"## ## ##",
			"## ## ##",
			"## ##   ",
			"## ##   ",
			"##      ",
			"##      "};
	private static final String[] ICON_ROWS = {
			"########",
			"########",
			"        ",
			"######  ",
			"######  ",
			"        ",
			"####    ",
			"####    "};
	private static final String[] ICON_MOVE_UP = {
			"   ##   ",
			"  ####  ",
			" ###### ",
			"########",
			"   ##   ",
			"   ##   ",
			"   ##   ",
			"   ##   "};
	private static final String[] ICON_LOCK = {
			"  ####  ",
			" ##  ## ",
			" ##  ## ",
			"########",
			"###  ###",
			"###  ###",
			"########",
			"########"};
	private static final String[] ICON_CONTINUOUS = {
			"  ##### ",
			" #     #",
			"#     ##",
			"#    ###",
			"###    #",
			"##     #",
			"#     # ",
			" #####  "};
	private static final String[] ICON_TRADE = {
			"     #  ",
			"####### ",
			"     #  ",
			"        ",
			"  #     ",
			" #######",
			"  #     ",
			"        "};
	private static final String[] ICON_STAR = {
			"   ##   ",
			"   ##   ",
			"########",
			" ###### ",
			"  ####  ",
			" ###### ",
			" ##  ## ",
			"##    ##"};
	private static final String[] ICON_STAR_TRADE = {
			" #      ",
			"###  #  ",
			" #   ## ",
			"########",
			"########",
			" #   ## ",
			"###  #  ",
			" #      "};

	private InventoryTools() {}

	/** True if Inventory Profiles Next is installed (then these buttons stay hidden). */
	public static boolean otherModInstalled() {
		return OTHER_MOD;
	}

	// ------------------------------------------------------------------ buttons

	private static List<Button> buttons(AbstractContainerScreen<?> screen) {
		List<Button> out = new ArrayList<>();
		MobCounterConfig cfg = MobCounterConfig.get();
		if (OTHER_MOD || screen instanceof CreativeModeInventoryScreen || Minecraft.getInstance().player == null) return out;
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		int left = acc.mobcounter$left(), top = acc.mobcounter$top();
		AbstractContainerMenu menu = screen.getMenu();
		List<Slot> chest = containerSlots(menu);
		if (!chest.isEmpty()) {
			List<Kind> kinds = new ArrayList<>();
			if (cfg.sortButtons) {
				kinds.add(Kind.SORT);
				if (cfg.sortLineButtons && chest.size() >= 27) kinds.addAll(List.of(Kind.COLUMNS, Kind.ROWS));
			}
			if (cfg.moveButtons) kinds.add(Kind.MOVE);
			row(out, kinds, left + acc.mobcounter$imageWidth() - 7, top + minY(chest) - 12, chest);
		}
		List<Slot> mine = playerSlots(menu, cfg.sortHotbar);
		if (mine.size() < 27) return out;
		int right = left + maxX(mine) + 17;
		int y = top + minY(mine) - 12;
		boolean own = screen instanceof InventoryScreen, crafting = menu instanceof CraftingMenu, trading = menu instanceof MerchantMenu;
		// Other screens (anvil, beacon...) have their own texts there, so only the sort button.
		boolean roomy = !chest.isEmpty() || own || crafting || trading;
		List<Kind> kinds = new ArrayList<>();
		if (cfg.sortButtons) {
			kinds.add(Kind.SORT);
			if (cfg.sortLineButtons && roomy) kinds.addAll(List.of(Kind.COLUMNS, Kind.ROWS));
		}
		if (cfg.moveButtons && !chest.isEmpty()) kinds.add(Kind.MOVE);
		if (own) {
			// Only 45 pixels wide next to the recipe book button, so there is a second row above.
			row(out, kinds, right, y, mine);
			kinds.clear();
			y -= SIZE + 2;
			if (cfg.lockButton) kinds.add(Kind.LOCK);
			if (cfg.layoutButtons) kinds.addAll(List.of(Kind.ARRANGE, Kind.SAVE));
		} else if (roomy) {
			if (cfg.lockButton) kinds.add(Kind.LOCK);
			if (crafting) kinds.add(Kind.CONTINUOUS);
			if (trading && cfg.tradeTools) kinds.addAll(List.of(Kind.TRADE_FAVOURITES, Kind.FAVOURITE, Kind.TRADE));
		}
		row(out, kinds, right, y, mine);
		return out;
	}

	/** Adds buttons from the right edge to the left. */
	private static void row(List<Button> out, List<Kind> kinds, int right, int y, List<Slot> slots) {
		for (Kind kind : kinds) {
			out.add(new Button(kind, right - SIZE, y, slots));
			right -= SIZE + 2;
		}
	}

	/** Middle of the container's sort button on screen (used by the game test to click it with the mouse). */
	static double[] sortButtonCenter(AbstractContainerScreen<?> screen) {
		Button b = buttons(screen).getFirst();
		return new double[]{b.x + SIZE / 2.0, b.y + SIZE / 2.0};
	}

	/** Draws the buttons (called after the screen's slots are drawn). */
	public static void extract(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (OTHER_MOD || screen instanceof CreativeModeInventoryScreen) return;
		highlightSame(screen, g, mouseX, mouseY);
		SlotLocks.extract(screen, g);
		CraftHelper.extract(screen, g, mouseX, mouseY);
		for (Button b : buttons(screen)) {
			boolean hover = b.hit(mouseX, mouseY);
			boolean usable = switch (b.kind) {
				case ARRANGE -> hasLayout();
				case TRADE, FAVOURITE -> TradeHelper.selected() != null;
				case TRADE_FAVOURITES -> TradeHelper.hasFavourites();
				default -> true;
			};
			boolean lit = switch (b.kind) {
				case LOCK -> SlotLocks.picking();
				case CONTINUOUS -> MobCounterConfig.get().craftContinuous;
				case FAVOURITE -> TradeHelper.selectedIsFavourite();
				default -> false;
			};
			g.fill(b.x, b.y, b.x + SIZE, b.y + SIZE, hover ? 0xFFFFFFFF : 0xFF373737);
			g.fill(b.x + 1, b.y + 1, b.x + SIZE - 1, b.y + SIZE - 1, hover ? 0xFF7A8CC0 : lit ? 0xFF3C9A3C : 0xFF8B8B8B);
			String[] icon = switch (b.kind) {
				case SORT -> ICON_SORT;
				case SAVE -> ICON_SAVE;
				case ARRANGE -> ICON_ARRANGE;
				case COLUMNS -> ICON_COLUMNS;
				case ROWS -> ICON_ROWS;
				case MOVE -> ICON_MOVE_UP;
				case LOCK -> ICON_LOCK;
				case CONTINUOUS -> ICON_CONTINUOUS;
				case TRADE -> ICON_TRADE;
				case FAVOURITE -> ICON_STAR;
				case TRADE_FAVOURITES -> ICON_STAR_TRADE;
			};
			// The chest's move button points down, to your inventory.
			boolean flip = b.kind == Kind.MOVE && !b.slots.isEmpty() && !(b.slots.getFirst().container instanceof Inventory);
			int colour = usable ? 0xFFFFFFFF : 0xFFC6C6C6;
			for (int r = 0; r < 8; r++) {
				for (int c = 0; c < 8; c++) {
					if (icon[flip ? 7 - r : r].charAt(c) == '#') g.fill(b.x + 1 + c, b.y + 1 + r, b.x + 2 + c, b.y + 2 + r, colour);
				}
			}
			if (hover) g.setTooltipForNextFrame(tooltip(b), mouseX, mouseY);
		}
	}

	private static Component tooltip(Button b) {
		return switch (b.kind) {
			case SORT -> Component.translatable("mobcounter.inv.sort_button",
					Component.translatable("mobcounter.inv.order." + MobCounterConfig.get().sortOrder));
			case COLUMNS -> Component.translatable("mobcounter.inv.columns_button");
			case ROWS -> Component.translatable("mobcounter.inv.rows_button");
			case MOVE -> Component.translatable(b.slots.getFirst().container instanceof Inventory
					? "mobcounter.inv.move_in_button" : "mobcounter.inv.move_out_button");
			case LOCK -> Component.translatable("mobcounter.inv.lock_button");
			case SAVE -> Component.translatable("mobcounter.inv.save_button", MobCounterConfig.get().gearSet);
			case ARRANGE -> Component.translatable(hasLayout() ? "mobcounter.inv.arrange_button" : "mobcounter.inv.arrange_none",
					MobCounterConfig.get().gearSet);
			case CONTINUOUS -> Component.translatable(MobCounterConfig.get().craftContinuous
					? "mobcounter.inv.continuous_on" : "mobcounter.inv.continuous_off");
			case TRADE -> Component.translatable("mobcounter.inv.trade_button");
			case FAVOURITE -> Component.translatable("mobcounter.inv.favourite_button");
			case TRADE_FAVOURITES -> Component.translatable("mobcounter.inv.trade_favourites_button");
		};
	}

	/** A mouse click on the screen. True = it hit one of the buttons (vanilla doesn't see the click). */
	public static boolean onClick(AbstractContainerScreen<?> screen, double x, double y, int button) {
		if (OTHER_MOD || screen instanceof CreativeModeInventoryScreen) return false;
		if (CraftHelper.onClick(screen, x, y, button)) return true;
		if (button != 0) return false;
		for (Button b : buttons(screen)) {
			if (!b.hit(x, y)) continue;
			Minecraft mc = Minecraft.getInstance();
			switch (b.kind) {
				case SORT -> sort(mc, screen.getMenu(), b.slots);
				case SAVE -> saveLayout(mc);
				case ARRANGE -> arrange(mc);
				case COLUMNS -> sort(mc, screen.getMenu(), b.slots, Shape.COLUMNS);
				case ROWS -> sort(mc, screen.getMenu(), b.slots, Shape.ROWS);
				case MOVE -> moveAll(screen, !(b.slots.getFirst().container instanceof Inventory), mc.hasShiftDown());
				case LOCK -> SlotLocks.togglePicking();
				case CONTINUOUS -> {
					MobCounterConfig.get().craftContinuous = !MobCounterConfig.get().craftContinuous;
					MobCounterConfig.save();
				}
				case TRADE -> TradeHelper.tradeSelected();
				case FAVOURITE -> TradeHelper.toggleFavourite();
				case TRADE_FAVOURITES -> TradeHelper.tradeFavourites();
			}
			UiCompat.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f);
			return true;
		}
		return SlotLocks.onClick(ContainerCompat.slotAt(screen, x, y), button);
	}

	/**
	 * The mouse wheel over a button: over a sort button it changes the sort order, over the layout buttons the gear
	 * set. True = handled.
	 */
	public static boolean onScroll(AbstractContainerScreen<?> screen, double x, double y, double amount) {
		if (amount == 0) return false;
		for (Button b : buttons(screen)) {
			if (!b.hit(x, y)) continue;
			int step = amount < 0 ? 1 : -1;
			switch (b.kind) {
				case SORT, COLUMNS, ROWS -> {
					MobCounterConfig cfg = MobCounterConfig.get();
					cfg.sortOrder = Math.floorMod(cfg.sortOrder + step, ORDER_ID + 1);
					MobCounterConfig.save();
				}
				case SAVE, ARRANGE -> selectGearSet(Math.floorMod(MobCounterConfig.get().gearSet - 1 + step, GEAR_SETS) + 1);
				default -> { }
			}
			return true;
		}
		return false;
	}

	/** Dragging with the padlock button on locks or unlocks every slot you pass. */
	public static boolean onDrag(AbstractContainerScreen<?> screen, double x, double y) {
		return SlotLocks.onDrag(ContainerCompat.slotAt(screen, x, y));
	}

	public static void onRelease() {
		SlotLocks.onRelease();
	}

	/** Tints every stack of the item under the mouse, so you see where else it is. */
	private static void highlightSame(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (!MobCounterConfig.get().highlightSame) return;
		Slot hovered = ContainerCompat.slotAt(screen, mouseX, mouseY);
		if (hovered == null || !hovered.hasItem()) return;
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		for (Slot s : screen.getMenu().slots) {
			if (s == hovered || !s.isActive() || !same(s.getItem(), hovered.getItem())) continue;
			int x = acc.mobcounter$left() + s.x, y = acc.mobcounter$top() + s.y;
			g.fill(x, y, x + 16, y + 16, 0x4055FFFF);
		}
	}

	// ------------------------------------------------------------------ moving

	/**
	 * Moves items between your inventory and the open container: those the other side already has, or with
	 * {@code everything} all of them. {@code toMe} is the direction. Locked slots stay as they are.
	 */
	static void moveAll(AbstractContainerScreen<?> screen, boolean toMe, boolean everything) {
		Minecraft mc = Minecraft.getInstance();
		AbstractContainerMenu menu = screen.getMenu();
		if (OTHER_MOD || mc.player == null || !menu.getCarried().isEmpty()) return;
		List<Slot> chest = containerSlots(menu);
		if (chest.isEmpty()) return;
		List<Slot> mine = unlocked(playerSlots(menu, MobCounterConfig.get().moveHotbar));
		List<Slot> from = toMe ? chest : mine;
		List<Slot> to = toMe ? unlocked(playerSlots(menu, true)) : chest;
		// What the other side has now: decided first, as it changes while moving.
		List<ItemStack> wanted = new ArrayList<>();
		for (Slot s : toMe ? playerSlots(menu, true) : chest) if (s.hasItem()) wanted.add(s.getItem().copy());
		for (Slot s : from) {
			if (!s.hasItem()) continue;
			if (!everything && wanted.stream().noneMatch(w -> same(w, s.getItem()))) continue;
			moveStack(mc, menu, s, to);
		}
	}

	/** The move keys: into the container if the mouse is over your inventory, out of it if it's over the container. */
	private static void moveUnderMouse(AbstractContainerScreen<?> screen, @Nullable Slot hovered, boolean everything) {
		boolean toMe = hovered != null && !(hovered.container instanceof Inventory);
		moveAll(screen, toMe, everything);
	}

	/** Throws every stack of the item under the mouse on the ground (from the side the mouse is on). */
	static void throwMatching(AbstractContainerScreen<?> screen, @Nullable Slot hovered) {
		Minecraft mc = Minecraft.getInstance();
		if (hovered == null || !hovered.hasItem() || hovered instanceof ResultSlot || !screen.getMenu().getCarried().isEmpty()) return;
		throwMatching(mc, screen.getMenu(), hovered.getItem().copy(), hovered.container instanceof Inventory);
	}

	static void throwMatching(Minecraft mc, AbstractContainerMenu menu, ItemStack what, boolean mine) {
		for (Slot s : menu.slots) {
			if (s instanceof ResultSlot || !s.isActive() || (s.container instanceof Inventory) != mine) continue;
			if (mine && s.getContainerSlot() >= 36) continue; // armour and offhand
			if (same(s.getItem(), what) && !SlotLocks.isLocked(s) && s.mayPickup(mc.player)) {
				click(mc, menu, s, 1, ContainerInput.THROW);
			}
		}
	}

	/** These slots without the locked ones. */
	static List<Slot> unlocked(List<Slot> slots) {
		return slots.stream().filter(s -> !SlotLocks.isLocked(s)).toList();
	}

	/**
	 * Moves a whole stack into {@code targets}: onto part stacks of the same item first, then into empty slots. What
	 * doesn't fit goes back. Returns true if anything moved. Nothing may be on the mouse cursor.
	 */
	static boolean moveStack(Minecraft mc, AbstractContainerMenu menu, Slot from, List<Slot> targets) {
		return moveStack(mc, menu, from, targets, 0);
	}

	/** The same, but {@code keep} items stay in the slot. */
	static boolean moveStack(Minecraft mc, AbstractContainerMenu menu, Slot from, List<Slot> targets, int keep) {
		if (!from.hasItem() || !from.mayPickup(mc.player) || !menu.getCarried().isEmpty()) return false;
		ItemStack stack = from.getItem().copy();
		List<Slot> order = new ArrayList<>();
		for (Slot t : targets) if (t != from && same(t.getItem(), stack) && t.getItem().getCount() < max(t, stack)) order.add(t);
		for (Slot t : targets) if (t != from && !t.hasItem() && t.mayPlace(stack)) order.add(t);
		if (order.isEmpty()) return false;
		click(mc, menu, from, 0, ContainerInput.PICKUP);
		for (int i = 0; i < keep; i++) click(mc, menu, from, 1, ContainerInput.PICKUP);
		for (Slot t : order) {
			if (menu.getCarried().isEmpty()) break;
			click(mc, menu, t, 0, ContainerInput.PICKUP);
		}
		if (!menu.getCarried().isEmpty()) click(mc, menu, from, 0, ContainerInput.PICKUP);
		return from.getItem().getCount() < stack.getCount();
	}

	/** The sort key in an inventory: sorts the part under the mouse (your inventory if the mouse is elsewhere). */
	public static void sortUnderMouse(AbstractContainerScreen<?> screen, double x, double y) {
		sortUnderMouse(screen, x, y, Shape.NORMAL);
	}

	private static void sortUnderMouse(AbstractContainerScreen<?> screen, double x, double y, Shape shape) {
		if (OTHER_MOD || screen instanceof CreativeModeInventoryScreen) return;
		Slot hovered = ContainerCompat.slotAt(screen, x, y);
		List<Slot> chest = containerSlots(screen.getMenu());
		List<Slot> target = hovered != null && chest.contains(hovered) ? chest : playerSlots(screen.getMenu(), MobCounterConfig.get().sortHotbar);
		if (target.size() >= 2) sort(Minecraft.getInstance(), screen.getMenu(), target, shape);
	}

	/**
	 * A key or mouse button pressed in an inventory screen: the sort key sorts the part under the mouse, the layout key puts
	 * items in their saved slots (in your own inventory). True = it was one of them.
	 */
	public static boolean onKey(AbstractContainerScreen<?> screen, InputConstants.Key key) {
		if (OTHER_MOD || screen instanceof CreativeModeInventoryScreen) return false;
		Minecraft mc = Minecraft.getInstance();
		double x = mc.mouseHandler.getScaledXPos(mc.getWindow()), y = mc.mouseHandler.getScaledYPos(mc.getWindow());
		if (KeyCombos.pressedInInventory(MobCounterClient.sortKey, key)) {
			sortUnderMouse(screen, x, y);
			return true;
		}
		if (KeyCombos.pressedInInventory(MobCounterClient.sortColumnsKey, key)) {
			sortUnderMouse(screen, x, y, Shape.COLUMNS);
			return true;
		}
		if (KeyCombos.pressedInInventory(MobCounterClient.sortRowsKey, key)) {
			sortUnderMouse(screen, x, y, Shape.ROWS);
			return true;
		}
		Slot hovered = ContainerCompat.slotAt(screen, x, y);
		if (KeyCombos.pressedInInventory(MobCounterClient.moveMatchingKey, key)) {
			moveUnderMouse(screen, hovered, false);
			return true;
		}
		if (KeyCombos.pressedInInventory(MobCounterClient.moveAllKey, key)) {
			moveUnderMouse(screen, hovered, true);
			return true;
		}
		if (KeyCombos.pressedInInventory(MobCounterClient.throwKey, key)) {
			throwMatching(screen, hovered);
			return true;
		}
		if (KeyCombos.pressedInInventory(MobCounterClient.lockKey, key)) return KeyCombos.repeating() || SlotLocks.toggle(hovered);
		if (KeyCombos.pressedInInventory(MobCounterClient.craftAllKey, key)) return CraftHelper.craftCurrent(screen.getMenu(), mc.hasAltDown());
		if (screen instanceof InventoryScreen) {
			if (KeyCombos.pressedInInventory(MobCounterClient.layoutKey, key)) {
				arrange(mc);
				return true;
			}
			if (KeyCombos.pressedInInventory(MobCounterClient.nextGearKey, key)) {
				nextGearSet(mc);
				return true;
			}
			for (int i = 0; i < MobCounterClient.GEAR_KEYS.length; i++) {
				if (!KeyCombos.pressedInInventory(MobCounterClient.GEAR_KEYS[i], key)) continue;
				putOnGearSet(mc, i + 1);
				return true;
			}
		}
		return false;
	}

	/** The sort key with no screen open: sorts your inventory. */
	public static void sortOwnInventory(Minecraft mc) {
		if (mc.player == null || mc.player.containerMenu != mc.player.inventoryMenu) return;
		sortOwnInventory(mc, Shape.NORMAL);
	}

	static void sortOwnInventory(Minecraft mc, Shape shape) {
		if (OTHER_MOD || mc.player == null || mc.player.containerMenu != mc.player.inventoryMenu) return;
		sort(mc, mc.player.inventoryMenu, playerSlots(mc.player.inventoryMenu, MobCounterConfig.get().sortHotbar), shape);
	}

	// ------------------------------------------------------------------ which slots

	/** The container's own slots, for storage containers only (not furnaces, crafting tables, horses...). */
	static List<Slot> containerSlots(AbstractContainerMenu menu) {
		List<Slot> out = new ArrayList<>();
		if (!(menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu || menu instanceof DispenserMenu || menu instanceof HopperMenu)) {
			return out;
		}
		for (Slot s : menu.slots) {
			if (!(s.container instanceof Inventory) && !(s instanceof ResultSlot) && s.isActive()) out.add(s);
		}
		return out;
	}

	/** Your 27 main inventory slots (and the hotbar too if {@code hotbar}), in reading order. */
	static List<Slot> playerSlots(AbstractContainerMenu menu, boolean hotbar) {
		List<Slot> main = new ArrayList<>(), bar = new ArrayList<>();
		for (Slot s : menu.slots) {
			if (!(s.container instanceof Inventory) || !s.isActive()) continue;
			int i = s.getContainerSlot();
			if (i >= 9 && i < 36) main.add(s);
			else if (hotbar && i < 9) bar.add(s);
		}
		main.sort(Comparator.comparingInt(Slot::getContainerSlot));
		bar.sort(Comparator.comparingInt(Slot::getContainerSlot));
		main.addAll(bar);
		return main;
	}

	private static int minY(List<Slot> slots) {
		int y = Integer.MAX_VALUE;
		for (Slot s : slots) y = Math.min(y, s.y);
		return y;
	}

	private static int maxX(List<Slot> slots) {
		int x = Integer.MIN_VALUE;
		for (Slot s : slots) x = Math.max(x, s.x);
		return x;
	}

	// ------------------------------------------------------------------ sorting

	static void click(Minecraft mc, AbstractContainerMenu menu, Slot slot, int button, ContainerInput input) {
		mc.gameMode.handleContainerInput(menu.containerId, slot.index, button, input, mc.player);
	}

	static boolean same(ItemStack a, ItemStack b) {
		return !a.isEmpty() && !b.isEmpty() && ItemStack.isSameItemSameComponents(a, b);
	}

	static int max(Slot slot, ItemStack stack) {
		return Math.min(stack.getMaxStackSize(), slot.getMaxStackSize(stack));
	}

	/**
	 * Sorts {@code slots}: same items are merged into full stacks, then the stacks are put in order (by the sort
	 * order setting) from the first slot on, empty slots last. Only works with nothing on the mouse cursor.
	 * Returns false if nothing could be done.
	 */
	static boolean sort(Minecraft mc, AbstractContainerMenu menu, List<Slot> allSlots) {
		return sort(mc, menu, allSlots, Shape.NORMAL);
	}

	/** The same, with each kind of item in its own column or row if {@code shape} says so. */
	static boolean sort(Minecraft mc, AbstractContainerMenu menu, List<Slot> allSlots, Shape shape) {
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null || player.containerMenu != menu || !menu.getCarried().isEmpty()) return false;
		// Slots that can't be changed (locked by you or by the server) are left out.
		List<Slot> slots = new ArrayList<>();
		for (Slot s : allSlots) if (!SlotLocks.isLocked(s) && (!s.hasItem() || s.mayPickup(player))) slots.add(s);
		if (slots.size() < 2) return false;
		if (MobCounterConfig.get().sortRestock && !MobCounterConfig.get().sortHotbar && slots.getFirst().container instanceof Inventory) {
			if (!restockHotbar(mc, menu, slots)) return false;
		}

		// 1. Merge: fill each part stack from later stacks of the same item.
		for (int i = 0; i < slots.size(); i++) {
			Slot a = slots.get(i);
			for (int j = i + 1; j < slots.size(); j++) {
				ItemStack sa = a.getItem();
				if (sa.isEmpty() || sa.getCount() >= max(a, sa)) break;
				Slot b = slots.get(j);
				if (!same(sa, b.getItem())) continue;
				click(mc, menu, b, 0, ContainerInput.PICKUP);
				click(mc, menu, a, 0, ContainerInput.PICKUP);
				if (!menu.getCarried().isEmpty()) click(mc, menu, b, 0, ContainerInput.PICKUP);
				if (!menu.getCarried().isEmpty()) return false; // the server disagreed: stop, don't make a mess
			}
		}

		// 2. Order: work out the wanted order of the stacks, then swap each into place.
		List<ItemStack> wanted = new ArrayList<>();
		for (Slot s : slots) if (s.hasItem()) wanted.add(s.getItem().copy());
		wanted.sort(comparator(MobCounterConfig.get().sortOrder, wanted));
		if (shape != Shape.NORMAL) slots = inLines(slots, wanted, shape);
		for (int p = 0; p < wanted.size(); p++) {
			Slot at = slots.get(p);
			ItemStack want = wanted.get(p);
			if (same(at.getItem(), want)) continue;
			Slot from = null;
			for (int q = p + 1; q < slots.size(); q++) {
				if (same(slots.get(q).getItem(), want)) {
					from = slots.get(q);
					break;
				}
			}
			if (from == null) continue;
			if (at.hasItem() && (isBundle(want) || isBundle(at.getItem()))) {
				// A click with an item on a bundle (or the other way round) puts it inside, so trade places another way.
				swapThroughHotbar(mc, menu, from, at);
				continue;
			}
			click(mc, menu, from, 0, ContainerInput.PICKUP); // pick the wanted stack up
			click(mc, menu, at, 0, ContainerInput.PICKUP);   // put it here (picks up what was here, if anything)
			if (!menu.getCarried().isEmpty()) click(mc, menu, from, 0, ContainerInput.PICKUP); // that goes where it came from
			if (!menu.getCarried().isEmpty()) return false;
		}

		// 3. Within each run of the same item, the one part stack goes last.
		int i = 0;
		while (i < slots.size()) {
			ItemStack first = slots.get(i).getItem();
			int end = i + 1;
			while (end < slots.size() && same(slots.get(end).getItem(), first)) end++;
			Slot last = slots.get(end - 1);
			for (int k = i; k < end - 1 && !first.isEmpty(); k++) {
				Slot part = slots.get(k);
				if (part.getItem().getCount() >= max(part, part.getItem()) || last.getItem().getCount() < max(last, last.getItem())) continue;
				click(mc, menu, last, 0, ContainerInput.PICKUP); // the full last stack
				click(mc, menu, part, 0, ContainerInput.PICKUP); // fills the part stack
				click(mc, menu, last, 0, ContainerInput.PICKUP); // the rest goes last
				break;
			}
			i = end;
		}
		return true;
	}

	private static boolean isBundle(ItemStack stack) {
		return stack.has(DataComponents.BUNDLE_CONTENTS);
	}

	/** Two slots trade places with three "press 1-9 over a slot" clicks; the hotbar slot used ends up as it was. */
	private static void swapThroughHotbar(Minecraft mc, AbstractContainerMenu menu, Slot a, Slot b) {
		Inventory inv = mc.player.getInventory();
		for (int h = 0; h < 9; h++) {
			ItemStack there = inv.getItem(h);
			if (isHotbar(a, h) || isHotbar(b, h) || !there.isEmpty() && !(a.mayPlace(there) && b.mayPlace(there))) continue;
			click(mc, menu, a, h, ContainerInput.SWAP);
			click(mc, menu, b, h, ContainerInput.SWAP);
			click(mc, menu, a, h, ContainerInput.SWAP);
			return;
		}
	}

	private static boolean isHotbar(Slot slot, int h) {
		return slot.container instanceof Inventory && slot.getContainerSlot() == h;
	}

	/** Fills part stacks in the hotbar from {@code slots}. False if something went wrong. */
	private static boolean restockHotbar(Minecraft mc, AbstractContainerMenu menu, List<Slot> slots) {
		for (Slot bar : playerSlots(menu, true)) {
			if (bar.getContainerSlot() >= 9 || SlotLocks.isLocked(bar)) continue;
			for (Slot s : slots) {
				ItemStack in = bar.getItem();
				if (in.isEmpty() || in.getCount() >= max(bar, in)) break;
				if (!same(in, s.getItem())) continue;
				click(mc, menu, s, 0, ContainerInput.PICKUP);
				click(mc, menu, bar, 0, ContainerInput.PICKUP);
				if (!menu.getCarried().isEmpty()) click(mc, menu, s, 0, ContainerInput.PICKUP);
				if (!menu.getCarried().isEmpty()) return false;
			}
		}
		return true;
	}

	/**
	 * The slots in the order the {@code wanted} stacks go into them, so each kind has its own column or row; the
	 * slots that stay empty come last. If the kinds don't fit like that, the slots are returned as they are.
	 */
	private static List<Slot> inLines(List<Slot> slots, List<ItemStack> wanted, Shape shape) {
		Map<Integer, List<Slot>> byLine = new TreeMap<>();
		for (Slot s : slots) byLine.computeIfAbsent(shape == Shape.ROWS ? s.y : s.x, k -> new ArrayList<>()).add(s);
		List<List<Slot>> lines = new ArrayList<>(byLine.values());
		for (List<Slot> line : lines) line.sort(Comparator.comparingInt(s -> shape == Shape.ROWS ? s.x : s.y));
		List<Integer> counts = new ArrayList<>();
		for (int i = 0; i < wanted.size(); i++) {
			if (i > 0 && same(wanted.get(i - 1), wanted.get(i))) counts.set(counts.size() - 1, counts.getLast() + 1);
			else counts.add(1);
		}
		int[][][] places = LineLayout.place(lines.stream().mapToInt(List::size).toArray(),
				counts.stream().mapToInt(Integer::intValue).toArray());
		if (places == null) return slots;
		Set<Slot> out = new LinkedHashSet<>();
		for (int[][] kind : places) for (int[] at : kind) out.add(lines.get(at[0]).get(at[1]));
		out.addAll(slots);
		return new ArrayList<>(out);
	}

	/** The order stacks are sorted in. Same items always end up next to each other. */
	static Comparator<ItemStack> comparator(int order, List<ItemStack> stacks) {
		Comparator<ItemStack> byType = Comparator.comparingInt(s -> BuiltInRegistries.ITEM.getId(s.getItem()));
		Comparator<ItemStack> byName = Comparator.comparing(s -> s.getHoverName().getString().toLowerCase(Locale.ROOT));
		Comparator<ItemStack> byParts = Comparator.comparing(s -> s.getComponentsPatch().toString());
		Comparator<ItemStack> byCount = Comparator.<ItemStack>comparingInt(ItemStack::getCount).reversed();
		return switch (order) {
			case ORDER_NAME -> byName.thenComparing(byType).thenComparing(byParts).thenComparing(byCount);
			case ORDER_ID -> Comparator.<ItemStack, String>comparing(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString())
					.thenComparing(byParts).thenComparing(byCount);
			case ORDER_AMOUNT -> {
				// Most of an item (all its stacks together) first.
				Map<String, Integer> totals = new LinkedHashMap<>();
				for (ItemStack s : stacks) totals.merge(key(s), s.getCount(), Integer::sum);
				yield Comparator.<ItemStack>comparingInt(s -> -totals.getOrDefault(key(s), 0))
						.thenComparing(byType).thenComparing(byParts).thenComparing(byCount);
			}
			default -> byType.thenComparing(byName).thenComparing(byParts).thenComparing(byCount);
		};
	}

	private static String key(ItemStack s) {
		return BuiltInRegistries.ITEM.getKey(s.getItem()) + s.getComponentsPatch().toString();
	}

	// ------------------------------------------------------------------ saved layout

	static boolean hasLayout() {
		return !MobCounterConfig.get().inventoryLayout.isEmpty();
	}

	/** Saves which item is in each hotbar slot, armour slot and the offhand. */
	public static void saveLayout(Minecraft mc) {
		if (mc.player == null) return;
		Inventory inv = mc.player.getInventory();
		Map<String, String> layout = new LinkedHashMap<>();
		for (int slot : LAYOUT_SLOTS) {
			ItemStack stack = inv.getItem(slot);
			if (!stack.isEmpty()) layout.put(String.valueOf(slot), BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
		}
		MobCounterConfig cfg = MobCounterConfig.get();
		cfg.inventoryLayout = layout;
		cfg.gearSets.put(String.valueOf(cfg.gearSet), new LinkedHashMap<>(layout));
		MobCounterConfig.save();
		mc.player.sendOverlayMessage(Component.translatable("mobcounter.msg.layout_saved", layout.size()));
	}

	/** Makes gear set {@code n} the one the layout buttons save and put back. */
	static void selectGearSet(int n) {
		MobCounterConfig cfg = MobCounterConfig.get();
		if (n == cfg.gearSet) return;
		// The current layout belongs to the current set (older versions only had that one).
		if (cfg.inventoryLayout.isEmpty()) cfg.gearSets.remove(String.valueOf(cfg.gearSet));
		else cfg.gearSets.put(String.valueOf(cfg.gearSet), cfg.inventoryLayout);
		cfg.gearSet = n;
		cfg.inventoryLayout = new LinkedHashMap<>(cfg.gearSets.getOrDefault(String.valueOf(n), Map.of()));
		MobCounterConfig.save();
	}

	/** Selects gear set {@code n} and puts its items in their slots. */
	static void putOnGearSet(Minecraft mc, int n) {
		if (OTHER_MOD) return;
		selectGearSet(n);
		arrange(mc);
	}

	/** Puts on the next gear set that has something saved. */
	static void nextGearSet(Minecraft mc) {
		MobCounterConfig cfg = MobCounterConfig.get();
		for (int i = 1; i < GEAR_SETS; i++) {
			int n = (cfg.gearSet - 1 + i) % GEAR_SETS + 1;
			Map<String, String> set = cfg.gearSets.get(String.valueOf(n));
			if (set == null || set.isEmpty()) continue;
			putOnGearSet(mc, n);
			return;
		}
		arrange(mc);
	}

	/** The saved item for a slot of your inventory, or null if that slot is free in the layout. */
	static @Nullable Item savedItem(int slot) {
		String id = MobCounterConfig.get().inventoryLayout.get(String.valueOf(slot));
		Identifier key = id == null ? null : Identifier.tryParse(id);
		if (key == null) return null;
		Item item = BuiltInRegistries.ITEM.getValue(key);
		return item == Items.AIR ? null : item;
	}

	/**
	 * What an item is used for, so a similar one can stand in: "pickaxe", "food", "armor_head"... or null for
	 * items that only the same item can replace (blocks, bows, ender pearls...).
	 */
	static @Nullable String kind(ItemStack stack) {
		if (stack.isEmpty()) return null;
		if (stack.is(ItemTags.SWORDS)) return "sword";
		if (stack.is(ItemTags.PICKAXES)) return "pickaxe";
		if (stack.is(ItemTags.AXES)) return "axe";
		if (stack.is(ItemTags.SHOVELS)) return "shovel";
		if (stack.is(ItemTags.HOES)) return "hoe";
		if (stack.is(ItemTags.SPEARS)) return "spear";
		if (stack.is(ItemTags.HEAD_ARMOR)) return "armor_head";
		if (stack.is(ItemTags.CHEST_ARMOR)) return "armor_chest";
		if (stack.is(ItemTags.LEG_ARMOR)) return "armor_legs";
		if (stack.is(ItemTags.FOOT_ARMOR)) return "armor_feet";
		if (stack.has(DataComponents.FOOD)) return "food";
		return null;
	}

	/** How good a stand-in is: enchanted, tougher (better material) and less worn first; bigger stacks first. */
	static int quality(ItemStack s) {
		int score = s.isEnchanted() ? 100_000 : 0;
		if (s.isDamageableItem()) {
			score += Math.min(s.getMaxDamage(), 5000) * 10;
			score += (s.getMaxDamage() - s.getDamageValue()) * 1000 / Math.max(1, s.getMaxDamage());
		}
		var food = s.get(DataComponents.FOOD);
		if (food != null) score += food.nutrition() * 100;
		return score + s.getCount();
	}

	/** The slot of the player's own inventory screen that shows container slot {@code i} of the inventory. */
	static @Nullable Slot menuSlot(InventoryMenu menu, Inventory inv, int i) {
		for (Slot s : menu.slots) if (s.container == inv && s.getContainerSlot() == i) return s;
		return null;
	}

	/**
	 * Puts the saved items back in their slots: first every slot whose exact item you have, then (if similar
	 * items are allowed) the rest with a similar item. Works in your own inventory or with no screen open.
	 * Returns how many slots were filled or changed, or -1 if it couldn't run.
	 */
	public static int arrange(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null) return -1;
		InventoryMenu menu = player.inventoryMenu;
		if (player.containerMenu != menu || !menu.getCarried().isEmpty()) return -1;
		if (!hasLayout()) {
			player.sendOverlayMessage(Component.translatable("mobcounter.inv.arrange_none", MobCounterConfig.get().gearSet));
			return -1;
		}
		Inventory inv = player.getInventory();
		boolean[] done = new boolean[41];
		for (int i = 0; i < 36; i++) done[i] = SlotLocks.isLocked(i); // locked slots are neither filled nor taken from
		int moved = 0;
		boolean similar = MobCounterConfig.get().layoutSimilar;
		if (similar) {
			// A slot that already holds a similar item keeps it (so another slot doesn't take it away).
			for (int target : LAYOUT_SLOTS) {
				Item item = savedItem(target);
				String kind = item == null ? null : kind(item.getDefaultInstance());
				ItemStack now = inv.getItem(target);
				if (!done[target] && kind != null && !now.is(item) && kind.equals(kind(now)) && !hasExact(inv, item, target)) done[target] = true;
			}
		}
		for (int pass = 0; pass < (similar ? 2 : 1); pass++) {
			for (int target : LAYOUT_SLOTS) {
				if (done[target]) continue;
				Item item = savedItem(target);
				if (item == null) continue;
				ItemStack now = inv.getItem(target);
				if (now.is(item)) {
					done[target] = true;
					continue;
				}
				String kind = kind(item.getDefaultInstance());
				if (pass == 1 && (kind == null || kind.equals(kind(now)))) continue;
				// Find the best stack for this slot that isn't already in its own saved slot.
				int best = -1, bestScore = Integer.MIN_VALUE;
				for (int i = 0; i < 41; i++) {
					if (i == target || done[i]) continue;
					ItemStack s = inv.getItem(i);
					boolean ok = pass == 0 ? s.is(item) : kind.equals(kind(s));
					if (!ok) continue;
					// Don't take an item out of the slot it is saved for (its own pass will lock it).
					Item own = savedItem(i);
					if (own != null && s.is(own)) continue;
					int score = quality(s);
					if (score > bestScore) {
						bestScore = score;
						best = i;
					}
				}
				if (best < 0) continue;
				if (move(mc, menu, inv, best, target)) {
					moved++;
					done[target] = true;
				}
			}
		}
		player.sendOverlayMessage(Component.translatable(moved == 0 ? "mobcounter.msg.layout_nothing" : "mobcounter.msg.layout_done", moved));
		return moved;
	}

	/** True if the exact item is somewhere in the inventory where it can be taken from (not in its own saved slot). */
	private static boolean hasExact(Inventory inv, Item item, int target) {
		for (int i = 0; i < 41; i++) {
			if (i == target || SlotLocks.isLocked(i)) continue;
			ItemStack s = inv.getItem(i);
			Item own = savedItem(i);
			if (s.is(item) && !(own != null && s.is(own))) return true;
		}
		return false;
	}

	/** Moves the stack in inventory slot {@code from} into slot {@code to}; what was there goes to {@code from}. */
	private static boolean move(Minecraft mc, InventoryMenu menu, Inventory inv, int from, int to) {
		Slot a = menuSlot(menu, inv, from), b = menuSlot(menu, inv, to);
		if (a == null || b == null) return false;
		ItemStack wanted = a.getItem().copy();
		if (to < 9 || to == Inventory.SLOT_OFFHAND) {
			// Hotbar and offhand: one "swap" click, like pressing 1-9 or F over the item.
			click(mc, menu, a, to == Inventory.SLOT_OFFHAND ? 40 : to, ContainerInput.SWAP);
		} else {
			click(mc, menu, a, 0, ContainerInput.PICKUP);
			click(mc, menu, b, 0, ContainerInput.PICKUP);
			if (!menu.getCarried().isEmpty()) click(mc, menu, a, 0, ContainerInput.PICKUP);
			if (!menu.getCarried().isEmpty()) {
				// Couldn't place it (e.g. a cursed armour piece in the way): put it back anywhere.
				click(mc, menu, a, 0, ContainerInput.PICKUP);
			}
		}
		return ItemStack.isSameItemSameComponents(inv.getItem(to), wanted);
	}
}
