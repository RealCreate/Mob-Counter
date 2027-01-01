package net.realcreate.mobcounter;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.realcreate.mobcounter.mixin.ContainerScreenAccessor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Mouse Tweaks, built in (works like Mouse Tweaks by Ivan Molodetskikh / YaLTeR, BSD-3-Clause; written anew
 * for Mob Counter). In any inventory screen except the creative one:
 * <ul>
 * <li><b>RMB Tweak:</b> holding items, hold right-click and move over slots: one item goes into each slot
 * at once (vanilla only spreads them when you let go).</li>
 * <li><b>LMB Tweak With Item:</b> hold left-click on a stack (or while holding items) and move over slots with the
 * same item: they are picked up onto your stack. With Shift held, those slots are shift-clicked instead.</li>
 * <li><b>LMB Tweak Without Item:</b> with nothing held, hold Shift and left-click, and move over slots: each
 * one is shift-clicked (moved to the other inventory).</li>
 * <li><b>Wheel Tweak:</b> scroll over a stack to move items one at a time: down pushes them into the other
 * inventory, up pulls matching items from it (direction, order and amount can be changed).</li>
 * </ul>
 * Switched off if the real Mouse Tweaks mod is installed, so the two don't both act on one click.
 */
public final class MouseTweaks {
	/** mtWheelOrder values, mtScrollDirection values and mtScrollScaling values (same as Mouse Tweaks). */
	public static final int FIRST_TO_LAST = 0, LAST_TO_FIRST = 1;
	public static final int DIR_NORMAL = 0, DIR_INVERTED = 1, DIR_POSITION = 2, DIR_POSITION_INVERTED = 3;
	public static final int SCALE_PROPORTIONAL = 0, SCALE_ALWAYS_ONE = 1;

	private static final boolean OTHER_MOD = FabricLoader.getInstance().isModLoaded("mousetweaks");

	private static boolean rmbDrag, lmbItemDrag, lmbEmptyDrag, tookOver;
	/** The drag started with items on the mouse: vanilla would put the collected stack down when you let go. */
	private static boolean heldAtStart;
	private static @Nullable Slot lastSlot;
	private static double scrolled;

	private MouseTweaks() {}

	/** True if the separate Mouse Tweaks mod is installed (then this one stays off). */
	public static boolean otherModInstalled() {
		return OTHER_MOD;
	}

	private static boolean works(AbstractContainerScreen<?> screen) {
		return !OTHER_MOD && !(screen instanceof CreativeModeInventoryScreen) && Minecraft.getInstance().player != null;
	}

	private static ContainerScreenAccessor acc(AbstractContainerScreen<?> screen) {
		return (ContainerScreenAccessor) screen;
	}

	private static void click(AbstractContainerScreen<?> screen, Slot slot, int button, ContainerInput input) {
		ContainerCompat.click(screen, slot, button, input);
	}

	private static boolean shift() {
		return Minecraft.getInstance().hasShiftDown();
	}

	/** The button as inventory clicks count them, the same in every version: 0 left, 1 right, 2 middle, -1 any other. */
	public static int slotButton(MouseButtonEvent event) {
		return Ui.isLeftClick(event) ? 0 : Ui.isRightClick(event) ? 1 : Ui.isMiddleClick(event) ? 2 : -1;
	}

	/** Mouse button pressed. True = handled here (vanilla doesn't see it). */
	public static boolean onClick(AbstractContainerScreen<?> screen, double x, double y, int button) {
		rmbDrag = lmbItemDrag = lmbEmptyDrag = tookOver = heldAtStart = false;
		lastSlot = null;
		if (!works(screen)) return false;
		MobCounterConfig cfg = MobCounterConfig.get();
		Slot slot = ContainerCompat.slotAt(screen, x, y);
		ItemStack carried = screen.getMenu().getCarried();
		if (button == 1 && cfg.mtRmb && !carried.isEmpty() && slot != null && canPlaceOne(slot, carried)) {
			click(screen, slot, 1, ContainerInput.PICKUP);
			rmbDrag = true;
			lastSlot = slot;
			return true;
		}
		if (button == 0 && slot != null) {
			if (!carried.isEmpty() && cfg.mtLmbItem) {
				lmbItemDrag = heldAtStart = true;
				lastSlot = slot;
			} else if (carried.isEmpty() && shift()) {
				lmbEmptyDrag = cfg.mtLmbEmpty;
				lastSlot = slot;
			} else if (carried.isEmpty() && cfg.mtLmbItem) {
				lmbItemDrag = true; // vanilla picks up the stack under the mouse now
				lastSlot = slot;
			}
		}
		return false;
	}

