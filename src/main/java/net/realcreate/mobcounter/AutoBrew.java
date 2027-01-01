package net.realcreate.mobcounter;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.Set;

/**
 * Auto brew (from the AutoBrewer mod): right-click a brewing stand with an ingredient, blaze powder or a bottle in
 * your hand, and one of it goes into the first free slot it fits in; then the stand closes again. If nothing fits,
 * the stand just stays open. Done with normal slot clicks, so it works on any server.
 *
 * <p>Servers with the mcMMO plugin brew with more items than the game itself allows ({@link #MCMMO_INGREDIENTS}).
 * Only the server knows if it takes one, so for those the stand closes once the item has really arrived in it.
 */
final class AutoBrew {
	/** Slots of a brewing stand: 0-2 bottles, 3 ingredient, 4 fuel. */
	private static final int INGREDIENT = 3, FUEL = 4;
	private static final int[] ORDER = {INGREDIENT, FUEL, 0, 1, 2}, ORDER_NO_FUEL = {FUEL, INGREDIENT, 0, 1, 2};
	/** Longest wait (ticks) for the server to send what is in the stand, and for it to take an mcMMO ingredient. */
	private static final int MAX_WAIT_CONTENTS = 10, MAX_WAIT_ANSWER = 40;

	/** The standalone AutoBrewer mod: with it installed too, every item would go in twice. */
	private static final boolean OTHER_MOD = FabricLoader.getInstance().isModLoaded("auto_brew");

	/** Items mcMMO's Alchemy skill can brew with (its default ones, and some that servers add) and the game can't. */
	private static final Set<Item> MCMMO_INGREDIENTS = Set.of(
			Items.CARROT, Items.SLIME_BALL, Items.QUARTZ, Items.APPLE, Items.ROTTEN_FLESH, Items.BROWN_MUSHROOM,
			Items.INK_SAC, Items.FERN, Items.POISONOUS_POTATO, Items.GOLDEN_APPLE,
			Items.GLOW_BERRIES, Items.RED_MUSHROOM, Items.AZURE_BLUET, Items.AMETHYST_SHARD, Items.DEAD_BUSH,
			Items.MUSHROOM_STEW, Items.SWEET_BERRIES, Items.SCULK_VEIN, Items.SHULKER_SHELL, Items.RABBIT_HIDE,
			Items.FIRE_CORAL, Items.PINK_PETALS, Items.TOTEM_OF_UNDYING, Items.FEATHER, Items.HONEY_BOTTLE,
			Items.RAW_GOLD, Items.CHORUS_FRUIT, Items.WITHER_ROSE, Items.TURTLE_EGG, Items.BEEF, Items.SEA_PICKLE,
			Items.EMERALD_BLOCK, Items.NAUTILUS_SHELL);

	private static @Nullable Screen lastScreen;
	/** The brewing stand being filled, or null when there is nothing (more) to do. */
	private static @Nullable BrewingStandScreen stand;
	/** What was in the hand, and in which hotbar slot, when the stand opened. */
	private static @Nullable Item item;
	private static int hotbarSlot;
	/** The slot an mcMMO ingredient was put in, while waiting for the server to take it; otherwise -1. */
	private static int waitingFor = -1;
	private static int waited;
	/** Ticks left in which {@link #clearGhost} looks. */
	private static int ghostTicks;

	private AutoBrew() {}

	/** True if the standalone AutoBrewer mod is installed (then this does nothing). */
	static boolean otherModInstalled() {
		return OTHER_MOD;
	}

	static Set<Item> mcmmoIngredients() {
		return MCMMO_INGREDIENTS;
	}

