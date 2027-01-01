package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.FurnaceResultSlot;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.realcreate.mobcounter.mixin.ContainerScreenAccessor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Moving items in bulk with the mouse, with the same controls as Item Scroller (by masa; written anew for Mob
 * Counter). It adds to {@link MouseTweaks}, which moves single items with the plain wheel:
 * <ul>
 * <li><b>Wheel:</b> Shift moves whole stacks of the item, Ctrl every stack of it, Ctrl + Shift everything.</li>
 * <li><b>Click:</b> Alt moves every stack of the item, Alt + Shift everything. Holding items, Shift + click on an
 * empty slot brings all matching items there, and Shift + click outside throws them all.</li>
 * <li><b>Drag:</b> Shift + right button leaves one item in each slot, Ctrl moves one item from each slot. With the
 * walk forward / back key held (W / S), Shift (stacks) or Ctrl (one item) moves up or down.</li>
 * <li><b>Drop key held (Q):</b> Shift + drag throws the stacks, with the right button all but one item of each,
 * Ctrl + drag one item of each.</li>
 * </ul>
 * Switched off if Item Scroller is installed. Locked slots are left alone.
 */
public final class ItemMover {
	private static final boolean OTHER_MOD = FabricLoader.getInstance().isModLoaded("itemscroller");

	private enum Mode { LEAVE_ONE, ONE, DROP_ALL, DROP_LEAVE_ONE, DROP_ONE, UP, DOWN, ONE_UP, ONE_DOWN }

	private static @Nullable Mode mode;
	private static @Nullable Slot lastSlot;
	/** The press was used here, so vanilla must not see the release either (it would click with what you hold). */
	private static boolean swallowRelease;
	private static boolean dropHeld, upHeld, downHeld;

	private ItemMover() {}

	/** True if the separate Item Scroller mod is installed (then this stays off). */
	public static boolean otherModInstalled() {
		return OTHER_MOD;
	}

	private static boolean works(AbstractContainerScreen<?> screen) {
		return !OTHER_MOD && MobCounterConfig.get().itemMover && !(screen instanceof CreativeModeInventoryScreen)
				&& Minecraft.getInstance().player != null;
	}

	// ------------------------------------------------------------------ keys

	/** A container screen opened: watch the drop and walk keys (Minecraft doesn't track keys while a screen is open). */
	static void onScreenOpened(AbstractContainerScreen<?> screen) {
		dropHeld = upHeld = downHeld = false;
		KeyCombos.onInventoryOpened();
		ScreenMouseEvents.beforeMouseClick(screen).register((s, event) -> KeyCombos.onInventoryKey(mouseKey(event), true));
		ScreenMouseEvents.beforeMouseRelease(screen).register((s, event) -> KeyCombos.onInventoryKey(mouseKey(event), false));
		ScreenKeyboardEvents.beforeKeyPress(screen).register((s, event) -> held(event, true));
		ScreenKeyboardEvents.beforeKeyRelease(screen).register((s, event) -> held(event, false));
	}

	private static InputConstants.Key mouseKey(MouseButtonEvent event) {
		return InputConstants.Type.MOUSE.getOrCreate(event.button());
	}

	private static void held(KeyEvent event, boolean down) {
		KeyCombos.onInventoryKey(InputConstants.getKey(event), down);
		var options = Minecraft.getInstance().options;
		if (options.keyDrop.matches(event)) dropHeld = down;
		if (options.keyUp.matches(event)) upHeld = down;
		if (options.keyDown.matches(event)) downHeld = down;
	}

	/** The on/off key in an inventory. */
	public static boolean onKey(InputConstants.Key key) {
		if (OTHER_MOD || !KeyCombos.pressedInInventory(MobCounterClient.moverKey, key)) return false;
		if (KeyCombos.repeating()) return true;
		MobCounterConfig cfg = MobCounterConfig.get();
		cfg.itemMover = !cfg.itemMover;
		MobCounterConfig.save();
		UiCompat.playSound(SoundEvents.UI_BUTTON_CLICK, cfg.itemMover ? 1.4f : 0.7f);
		return true;
	}