	/** Mouse moved with a button held. True = handled here. */
	public static boolean onDrag(AbstractContainerScreen<?> screen, double x, double y) {
		if (!(rmbDrag || lmbItemDrag || lmbEmptyDrag) || !works(screen)) return false;
		Slot slot = ContainerCompat.slotAt(screen, x, y);
		boolean mine = rmbDrag || tookOver || lmbEmptyDrag;
		if (slot == null || slot == lastSlot) return mine;
		lastSlot = slot;
		ItemStack carried = screen.getMenu().getCarried();
		if (rmbDrag) {
			if (!carried.isEmpty() && canPlaceOne(slot, carried)) click(screen, slot, 1, ContainerInput.PICKUP);
			return true;
		}
		if (lmbEmptyDrag) {
			if (shift() && carried.isEmpty() && slot.hasItem()) click(screen, slot, 0, ContainerInput.QUICK_MOVE);
			return true;
		}
		// LMB with an item: over a slot with the same item, collect it (or shift-click it with Shift).
		if (carried.isEmpty() || !slot.hasItem() || !ItemStack.isSameItemSameComponents(slot.getItem(), carried)) {
			return tookOver;
		}
		if (!tookOver) {
			// From here on this drag collects items, so vanilla's "spread over the slots" drag stops.
			ContainerCompat.stopQuickCraft(screen);
			tookOver = true;
		}
		if (shift()) {
			click(screen, slot, 0, ContainerInput.QUICK_MOVE);
		} else if (slot instanceof ResultSlot) {
			// Crafting output: one click takes the result onto the stack (if it fits).
			if (carried.getCount() + slot.getItem().getCount() <= carried.getMaxStackSize()) click(screen, slot, 0, ContainerInput.PICKUP);
		} else if (slot.mayPickup(Minecraft.getInstance().player)
				&& carried.getCount() + slot.getItem().getCount() <= carried.getMaxStackSize()) {
			// Put the stack into the slot, then pick the whole slot up: everything ends up on the cursor.
			click(screen, slot, 0, ContainerInput.PICKUP);
			click(screen, slot, 0, ContainerInput.PICKUP);
		}
		return true;
	}

	/** Mouse button let go. True = handled here. */
	public static boolean onRelease(AbstractContainerScreen<?> screen, int button) {
		// Collected items stay on the mouse. (If the drag started by picking a stack up, vanilla does that by itself.)
		boolean mine = button == 1 && rmbDrag || button == 0 && tookOver && heldAtStart;
		if (button == 1) rmbDrag = false;
		if (button == 0) lmbItemDrag = lmbEmptyDrag = tookOver = false;
		if (!rmbDrag && !lmbItemDrag && !lmbEmptyDrag) lastSlot = null;
		return mine;
	}

	/** Mouse wheel. True = handled here. */
	public static boolean onScroll(AbstractContainerScreen<?> screen, double x, double y, double amount) {
		MobCounterConfig cfg = MobCounterConfig.get();
		if (!cfg.mtWheel || !works(screen) || amount == 0) return false;
		Slot slot = ContainerCompat.slotAt(screen, x, y);
		if (slot == null || !slot.hasItem() || slot instanceof ResultSlot) return false;
		if (!screen.getMenu().getCarried().isEmpty()) return false;
		ItemStack stack = slot.getItem();
		// Bundles use the wheel to pick an item: leave those to vanilla.
		if (stack.has(DataComponents.BUNDLE_CONTENTS)) return false;
		List<Slot> others = otherInventory(screen, slot);
		if (others.isEmpty()) return false;

		scrolled += cfg.mtScrollScaling == SCALE_ALWAYS_ONE ? Math.signum(amount) : amount;
		int clicks = (int) scrolled;
		scrolled -= clicks;
		if (clicks == 0) return true;

		boolean push = pushes(clicks, others, slot);
		if (cfg.mtWheelOrder == LAST_TO_FIRST) others = others.reversed();

		for (int i = 0; i < Math.abs(clicks); i++) {
			if (push ? !pushOne(screen, slot, others) : !pullOne(screen, slot, others)) break;
		}
		return true;
	}

	/** True if scrolling this way moves items to the other inventory, false if it takes them from there. */
	static boolean pushes(double amount, List<Slot> others, Slot slot) {
		boolean push = amount < 0; // down pushes, up pulls
		int dir = MobCounterConfig.get().mtScrollDirection;
		if (dir == DIR_INVERTED || dir == DIR_POSITION_INVERTED) push = !push;
		if ((dir == DIR_POSITION || dir == DIR_POSITION_INVERTED) && isAbove(others, slot)) push = !push;
		return push;
	}

