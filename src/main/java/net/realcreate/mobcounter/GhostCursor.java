package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Takes a stack off the mouse that isn't really there. When one ingredient is put in a brewing stand, a plugin like
 * mcMMO puts it in by itself and then sends what is left on the cursor. By the time that arrives the rest is back in
 * its slot, so the game shows a stack on the cursor that the server doesn't have, and nothing can be moved until you
 * click. So for a moment after such a move, until the next click, that stack is removed when it shows up.
 */
public final class GhostCursor {
	/** How long to look for it, in ticks. */
	private static final int WATCH = 60;

	private static @Nullable AbstractContainerMenu menu;
	private static ItemStack moved = ItemStack.EMPTY;
	private static int left;

	private GhostCursor() {}

	/** One item was just moved out of a stack in {@code menu}, and the rest was put back. */
	static void onMovedOne(AbstractContainerMenu menu, ItemStack stack) {
		if (!(menu instanceof BrewingStandMenu) || !menu.getCarried().isEmpty()) return;
		GhostCursor.menu = menu;
		moved = stack;
		left = WATCH;
	}

	/** Any click on a slot: what is on the cursor from here on can be real. */
	public static void onClick() {
		left = 0;
	}

	static void tick(Minecraft mc) {
		if (left <= 0) return;
		left--;
		AbstractContainerMenu now = mc.player == null ? null : mc.player.containerMenu;
		// Still in the stand, or it was closed before the answer came.
		if (now == null || now != menu && (now != mc.player.inventoryMenu || GameCompat.screen() != null)) {
			left = 0;
		} else if (InventoryTools.same(now.getCarried(), moved)) {
			now.setCarried(ItemStack.EMPTY);
		}
		if (left == 0) menu = null;
	}
}