	// ------------------------------------------------------------------ wheel

	/** Mouse wheel, before Mouse Tweaks. True = handled here. */
	public static boolean onScroll(AbstractContainerScreen<?> screen, double x, double y, double scrollX, double scrollY) {
		Minecraft mc = Minecraft.getInstance();
		boolean shift = mc.hasShiftDown(), ctrl = mc.hasControlDown();
		// macOS turns Shift + wheel into sideways scrolling.
		double amount = scrollY == 0 && shift ? scrollX : scrollY;
		if (InventoryTools.onScroll(screen, x, y, amount)) return true;
		return scroll(screen, x, y, amount, shift, ctrl) || MouseTweaks.onScroll(screen, x, y, scrollY);
	}

	/** The wheel with Shift and/or Ctrl held. */
	static boolean scroll(AbstractContainerScreen<?> screen, double x, double y, double amount, boolean shift, boolean ctrl) {
		if (amount == 0 || !shift && !ctrl || !works(screen)) return false;
		Slot slot = ContainerCompat.slotAt(screen, x, y);
		AbstractContainerMenu menu = screen.getMenu();
		if (slot == null || !menu.getCarried().isEmpty()) return false;
		if (menu instanceof MerchantMenu && slot.index == TradeHelper.RESULT) return TradeHelper.onScroll(amount < 0);
		if (slot instanceof ResultSlot) return CraftHelper.onScroll(menu, amount < 0);
		if (!MobCounterConfig.get().moveScroll || !slot.hasItem() || slot.getItem().has(DataComponents.BUNDLE_CONTENTS)) return false;
		List<Slot> others = MouseTweaks.otherInventory(screen, slot);
		if (others.isEmpty()) return false;
		boolean push = MouseTweaks.pushes(amount, others, slot);
		List<Slot> side = side(screen, slot);
		ItemStack what = slot.getItem().copy();
		if (shift && !ctrl) {
			// One stack per notch; when pushing, the one under the mouse goes last so you can keep scrolling.
			List<Slot> from = new ArrayList<>(push ? side : others);
			if (push) {
				from.remove(slot);
				from.add(slot);
			}
			for (Slot s : from) {
				if (InventoryTools.same(s.getItem(), what) && transfer(screen, s, push ? others : side)) break;
			}
		} else {
			transferAll(screen, push ? side : others, push ? others : side, shift ? null : what);
		}
		return true;
	}

	// ------------------------------------------------------------------ clicks and drags

	/** Mouse button pressed. True = handled here (vanilla doesn't see it, nor the release). */
	public static boolean onClick(AbstractContainerScreen<?> screen, double x, double y, int button) {
		Minecraft mc = Minecraft.getInstance();
		return click(screen, x, y, button, mc.hasShiftDown(), mc.hasControlDown(), mc.hasAltDown());
	}

	static boolean click(AbstractContainerScreen<?> screen, double x, double y, int button, boolean shift, boolean ctrl, boolean alt) {
		mode = null;
		lastSlot = null;
		swallowRelease = false;
		if (!works(screen) || button != 0 && button != 1) return false;
		Slot slot = ContainerCompat.slotAt(screen, x, y);
		ItemStack carried = screen.getMenu().getCarried();
		if (carried.isEmpty()) {
			if (slot == null || isOutput(slot)) return false;
			if (alt && !ctrl && button == 0 && MobCounterConfig.get().moveClick) {
				if (!slot.hasItem()) return false;
				List<Slot> others = MouseTweaks.otherInventory(screen, slot);
				if (others.isEmpty()) return false;
				transferAll(screen, side(screen, slot), others, shift ? null : slot.getItem().copy());
				return used();
			}
			mode = alt ? null : modeFor(button, shift, ctrl);
			if (mode == null) return false;
			lastSlot = slot;
			apply(screen, slot, mode);
			return used();
		}
		if (!shift || ctrl || alt || button != 0 || !MobCounterConfig.get().moveClick) return false;
		ItemStack what = carried.copy();
		if (slot != null) {
			if (slot.hasItem() || isOutput(slot) || !slot.mayPlace(what)) return false;
			List<Slot> others = MouseTweaks.otherInventory(screen, slot), side = side(screen, slot);
			ContainerCompat.click(screen, slot, 0, ContainerInput.PICKUP);
			if (screen.getMenu().getCarried().isEmpty()) transferAll(screen, others, side, what);
			return used();
		}
		if (!isOutside(screen, x, y)) return false;
		clickOutside(screen);
		InventoryTools.throwMatching(Minecraft.getInstance(), screen.getMenu(), what, true);
		return used();
	}