	/** Moves one item from {@code slot} into the other inventory (a matching stack first, else an empty slot). */
	static boolean pushOne(AbstractContainerScreen<?> screen, Slot slot, List<Slot> others) {
		ItemStack stack = slot.getItem();
		if (stack.isEmpty() || !slot.mayPickup(Minecraft.getInstance().player)) return false;
		Slot target = null;
		for (Slot s : others) {
			ItemStack in = s.getItem();
			if (!in.isEmpty() && ItemStack.isSameItemSameComponents(in, stack) && in.getCount() < s.getMaxStackSize(in) && s.mayPlace(stack)) {
				target = s;
				break;
			}
		}
		if (target == null) {
			for (Slot s : others) {
				if (!s.hasItem() && s.mayPlace(stack)) {
					target = s;
					break;
				}
			}
		}
		if (target == null) return false;
		ItemStack moved = stack.copy();
		click(screen, slot, 0, ContainerInput.PICKUP);   // take the stack
		click(screen, target, 1, ContainerInput.PICKUP); // drop one
		click(screen, slot, 0, ContainerInput.PICKUP);   // put the rest back
		GhostCursor.onMovedOne(screen.getMenu(), moved);
		return true;
	}

	/** Moves one matching item from the other inventory onto {@code slot}. */
	private static boolean pullOne(AbstractContainerScreen<?> screen, Slot slot, List<Slot> others) {
		ItemStack stack = slot.getItem();
		if (stack.getCount() >= slot.getMaxStackSize(stack)) return false;
		var player = Minecraft.getInstance().player;
		for (Slot s : others) {
			ItemStack in = s.getItem();
			if (!in.isEmpty() && ItemStack.isSameItemSameComponents(in, stack) && s.mayPickup(player)) {
				click(screen, s, 0, ContainerInput.PICKUP);
				click(screen, slot, 1, ContainerInput.PICKUP);
				click(screen, s, 0, ContainerInput.PICKUP);
				return true;
			}
		}
		return false;
	}

	/**
	 * The slots items go to / come from. In a chest, furnace...: the other side (chest ↔ your inventory). In your
	 * own inventory screen: the hotbar ↔ the rest of your inventory. Crafting outputs and locked slots are never used.
	 */
	static List<Slot> otherInventory(AbstractContainerScreen<?> screen, Slot slot) {
		List<Slot> out = new ArrayList<>();
		boolean mine = slot.container instanceof Inventory;
		boolean ownScreen = screen.getMenu() instanceof InventoryMenu;
		for (Slot s : screen.getMenu().slots) {
			if (s == slot || s instanceof ResultSlot || !s.isActive() || SlotLocks.isLocked(s)) continue;
			boolean sMine = s.container instanceof Inventory;
			if (ownScreen) {
				// Only the 36 normal inventory slots: hotbar (0-8) against the rest (9-35).
				if (!mine || !sMine || s.getContainerSlot() >= 36 || slot.getContainerSlot() >= 36) continue;
				if ((s.getContainerSlot() < 9) == (slot.getContainerSlot() < 9)) continue;
			} else {
				if (sMine == mine) continue;
				if (sMine && s.getContainerSlot() >= 36) continue; // armor and offhand, if a screen shows them
			}
			out.add(s);
		}
		return out;
	}

	/** True if the other inventory is mostly above the slot on screen (for the position-aware direction). */
	private static boolean isAbove(List<Slot> others, Slot slot) {
		double sum = 0;
		for (Slot s : others) sum += s.y;
		return sum / others.size() < slot.y;
	}

	/** Middle of a slot on screen (used by the game test to "move the mouse" there). */
	static double[] slotCenter(AbstractContainerScreen<?> screen, Slot slot) {
		return new double[]{acc(screen).mobcounter$left() + slot.x + 8, acc(screen).mobcounter$top() + slot.y + 8};
	}

	/** Right-clicking puts one item in: the slot is empty or has the same item with room, and accepts it. */
	private static boolean canPlaceOne(Slot slot, ItemStack carried) {
		if (slot instanceof ResultSlot || !slot.mayPlace(carried)) return false;
		ItemStack in = slot.getItem();
		if (in.isEmpty()) return true;
		return ItemStack.isSameItemSameComponents(in, carried) && in.getCount() < slot.getMaxStackSize(in);
	}
}
