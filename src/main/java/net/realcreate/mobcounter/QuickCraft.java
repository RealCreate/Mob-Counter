package net.realcreate.mobcounter;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Quickcraft (from Quickcraft by Alex811, MIT licence): hold Ctrl and click a recipe in the recipe book to craft
 * it straight into your inventory, without picking up the result. Ctrl + Shift crafts a full stack.
 * With a full inventory, or with Alt held too, the stack in your hand is dropped first, so there is always room.
 * <p>
 * Works step by step like the original, on purpose: every change of the crafting grid while Ctrl is held
 * ({@code CraftingMenusMixin}) crafts at the start of the next tick, also the changes that crafting itself makes.
 * That is what keeps a full inventory going: the results land in your hand and are thrown out by the next craft.
 * {@code QuickCraftGameTest} can run with the original mod to compare them.
 */
public final class QuickCraft {
	private static final boolean OTHER_MOD = FabricLoader.getInstance().isModLoaded("quickcraft");
	/** The grid changed while Ctrl was held. In singleplayer the server's thread sets it too, like in the original. */
	private static volatile boolean scheduled;
	/** True while this class takes the result, so continuous crafting doesn't fill the grid again. */
	private static boolean crafting;

	private QuickCraft() {}

	static boolean otherModInstalled() {
		return OTHER_MOD;
	}

	static boolean crafting() {
		return crafting;
	}

	/** The crafting grid changed. */
	public static void onGridChanged() {
		if (!OTHER_MOD && MobCounterConfig.get().quickcraft && Minecraft.getInstance().hasControlDown()) scheduled = true;
	}

	/** At the start of a tick. */
	static void tick(Minecraft client) {
		if (!scheduled) return;
		scheduled = false;
		LocalPlayer player = client.player;
		// "Craft as many as possible" (a saved recipe) is also done with Ctrl, and crafts by itself.
		if (player == null || client.gameMode == null || CraftHelper.working()
				|| !(player.containerMenu instanceof CraftingMenu || player.containerMenu instanceof InventoryMenu)) return;
		AbstractCraftingMenu menu = (AbstractCraftingMenu) player.containerMenu;
		if (client.hasAltDown() || !hasSpace(player.getInventory(), menu.getResultSlot().getItem())) {
			// A locked slot isn't dropped, the same as with the drop key.
			if (!MobCounterConfig.get().lockProtect || !SlotLocks.isLocked(player.getInventory().getSelectedSlot())) dropHeld(client, player);
		}
		crafting = true;
		try {
			client.gameMode.handleContainerInput(menu.containerId, menu.getResultSlot().index, 0, ContainerInput.QUICK_MOVE, player);
		} finally {
			crafting = false;
		}
	}

	private static boolean hasSpace(Inventory inventory, ItemStack result) {
		return result.isEmpty() || inventory.getFreeSlot() >= 0 || inventory.getSlotWithRemainingSpace(result) >= 0;
	}

	/**
	 * Drops the whole stack in your hand, like Ctrl + the drop key. The game has another method for it since 26.3, and
	 * one jar is for both 26.2 and 26.3, so it is looked up by name.
	 */
	private static void dropHeld(Minecraft client, LocalPlayer player) {
		try {
			try {
				MultiPlayerGameMode.class.getMethod("dropItem", LocalPlayer.class, boolean.class).invoke(client.gameMode, player, true);
			} catch (NoSuchMethodException e) {
				LocalPlayer.class.getMethod("drop", boolean.class).invoke(player, true);
			}
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("Can't drop the stack in the hand", e);
		}
	}
}
