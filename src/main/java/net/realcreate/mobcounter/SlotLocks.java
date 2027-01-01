package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.realcreate.mobcounter.mixin.ContainerScreenAccessor;
import net.realcreate.mobcounter.mixin.KeyMappingAccessor;
import org.jspecify.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;

/**
 * Locked slots: slots of your inventory (main part and hotbar) that sorting, moving, throwing and refilling leave
 * alone. Lock them with the padlock button above your inventory (then click or drag over slots), or with the lock
 * key over a slot. Optionally a locked slot can't be emptied by accident (shift-click, the drop key), and a slot
 * that was locked while empty stays empty: what you pick up is moved out of it.
 */
public final class SlotLocks {
	/** Padlock, drawn in the corner of a locked slot. */
	private static final String[] ICON = {
			" ### ",
			" # # ",
			"#####",
			"## ##",
			"#####"};

	/** The padlock button is on: clicks lock and unlock slots. */
	private static boolean picking;
	/** What the current drag does: true locks, false unlocks, null = no drag. */
	private static @Nullable Boolean dragging;
	/** Locked slots that were empty at the last tick. */
	private static final Set<Integer> emptyBefore = new HashSet<>();

	private SlotLocks() {}

	static boolean on() {
		return !InventoryTools.otherModInstalled();
	}

	/** The number of a slot that can be locked (0-8 hotbar, 9-35 the rest), or -1. */
	private static int lockable(@Nullable Slot slot) {
		if (slot == null || !(slot.container instanceof Inventory)) return -1;
		int i = slot.getContainerSlot();
		return i >= 0 && i < 36 ? i : -1;
	}

	static boolean isLocked(int inventorySlot) {
		return on() && MobCounterConfig.get().lockedSlots.contains(inventorySlot);
	}

	static boolean isLocked(@Nullable Slot slot) {
		int i = lockable(slot);
		return i >= 0 && isLocked(i);
	}

	static boolean anyLocked() {
		return on() && !MobCounterConfig.get().lockedSlots.isEmpty();
	}

	static boolean picking() {
		return picking;
	}

	static void togglePicking() {
		picking = !picking;
		dragging = null;
	}

	/** A container screen closed. */
	static void onScreenClosed() {
		picking = false;
		dragging = null;
	}

	private static void set(int slot, boolean locked) {
		Set<Integer> all = MobCounterConfig.get().lockedSlots;
		if (locked ? all.add(slot) : all.remove(slot)) {
			emptyBefore.remove(slot);
			MobCounterConfig.save();
		}
	}

	/** Locks or unlocks this slot; false if it isn't one that can be locked. */
	static boolean toggle(@Nullable Slot slot) {
		int i = lockable(slot);
		if (i < 0 || !on()) return false;
		set(i, !isLocked(i));
		return true;
	}

	/** A click while the padlock button is on. True = it was used to lock or unlock a slot. */
	static boolean onClick(@Nullable Slot slot, int button) {
		int i = lockable(slot);
		if (!picking || button != 0 || i < 0) return false;
		dragging = !isLocked(i);
		set(i, dragging);
		return true;
	}

	static boolean onDrag(@Nullable Slot slot) {
		if (dragging == null) return false;
		int i = lockable(slot);
		if (i >= 0) set(i, dragging);
		return true;
	}

	static void onRelease() {
		dragging = null;
	}

	/** Draws a padlock on each locked slot (and a tint while the padlock button is on). */
	static void extract(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
		if (!anyLocked() && !picking) return;
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		for (Slot slot : screen.getMenu().slots) {
			int i = lockable(slot);
			if (i < 0 || !slot.isActive()) continue;
			int x = acc.mobcounter$left() + slot.x, y = acc.mobcounter$top() + slot.y;
			boolean locked = isLocked(i);
			if (picking) g.fill(x, y, x + 16, y + 16, locked ? 0x60FF5555 : 0x3055FF55);
			if (!locked) continue;
			g.fill(x - 1, y - 1, x + 6, y + 6, 0xB0000000);
			for (int r = 0; r < ICON.length; r++) {
				for (int c = 0; c < ICON[r].length(); c++) {
					if (ICON[r].charAt(c) == '#') g.fill(x + c, y + r, x + c + 1, y + r + 1, 0xFFFFD040);
				}
			}
		}
	}

	/** True if this click would empty a locked slot by accident: shift-click or the drop key over it. */
	public static boolean blocks(int containerId, int slotId, ContainerInput input) {
		if (input != ContainerInput.QUICK_MOVE && input != ContainerInput.THROW) return false;
		Minecraft mc = Minecraft.getInstance();
		if (!MobCounterConfig.get().lockProtect || !anyLocked() || mc.player == null) return false;
		var menu = mc.player.containerMenu;
		return menu.containerId == containerId && slotId >= 0 && slotId < menu.slots.size() && isLocked(menu.slots.get(slotId));
	}

	/** Before the game handles its keys: the drop key does nothing while a locked hotbar slot is selected. */
	static void beforeKeys(Minecraft mc) {
		KeyMappingAccessor drop = (KeyMappingAccessor) mc.options.keyDrop;
		if (mc.player == null || drop.mobcounter$clickCount() == 0) return;
		if (MobCounterConfig.get().lockProtect && isLocked(mc.player.getInventory().getSelectedSlot())) {
			drop.mobcounter$setClickCount(0);
		} else {
			AutoRefill.onDrop();
		}
	}

	/** "Keep locked slots empty": something was picked up into a slot locked while empty, so move it out. */
	static void tick(Minecraft mc) {
		var player = mc.player;
		if (player == null || mc.gameMode == null || !anyLocked() || !MobCounterConfig.get().lockKeepEmpty) {
			emptyBefore.clear();
			return;
		}
		Inventory inv = player.getInventory();
		InventoryMenu menu = player.inventoryMenu;
		// After joining, dying or changing dimension your inventory looks empty until the server has sent it.
		if (menu.getStateId() == 0) {
			emptyBefore.clear();
			return;
		}
		boolean free = GameCompat.screen() == null && player.containerMenu == menu && menu.getCarried().isEmpty();
		for (int i : MobCounterConfig.get().lockedSlots) {
			if (inv.getItem(i).isEmpty()) {
				emptyBefore.add(i);
			} else if (!(GameCompat.screen() instanceof AbstractContainerScreen<?>)) {
				if (!emptyBefore.contains(i)) continue;
				if (!free) continue; // e.g. chat is open: do it when it closes
				Slot from = InventoryTools.menuSlot(menu, inv, i);
				if (from != null) InventoryTools.moveStack(mc, menu, from, InventoryTools.unlocked(InventoryTools.playerSlots(menu, true)));
				if (!inv.getItem(i).isEmpty()) emptyBefore.remove(i); // no room: leave it there
			} else {
				emptyBefore.remove(i); // you put it there yourself
			}
		}
	}
}
