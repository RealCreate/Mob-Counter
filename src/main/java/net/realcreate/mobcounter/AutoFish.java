package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.realcreate.mobcounter.mixin.FishingHookAccessor;
import org.jspecify.annotations.Nullable;

/**
 * Autofish (replaces XPlus Autofish): when a fish bites, the rod is reeled in by itself, and (if "Throw again" is
 * on) thrown out again a moment later. With "Save the rod" on it stops before the rod would break.
 * Only works while you hold a fishing rod and no screen is open.
 */
final class AutoFish {
	/** Ticks to wait after reeling in before throwing again, and after throwing before a bite can count. */
	private static final int RECAST_DELAY = 16, AFTER_CAST = 10;
	/** Uses left at which "Save the rod" stops. */
	private static final int SAFE_USES = 3;

	private static int recastIn = -1;
	private static int cooldown;
	private static boolean warned;

	private AutoFish() {}

	static void tick(Minecraft client) {
		MobCounterConfig cfg = MobCounterConfig.get();
		LocalPlayer player = client.player;
		if (!cfg.autofish || player == null || client.gameMode == null) {
			recastIn = -1;
			return;
		}
		if (cooldown > 0) cooldown--;
		InteractionHand hand = rodHand(player);
		if (hand == null) {
			recastIn = -1;
			return;
		}
		ItemStack rod = player.getItemInHand(hand);
		boolean almostBroken = cfg.autofishSaveRod && rod.isDamageableItem() && rod.getMaxDamage() - rod.getDamageValue() <= SAFE_USES;

		FishingHook hook = player.fishing;
		if (hook != null && cooldown == 0 && ((FishingHookAccessor) hook).mobcounter$isBiting()) {
			use(client, player, hand);
			cooldown = AFTER_CAST;
			recastIn = cfg.autofishRecast ? RECAST_DELAY : -1;
			return;
		}
		if (recastIn > 0) {
			recastIn--;
		} else if (recastIn == 0) {
			recastIn = -1;
			if (player.fishing == null && client.gui.screen() == null) {
				// Several rods: move on to the next good rod in the hotbar.
				if (almostBroken && cfg.autofishMultiRod && hand == InteractionHand.MAIN_HAND && switchRod(player, cfg)) {
					hand = InteractionHand.MAIN_HAND;
					almostBroken = false;
				}
				if (almostBroken) {
					if (!warned) player.sendOverlayMessage(Component.translatable("mobcounter.msg.autofish_rod"));
					warned = true;
				} else {
					warned = false;
					use(client, player, hand);
					cooldown = AFTER_CAST;
				}
			}
		}
	}

	private static void use(Minecraft client, LocalPlayer player, InteractionHand hand) {
		client.gameMode.useItem(player, hand);
	}

	/** Selects another fishing rod in the hotbar that isn't about to break; false if there is none. */
	private static boolean switchRod(LocalPlayer player, MobCounterConfig cfg) {
		var inv = player.getInventory();
		for (int i = 0; i < 9; i++) {
			ItemStack s = inv.getItem(i);
			if (s.getItem() instanceof FishingRodItem && !(s.isDamageableItem() && s.getMaxDamage() - s.getDamageValue() <= SAFE_USES)) {
				inv.setSelectedSlot(i);
				return true;
			}
		}
		return false;
	}

	private static @Nullable InteractionHand rodHand(LocalPlayer player) {
		if (player.getMainHandItem().getItem() instanceof FishingRodItem) return InteractionHand.MAIN_HAND;
		if (player.getOffhandItem().getItem() instanceof FishingRodItem) return InteractionHand.OFF_HAND;
		return null;
	}
}