	static void tick(Minecraft client) {
		Screen screen = GameCompat.screen();
		LocalPlayer player = client.player;
		if (ghostTicks > 0) clearGhost(player, screen);
		if (screen != lastScreen) {
			lastScreen = screen;
			stand = null;
			if (MobCounterConfig.get().autoBrew && !OTHER_MOD && !BrewRun.running() && player != null && !player.isSpectator()
					&& screen instanceof BrewingStandScreen opened && !player.getMainHandItem().isEmpty()) {
				stand = opened;
				item = player.getMainHandItem().getItem();
				hotbarSlot = player.getInventory().getSelectedSlot();
				waitingFor = -1;
				waited = 0;
			}
		}
		if (stand == null) return;
		if (player == null || client.gameMode == null || player.containerMenu != stand.getMenu()) {
			stand = null;
			return;
		}
		BrewingStandMenu menu = stand.getMenu();
		if (waitingFor >= 0) {
			if (menu.getSlot(waitingFor).hasItem()) {
				close();
			} else if (++waited > MAX_WAIT_ANSWER) {
				stand = null; // not taken (no mcMMO, or the skill level is too low): leave the stand open
			}
			return;
		}
		// The state id is 0 until the server has sent what is in the stand. Before that every slot looks empty.
		if (menu.getStateId() == 0 && ++waited <= MAX_WAIT_CONTENTS) return;
		if (!insert(client, player, menu)) stand = null;
	}

	/** Puts one of the held item into the stand; false if that isn't possible. Tried only once each time it's opened. */
	private static boolean insert(Minecraft client, LocalPlayer player, BrewingStandMenu menu) {
		Inventory inv = player.getInventory();
		ItemStack held = player.getMainHandItem();
		// The player was quicker and is already doing something else.
		if (inv.getSelectedSlot() != hotbarSlot || !held.is(item) || !menu.getCarried().isEmpty()) return false;
		Slot source = null;
		for (Slot s : menu.slots) if (s.container == inv && s.getContainerSlot() == hotbarSlot) source = s;
		int target = target(menu, held);
		if (source == null || target < 0) return false;

		boolean vanilla = menu.getSlot(target).mayPlace(held);
		putOne(client, player, menu, source, target);
		if (vanilla) {
			close();
		} else {
			waitingFor = target;
			waited = 0;
		}
		return true;
	}

	/** The free slot the item goes in, or -1. */
	private static int target(BrewingStandMenu menu, ItemStack held) {
		// Blaze powder is an ingredient too, but a stand without fuel can't brew anything.
		for (int i : menu.getFuel() > 0 ? ORDER : ORDER_NO_FUEL) {
			Slot slot = menu.getSlot(i);
			if (!slot.hasItem() && slot.mayPlace(held)) return i;
		}
		boolean mcmmo = MobCounterConfig.get().autoBrewMcmmo && MCMMO_INGREDIENTS.contains(held.getItem());
		return mcmmo && !menu.getSlot(INGREDIENT).hasItem() ? INGREDIENT : -1;
	}

	/** Puts one item from {@code source} in slot {@code target} of the stand: pick the stack up, right-click to drop one, put the rest back. */
	static void putOne(Minecraft client, LocalPlayer player, BrewingStandMenu menu, Slot source, int target) {
		ghostTicks = 100;
		client.gameMode.handleContainerInput(menu.containerId, source.index, 0, ContainerInput.PICKUP, player);
		client.gameMode.handleContainerInput(menu.containerId, target, 1, ContainerInput.PICKUP, player);
		client.gameMode.handleContainerInput(menu.containerId, source.index, 0, ContainerInput.PICKUP, player);
	}

	/**
	 * mcMMO puts an ingredient in by itself and then sends what is left on the cursor. By the time that arrives the rest is
	 * back in the inventory, so the game shows a stack on the cursor that isn't there. With no screen open nothing can be
	 * on the cursor, so it's taken off.
	 */
	private static void clearGhost(@Nullable LocalPlayer player, @Nullable Screen screen) {
		ghostTicks--;
		if (player == null || screen != null || player.containerMenu != player.inventoryMenu) return;
		if (!player.inventoryMenu.getCarried().isEmpty()) player.inventoryMenu.setCarried(ItemStack.EMPTY);
	}

	/** Closes the stand the way Esc does, which also tells the server. */
	private static void close() {
		BrewingStandScreen screen = stand;
		stand = null;
		if (screen != null) screen.onClose();
	}
}