	private static boolean used() {
		swallowRelease = true;
		return true;
	}

	/** Something else used the press (a button of {@link InventoryTools}): keep the release from vanilla too. */
	public static void swallowRelease() {
		swallowRelease = true;
		mode = null;
	}

	private static @Nullable Mode modeFor(int button, boolean shift, boolean ctrl) {
		MobCounterConfig cfg = MobCounterConfig.get();
		if (shift == ctrl) return null; // neither, or both
		if (dropHeld && cfg.moveDrop) return ctrl ? Mode.DROP_ONE : button == 0 ? Mode.DROP_ALL : Mode.DROP_LEAVE_ONE;
		if (!cfg.moveDrag) return null;
		if (upHeld != downHeld) return upHeld ? (shift ? Mode.UP : Mode.ONE_UP) : (shift ? Mode.DOWN : Mode.ONE_DOWN);
		if (ctrl) return Mode.ONE;
		return button == 1 ? Mode.LEAVE_ONE : null; // Shift + left-drag is Mouse Tweaks' "LMB Tweak Without Item"
	}

	/** Mouse moved with a button held. True = handled here. */
	public static boolean onDrag(AbstractContainerScreen<?> screen, double x, double y) {
		if (mode == null || !works(screen)) return swallowRelease;
		Slot slot = ContainerCompat.slotAt(screen, x, y);
		if (slot != null && slot != lastSlot) {
			lastSlot = slot;
			if (screen.getMenu().getCarried().isEmpty()) apply(screen, slot, mode);
		}
		return true;
	}

	/** Mouse button let go. True = handled here. */
	public static boolean onRelease() {
		boolean mine = swallowRelease;
		swallowRelease = false;
		mode = null;
		lastSlot = null;
		return mine;
	}

	private static void apply(AbstractContainerScreen<?> screen, Slot slot, Mode mode) {
		Minecraft mc = Minecraft.getInstance();
		if (!slot.hasItem() || isOutput(slot) || SlotLocks.isLocked(slot) || !slot.mayPickup(mc.player)) return;
		AbstractContainerMenu menu = screen.getMenu();
		switch (mode) {
			case LEAVE_ONE -> {
				if (slot.getItem().getCount() > 1) InventoryTools.moveStack(mc, menu, slot, MouseTweaks.otherInventory(screen, slot), 1);
			}
			case ONE -> MouseTweaks.pushOne(screen, slot, MouseTweaks.otherInventory(screen, slot));
			case UP -> InventoryTools.moveStack(mc, menu, slot, neighbour(screen, slot, -1));
			case DOWN -> InventoryTools.moveStack(mc, menu, slot, neighbour(screen, slot, 1));
			case ONE_UP -> MouseTweaks.pushOne(screen, slot, neighbour(screen, slot, -1));
			case ONE_DOWN -> MouseTweaks.pushOne(screen, slot, neighbour(screen, slot, 1));
			case DROP_ALL -> InventoryTools.click(mc, menu, slot, 1, ContainerInput.THROW);
			case DROP_ONE -> InventoryTools.click(mc, menu, slot, 0, ContainerInput.THROW);
			case DROP_LEAVE_ONE -> {
				if (slot.getItem().getCount() <= 1) return;
				InventoryTools.click(mc, menu, slot, 0, ContainerInput.PICKUP);
				InventoryTools.click(mc, menu, slot, 1, ContainerInput.PICKUP); // one goes back
				clickOutside(screen);
			}
		}
	}

	// ------------------------------------------------------------------ slots

