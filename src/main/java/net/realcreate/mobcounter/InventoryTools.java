package net.realcreate.mobcounter;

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
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.InventoryMenu;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Inventory sorting and the saved inventory layout.
 * <ul>
 * <li><b>Sort:</b> a small button above a chest (barrel, shulker box, ender chest, dispenser, hopper) and above
 * your own inventory. Same items are put together into full stacks, then ordered. Done with normal slot clicks,
 * so it works on any server.</li>
 * <li><b>Saved layout:</b> in your own inventory, one button saves where your hotbar items, armour and offhand
 * item are; another puts them back there (pulling them from anywhere in your inventory). If the exact item is
 * gone, a similar one is used: another pickaxe, sword, food, helmet...</li>
 * </ul>
 * The buttons are drawn and clicked here (not real widgets), so they follow the inventory when the recipe book
 * moves it. Hidden if Inventory Profiles Next is installed (it has its own buttons in the same place).
 */
public final class InventoryTools {
	/** sortOrder values. */
	public static final int ORDER_TYPE = 0, ORDER_NAME = 1, ORDER_AMOUNT = 2;
	/** Container slots of your inventory the layout covers: hotbar 0-8, armour 36-39 (feet..head), offhand 40. */
	static final int[] LAYOUT_SLOTS = {39, 38, 37, 36, 40, 0, 1, 2, 3, 4, 5, 6, 7, 8};

	private static final boolean OTHER_MOD = FabricLoader.getInstance().isModLoaded("inventoryprofilesnext");
	private static final int SIZE = 10;

	private enum Kind { SORT, SAVE, ARRANGE }

