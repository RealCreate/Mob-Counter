package net.realcreate.mobcounter;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Utilities → Moving items and locks...: Item Scroller moves, move and throw keys, locked slots (see {@link ItemMover}, {@link SlotLocks}). */
public class ItemMovingScreen extends RowsScreen {
	public ItemMovingScreen(@Nullable Screen parent) {
		super(parent, Component.translatable("mobcounter.move.title"));
	}

	@Override
	protected void build() {
		MobCounterConfig cfg = MobCounterConfig.get();
		boolean scroller = !ItemMover.otherModInstalled();
		header(scroller ? "mobcounter.move.mouse" : "mobcounter.move.other_mod");
		onlyIf(scroller);
		onOffParent("mobcounter.move.on", cfg.itemMover, v -> cfg.itemMover = v);
		boolean mover = scroller && cfg.itemMover;
		onlyIf(mover);
		onOff("mobcounter.move.scroll", cfg.moveScroll, v -> cfg.moveScroll = v);
		onlyIf(mover);
		onOff("mobcounter.move.click", cfg.moveClick, v -> cfg.moveClick = v);
		onlyIf(mover);
		onOff("mobcounter.move.drag", cfg.moveDrag, v -> cfg.moveDrag = v);
		onlyIf(mover);
		onOff("mobcounter.move.drop", cfg.moveDrop, v -> cfg.moveDrop = v);
		key(MobCounterClient.moverKey, "mobcounter.move.key");

		boolean on = !InventoryTools.otherModInstalled();
		header(on ? "mobcounter.move.all" : "mobcounter.inv.other_mod");
		onlyIf(on);
		onOff("mobcounter.move.buttons", cfg.moveButtons, v -> cfg.moveButtons = v);
		onlyIf(on);
		onOff("mobcounter.move.hotbar", cfg.moveHotbar, v -> cfg.moveHotbar = v);
		key(MobCounterClient.moveMatchingKey, "mobcounter.move.matching_key");
		key(MobCounterClient.moveAllKey, "mobcounter.move.all_key");
		key(MobCounterClient.throwKey, "mobcounter.move.throw_key");
		onlyIf(on);
		onOff("mobcounter.move.highlight", cfg.highlightSame, v -> cfg.highlightSame = v);

		header("mobcounter.move.locks");
		onlyIf(on);
		onOff("mobcounter.move.lock_button", cfg.lockButton, v -> cfg.lockButton = v);
		onlyIf(on);
		onOff("mobcounter.move.lock_protect", cfg.lockProtect, v -> cfg.lockProtect = v);
		onlyIf(on);
		onOff("mobcounter.move.lock_empty", cfg.lockKeepEmpty, v -> cfg.lockKeepEmpty = v);
		key(MobCounterClient.lockKey, "mobcounter.move.lock_key");
	}
}
