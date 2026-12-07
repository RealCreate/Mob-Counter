package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Quickcraft (from Quickcraft by Alex811, MIT licence): hold Ctrl and click a recipe in the recipe book to craft
 * it straight into your inventory, without picking up the result. Ctrl + Shift crafts a full stack.
 * Hold Alt as well (or have a full inventory) to throw the result on the ground instead.
 */
public final class QuickCraft {
	/** Ticks left to wait for the result to arrive from the server (0 = nothing to craft). */
	private static int waiting;
	private static final int WAIT_TICKS = 20;

	private QuickCraft() {}

	/** The crafting grid changed; if Ctrl is held, craft as soon as the result is there. */
	public static void onGridChanged() {
		Minecraft client = Minecraft.getInstance();
		if (!MobCounterConfig.get().quickcraft || !client.isSameThread() || client.player == null) return;
		if (ctrlDown(client)) waiting = WAIT_TICKS;
	}

	static void tick(Minecraft client) {
		if (waiting <= 0) return;
		waiting--;
		LocalPlayer player = client.player;
		if (player == null || client.gameMode == null
				|| !(player.containerMenu instanceof CraftingMenu || player.containerMenu instanceof InventoryMenu)) {
			waiting = 0;
			return;
		}
		AbstractCraftingMenu menu = (AbstractCraftingMenu) player.containerMenu;
		int slot = menu.getResultSlot().index;
		ItemStack result = menu.getResultSlot().getItem();
		// The server works out the result; on a server it can take a few ticks to arrive.
		if (result.isEmpty()) return;
		waiting = 0;
		boolean full = player.getInventory().getFreeSlot() < 0 && player.getInventory().getSlotWithRemainingSpace(result) < 0;
		if (altDown(client) || full) {
			// Throw the whole crafted batch on the ground.
			client.gameMode.handleContainerInput(menu.containerId, slot, 1, ContainerInput.THROW, player);
		} else {
			client.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.QUICK_MOVE, player);
		}
	}

	private static boolean ctrlDown(Minecraft client) {
		return client.hasControlDown();
	}

	private static boolean altDown(Minecraft client) {
		return client.hasAltDown();
	}
}