	/** A button on screen: what it does, where it is, and the slots it sorts (for SORT). */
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
			"##    ##",
			"########",
			" ###### ",
			" ###### ",
			" ###### ",
			" ###### ",
			" ###### ",
			"        "};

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
		if (cfg.sortButtons) {
			List<Slot> chest = containerSlots(screen.getMenu());
			if (!chest.isEmpty()) {
				int right = left + acc.mobcounter$imageWidth() - 7;
				out.add(new Button(Kind.SORT, right - SIZE, top + minY(chest) - 12, chest));
			}
		}
		List<Slot> mine = playerSlots(screen.getMenu(), cfg.sortHotbar);
		if (mine.size() < 27) return out;
		int right = left + maxX(mine) + 17;
		int y = top + minY(mine) - 12;
		if (cfg.sortButtons) out.add(new Button(Kind.SORT, right - SIZE, y, mine));
		if (cfg.layoutButtons && screen instanceof InventoryScreen) {
			// Left of the sort button; still right of the recipe book button.
			int x = right - SIZE - (cfg.sortButtons ? SIZE + 2 : 0);
			out.add(new Button(Kind.ARRANGE, x, y, List.of()));
			out.add(new Button(Kind.SAVE, x - SIZE - 2, y, List.of()));
		}
		return out;
	}

	/** Middle of the container's sort button on screen (used by the game test to click it with the mouse). */
	static double[] sortButtonCenter(AbstractContainerScreen<?> screen) {
		Button b = buttons(screen).getFirst();
		return new double[]{b.x + SIZE / 2.0, b.y + SIZE / 2.0};
	}

	/** Draws the buttons (called after the screen's slots are drawn). */
	public static void extract(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY) {
		for (Button b : buttons(screen)) {
			boolean hover = b.hit(mouseX, mouseY);
			boolean usable = b.kind != Kind.ARRANGE || hasLayout();
			g.fill(b.x, b.y, b.x + SIZE, b.y + SIZE, hover ? 0xFFFFFFFF : 0xFF373737);
			g.fill(b.x + 1, b.y + 1, b.x + SIZE - 1, b.y + SIZE - 1, hover ? 0xFF7A8CC0 : 0xFF8B8B8B);
			String[] icon = switch (b.kind) {
				case SORT -> ICON_SORT;
				case SAVE -> ICON_SAVE;
				case ARRANGE -> ICON_ARRANGE;
			};
			int colour = usable ? 0xFFFFFFFF : 0xFFC6C6C6;
			for (int r = 0; r < 8; r++) {
				for (int c = 0; c < 8; c++) {
					if (icon[r].charAt(c) == '#') g.fill(b.x + 1 + c, b.y + 1 + r, b.x + 2 + c, b.y + 2 + r, colour);
				}
			}
			if (hover) g.setTooltipForNextFrame(tooltip(b), mouseX, mouseY);
		}
	}

	private static Component tooltip(Button b) {
		return switch (b.kind) {
			case SORT -> Component.translatable("mobcounter.inv.sort_button",
					Component.translatable("mobcounter.inv.order." + MobCounterConfig.get().sortOrder));
			case SAVE -> Component.translatable("mobcounter.inv.save_button");
			case ARRANGE -> Component.translatable(hasLayout() ? "mobcounter.inv.arrange_button" : "mobcounter.inv.arrange_none");
		};
	}

	/** A mouse click on the screen. True = it hit one of the buttons (vanilla doesn't see the click). */
	public static boolean onClick(AbstractContainerScreen<?> screen, double x, double y, int button) {
		if (button != 0) return false;
		for (Button b : buttons(screen)) {
			if (!b.hit(x, y)) continue;
			Minecraft mc = Minecraft.getInstance();
			switch (b.kind) {
				case SORT -> sort(mc, screen.getMenu(), b.slots);
				case SAVE -> saveLayout(mc);
				case ARRANGE -> arrange(mc);
			}
			UiCompat.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f);
			return true;
		}
		return false;
	}

	/** The sort key in an inventory: sorts the part under the mouse (your inventory if the mouse is elsewhere). */
	public static void sortUnderMouse(AbstractContainerScreen<?> screen, double x, double y) {
		if (OTHER_MOD || screen instanceof CreativeModeInventoryScreen) return;
		Slot hovered = ContainerCompat.slotAt(screen, x, y);
		List<Slot> chest = containerSlots(screen.getMenu());
		List<Slot> target = hovered != null && chest.contains(hovered) ? chest : playerSlots(screen.getMenu(), MobCounterConfig.get().sortHotbar);
		if (target.size() >= 2) sort(Minecraft.getInstance(), screen.getMenu(), target);
	}

	/**
	 * A key pressed in an inventory screen: the sort key sorts the part under the mouse, the layout key puts
	 * items in their saved slots (in your own inventory). True = it was one of them.
	 */
	public static boolean onKey(AbstractContainerScreen<?> screen, net.minecraft.client.input.KeyEvent event) {
		if (OTHER_MOD || screen instanceof CreativeModeInventoryScreen) return false;
		if (!MobCounterClient.sortKey.isUnbound() && MobCounterClient.sortKey.matches(event)) {
			Minecraft mc = Minecraft.getInstance();
			sortUnderMouse(screen, mc.mouseHandler.getScaledXPos(mc.getWindow()), mc.mouseHandler.getScaledYPos(mc.getWindow()));
			return true;
		}
		if (screen instanceof InventoryScreen && !MobCounterClient.layoutKey.isUnbound() && MobCounterClient.layoutKey.matches(event)) {
			arrange(Minecraft.getInstance());
			return true;
		}
		return false;
	}

	/** The sort key with no screen open: sorts your inventory. */
	public static void sortOwnInventory(Minecraft mc) {
		if (mc.player == null || mc.player.containerMenu != mc.player.inventoryMenu) return;
		sort(mc, mc.player.inventoryMenu, playerSlots(mc.player.inventoryMenu, MobCounterConfig.get().sortHotbar));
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

	private static void click(Minecraft mc, AbstractContainerMenu menu, Slot slot, int button, ContainerInput input) {
		mc.gameMode.handleContainerInput(menu.containerId, slot.index, button, input, mc.player);
	}

	private static boolean same(ItemStack a, ItemStack b) {
		return !a.isEmpty() && !b.isEmpty() && ItemStack.isSameItemSameComponents(a, b);
	}

	private static int max(Slot slot, ItemStack stack) {
		return Math.min(stack.getMaxStackSize(), slot.getMaxStackSize(stack));
	}

	/**
	 * Sorts {@code slots}: same items are merged into full stacks, then the stacks are put in order (by the sort
	 * order setting) from the first slot on, empty slots last. Only works with nothing on the mouse cursor.
	 * Returns false if nothing could be done.
	 */
	static boolean sort(Minecraft mc, AbstractContainerMenu menu, List<Slot> allSlots) {
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null || player.containerMenu != menu || !menu.getCarried().isEmpty()) return false;
		// Slots that can't be changed (e.g. locked by the server) are left out.
		List<Slot> slots = new ArrayList<>();
		for (Slot s : allSlots) if (!s.hasItem() || s.mayPickup(player)) slots.add(s);
		if (slots.size() < 2) return false;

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

	/** The order stacks are sorted in. Same items always end up next to each other. */
	static Comparator<ItemStack> comparator(int order, List<ItemStack> stacks) {
		Comparator<ItemStack> byType = Comparator.comparingInt(s -> BuiltInRegistries.ITEM.getId(s.getItem()));
		Comparator<ItemStack> byName = Comparator.comparing(s -> s.getHoverName().getString().toLowerCase(Locale.ROOT));
		Comparator<ItemStack> byParts = Comparator.comparing(s -> s.getComponentsPatch().toString());
		Comparator<ItemStack> byCount = Comparator.<ItemStack>comparingInt(ItemStack::getCount).reversed();
		return switch (order) {
			case ORDER_NAME -> byName.thenComparing(byType).thenComparing(byParts).thenComparing(byCount);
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
		MobCounterConfig.get().inventoryLayout = layout;
		MobCounterConfig.save();
		mc.player.sendOverlayMessage(Component.translatable("mobcounter.msg.layout_saved", layout.size()));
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
	private static int quality(ItemStack s) {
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
	private static @Nullable Slot menuSlot(InventoryMenu menu, Inventory inv, int i) {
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
			player.sendOverlayMessage(Component.translatable("mobcounter.inv.arrange_none"));
			return -1;
		}
		Inventory inv = player.getInventory();
		boolean[] done = new boolean[41];
		int moved = 0;
		boolean similar = MobCounterConfig.get().layoutSimilar;
		if (similar) {
			// A slot that already holds a similar item keeps it (so another slot doesn't take it away).
			for (int target : LAYOUT_SLOTS) {
				Item item = savedItem(target);
				String kind = item == null ? null : kind(item.getDefaultInstance());
				ItemStack now = inv.getItem(target);
				if (kind != null && !now.is(item) && kind.equals(kind(now)) && !hasExact(inv, item, target)) done[target] = true;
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
			if (i == target) continue;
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
