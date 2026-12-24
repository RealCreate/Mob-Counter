package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ServerboundSelectTradePacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;

/**
 * Quick villager trading: Shift + click a trade (or the button) does it as often as possible, until the villager,
 * your items or your space run out. Trades can be marked as favourites, and one button does all favourites this
 * villager has. Shift + wheel over the result slot puts the price in (down) or takes the result (up).
 */
public final class TradeHelper {
	/** The result slot of the trading screen. */
	static final int RESULT = 2;
	/** Ticks to wait for a result before giving up on a trade. */
	private static final int PATIENCE = 5;

	private static @Nullable MerchantMenu lastMenu;
	/** The trade you clicked last in this screen, or -1. */
	private static int selected = -1;
	private static final Deque<Integer> queue = new ArrayDeque<>();
	private static int waited;
	/** True while this class selects trades, so that doesn't count as your click. */
	private static boolean busy;

	private TradeHelper() {}

	private static @Nullable MerchantMenu menu() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && mc.player.containerMenu instanceof MerchantMenu m ? m : null;
	}

	private static boolean on() {
		return MobCounterConfig.get().tradeTools && !InventoryTools.otherModInstalled();
	}

	/** You clicked a trade in the list (from {@code MerchantMenuMixin}). */
	public static void onSelected(MerchantMenu menu, int index) {
		Minecraft mc = Minecraft.getInstance();
		if (busy || !mc.isSameThread() || menu != menu()) return;
		lastMenu = menu;
		selected = index;
		queue.clear();
		if (on() && mc.hasShiftDown()) start(index);
	}

	static @Nullable MerchantOffer selected() {
		MerchantMenu menu = menu();
		return menu != null && menu == lastMenu ? offer(menu, selected) : null;
	}

	private static @Nullable MerchantOffer offer(MerchantMenu menu, int i) {
		var offers = menu.getOffers();
		return i >= 0 && i < offers.size() ? offers.get(i) : null;
	}

	private static void start(int index) {
		queue.add(index);
		waited = 0;
	}

	static void tradeSelected() {
		if (selected() == null || !queue.isEmpty()) return;
		start(selected);
	}

	/** Puts a trade's price in the slots, like clicking the trade. */
	private static void select(Minecraft mc, MerchantMenu menu, int index) {
		busy = true;
		menu.setSelectionHint(index);
		menu.tryMoveItems(index);
		mc.getConnection().send(new ServerboundSelectTradePacket(index));
		busy = false;
	}

	/** Shift + wheel over the result slot. */
	static boolean onScroll(boolean down) {
		Minecraft mc = Minecraft.getInstance();
		MerchantMenu menu = menu();
		if (!on() || menu == null || !queue.isEmpty()) return false;
		if (!down) {
			if (menu.getSlot(RESULT).hasItem()) InventoryTools.click(mc, menu, menu.getSlot(RESULT), 0, ContainerInput.QUICK_MOVE);
		} else if (selected() != null) {
			select(mc, menu, selected);
		}
		return true;
	}

	static void tick(Minecraft mc) {
		MerchantMenu menu = menu();
		if (menu == null || menu != lastMenu) {
			lastMenu = null;
			selected = -1;
			queue.clear();
			return;
		}
		if (queue.isEmpty()) return;
		int index = queue.peek();
		MerchantOffer offer = offer(menu, index);
		if (offer == null || offer.isOutOfStock() || waited > PATIENCE) {
			queue.poll();
			waited = 0;
			return;
		}
		if (!menu.getCarried().isEmpty()) {
			queue.clear();
			return;
		}
		Slot result = menu.getSlot(RESULT);
		if (result.hasItem() && result.getItem().is(offer.getResult().getItem()) && waited > 0) {
			var inv = mc.player.getInventory();
			int before = inv.countItem(offer.getResult().getItem());
			InventoryTools.click(mc, menu, result, 0, ContainerInput.QUICK_MOVE);
			if (inv.countItem(offer.getResult().getItem()) == before) {
				queue.clear(); // no room
				return;
			}
			waited = 0;
		}
		if (waited++ == 0) select(mc, menu, index);
	}

	// ------------------------------------------------------------------ favourites

	/** What is traded for what, without amounts (those change with demand). The same trade of any villager matches. */
	static String key(MerchantOffer offer) {
		return id(offer.getCostA()) + "+" + id(offer.getCostB()) + ">" + id(offer.getResult()) + offer.getResult().getComponentsPatch();
	}

	private static String id(ItemStack stack) {
		return stack.isEmpty() ? "" : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
	}

	static boolean selectedIsFavourite() {
		MerchantOffer offer = selected();
		return offer != null && MobCounterConfig.get().favouriteTrades.contains(key(offer));
	}

	static boolean hasFavourites() {
		MerchantMenu menu = menu();
		Set<String> favourites = MobCounterConfig.get().favouriteTrades;
		return menu != null && !favourites.isEmpty() && menu.getOffers().stream().anyMatch(o -> favourites.contains(key(o)));
	}

	static void toggleFavourite() {
		MerchantOffer offer = selected();
		if (offer == null) return;
		Set<String> favourites = MobCounterConfig.get().favouriteTrades;
		if (!favourites.remove(key(offer))) favourites.add(key(offer));
		MobCounterConfig.save();
	}

	static void tradeFavourites() {
		MerchantMenu menu = menu();
		if (menu == null || !queue.isEmpty()) return;
		lastMenu = menu;
		for (int i = 0; i < menu.getOffers().size(); i++) {
			if (MobCounterConfig.get().favouriteTrades.contains(key(menu.getOffers().get(i)))) start(i);
		}
	}
}
