package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.Predicate;

/**
 * Auto refill: when the stack in your hand (or offhand) runs out or your tool breaks, the next one is taken from your
 * inventory. If there is no other one of the same item, a similar tool can stand in. Optionally a tool is swapped
 * before it breaks. Only from the 27 main slots, never from locked ones.
 */
public final class AutoRefill {
	/** What was in the selected hotbar slot and in the offhand at the last tick, and how many of it you had. */
	private static final ItemStack[] before = {ItemStack.EMPTY, ItemStack.EMPTY};
	private static final int[] total = new int[2];
	private static int selected = -1;
	/** You pressed the drop key: that isn't "used up". */
	private static boolean dropped;

	private AutoRefill() {}

	public static void onDrop() {
		dropped = true;
	}

	static void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		boolean wasDropped = dropped;
		dropped = false;
		if (player == null || mc.gameMode == null || !MobCounterConfig.get().autoRefill || InventoryTools.otherModInstalled()
				|| GameCompat.screen() != null || !player.isAlive() || player.isCreative() || player.isSpectator()
				|| player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()) {
			selected = -1;
			return;
		}
		Inventory inv = player.getInventory();
		int now = inv.getSelectedSlot();
		boolean sameSlot = now == selected;
		selected = now;
		int[] slots = {now, Inventory.SLOT_OFFHAND};
		for (int h = 0; h < 2; h++) {
			ItemStack held = inv.getItem(slots[h]);
			// Counted: if you only moved it (F, sorting), you still have as many.
			if (sameSlot && !wasDropped && usedUp(before[h], held) && inv.countItem(before[h].getItem()) < total[h]) {
				refill(mc, player, slots[h], before[h]);
			} else if (sameSlot && wearsOut(held)) {
				swapWorn(mc, player, slots[h], held);
			}
		}
		for (int h = 0; h < 2; h++) {
			ItemStack held = inv.getItem(slots[h]);
			before[h] = held.copy();
			total[h] = held.isEmpty() ? 0 : inv.countItem(held.getItem());
		}
	}

	/** The last item was used, or the tool broke. An empty bowl or bottle left behind counts too. */
	private static boolean usedUp(ItemStack was, ItemStack now) {
		if (was.isEmpty() || was.getCount() > 2) return false;
		if (now.isEmpty()) return true;
		return now.getItem() != was.getItem() && (now.is(Items.BOWL) || now.is(Items.GLASS_BOTTLE));
	}

	private static int usesLeft(ItemStack s) {
		return s.getMaxDamage() - s.getDamageValue();
	}

	private static boolean wearsOut(ItemStack held) {
		int limit = MobCounterConfig.get().refillToolUses;
		if (limit <= 0 || !held.isDamageableItem() || usesLeft(held) > limit) return false;
		// Autofish looks after the rod itself.
		return !(held.getItem() instanceof FishingRodItem && MobCounterConfig.get().autofish);
	}

	private static void refill(Minecraft mc, LocalPlayer player, int slot, ItemStack was) {
		if (take(mc, player, slot, s -> InventoryTools.same(s, was))) return;
		if (take(mc, player, slot, s -> s.is(was.getItem()))) return;
		String kind = was.isDamageableItem() && MobCounterConfig.get().refillSimilar ? InventoryTools.kind(was) : null;
		if (kind != null) take(mc, player, slot, s -> kind.equals(InventoryTools.kind(s)));
	}

	private static void swapWorn(Minecraft mc, LocalPlayer player, int slot, ItemStack held) {
		int limit = MobCounterConfig.get().refillToolUses;
		Predicate<ItemStack> fresh = s -> s.isDamageableItem() && usesLeft(s) > limit;
		if (take(mc, player, slot, fresh.and(s -> s.is(held.getItem())))) return;
		String kind = MobCounterConfig.get().refillSimilar ? InventoryTools.kind(held) : null;
		if (kind != null) take(mc, player, slot, fresh.and(s -> kind.equals(InventoryTools.kind(s))));
	}

	/** Puts the best fitting stack from your inventory in this slot; what was there goes the other way. */
	private static boolean take(Minecraft mc, LocalPlayer player, int slot, Predicate<ItemStack> fits) {
		Inventory inv = player.getInventory();
		int best = -1, bestScore = Integer.MIN_VALUE;
		for (int i = 9; i < 36; i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty() || SlotLocks.isLocked(i) || !fits.test(s)) continue;
			int score = InventoryTools.quality(s);
			if (score > bestScore) {
				bestScore = score;
				best = i;
			}
		}
		if (best < 0) return false;
		InventoryMenu menu = player.inventoryMenu;
		Slot from = InventoryTools.menuSlot(menu, inv, best);
		if (from == null) return false;
		InventoryTools.click(mc, menu, from, slot == Inventory.SLOT_OFFHAND ? 40 : slot, ContainerInput.SWAP);
		return true;
	}
}