	/** Results of crafting, trading, an anvil...: taking those costs something, so they are never moved in bulk. */
	private static boolean isOutput(Slot slot) {
		if (slot instanceof ResultSlot) return true;
		return !(slot.container instanceof Inventory) && slot.hasItem() && !(slot instanceof FurnaceResultSlot) && !slot.mayPlace(slot.getItem());
	}

	/** The slots on the same side as {@code slot}: the container, or your inventory (in your own screen: hotbar or the rest). */
	private static List<Slot> side(AbstractContainerScreen<?> screen, Slot slot) {
		int section = section(slot);
		boolean ownScreen = screen.getMenu() instanceof InventoryMenu;
		List<Slot> out = new ArrayList<>();
		for (Slot s : screen.getMenu().slots) {
			int other = section(s);
			if (other < 0 || !s.isActive() || isOutput(s) || SlotLocks.isLocked(s)) continue;
			if (ownScreen ? other == section : (other == 0) == (section == 0)) out.add(s);
		}
		return out;
	}

	/** From top to bottom: 0 the container, 1 your inventory, 2 the hotbar; -1 armour and offhand. */
	private static int section(Slot slot) {
		if (!(slot.container instanceof Inventory)) return 0;
		int i = slot.getContainerSlot();
		return i < 9 ? 2 : i < 36 ? 1 : -1;
	}

	/** The slots of the part above (-1) or below (1) the one {@code slot} is in. */
	private static List<Slot> neighbour(AbstractContainerScreen<?> screen, Slot slot, int step) {
		int from = section(slot), to = from + step;
		List<Slot> out = new ArrayList<>();
		if (from < 0 || to < 0 || to == 0 && screen.getMenu() instanceof InventoryMenu) return out;
		for (Slot s : screen.getMenu().slots) {
			if (section(s) == to && s.isActive() && !(s instanceof ResultSlot) && !SlotLocks.isLocked(s)) out.add(s);
		}
		return out;
	}

	/** Moves every stack of {@code what} (null = everything) from one side to the other. */
	private static void transferAll(AbstractContainerScreen<?> screen, List<Slot> from, List<Slot> to, @Nullable ItemStack what) {
		for (Slot s : from) {
			if (s.hasItem() && (what == null || InventoryTools.same(s.getItem(), what))) transfer(screen, s, to);
		}
	}

	private static boolean transfer(AbstractContainerScreen<?> screen, Slot from, List<Slot> to) {
		Minecraft mc = Minecraft.getInstance();
		AbstractContainerMenu menu = screen.getMenu();
		if (isOutput(from) || SlotLocks.isLocked(from)) return false;
		boolean mine = from.container instanceof Inventory;
		if (mine && !(menu instanceof InventoryMenu) && !(menu instanceof CraftingMenu) && InventoryTools.containerSlots(menu).isEmpty()) {
			// Furnaces, brewing stands...: the game knows best which slot an item belongs in.
			int before = from.getItem().getCount();
			InventoryTools.click(mc, menu, from, 0, ContainerInput.QUICK_MOVE);
			return from.getItem().getCount() < before;
		}
		return InventoryTools.moveStack(mc, menu, from, to);
	}

	/** Clicks outside the window with what you hold: throws it. */
	private static void clickOutside(AbstractContainerScreen<?> screen) {
		Minecraft mc = Minecraft.getInstance();
		mc.gameMode.handleContainerInput(screen.getMenu().containerId, AbstractContainerMenu.SLOT_CLICKED_OUTSIDE, 0, ContainerInput.PICKUP, mc.player);
	}

	/** True if this place is outside the inventory window (and not on the recipe book left of it). */
	private static boolean isOutside(AbstractContainerScreen<?> screen, double x, double y) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		int left = acc.mobcounter$left(), top = acc.mobcounter$top(), bottom = 0;
		for (Slot s : screen.getMenu().slots) bottom = Math.max(bottom, s.y + 24);
		if (y < top || y >= top + bottom) return true;
		return x >= left + acc.mobcounter$imageWidth() || x < left && !(screen.getMenu() instanceof RecipeBookMenu);
	}
}
