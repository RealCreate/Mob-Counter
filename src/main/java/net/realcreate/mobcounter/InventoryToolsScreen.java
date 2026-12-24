package net.realcreate.mobcounter;

import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Utilities → Sorting and layout...: the sort buttons and the saved inventory layout (see {@link InventoryTools}). */
public class InventoryToolsScreen extends RowsScreen {
	public InventoryToolsScreen(@Nullable Screen parent) {
		super(parent, Component.translatable("mobcounter.inv.title"));
	}

	@Override
	protected void build() {
		MobCounterConfig cfg = MobCounterConfig.get();
		boolean on = !InventoryTools.otherModInstalled();
		header(on ? "mobcounter.inv.sorting" : "mobcounter.inv.other_mod");
		onlyIf(on);
		onOffParent("mobcounter.inv.sort_buttons", cfg.sortButtons, v -> cfg.sortButtons = v);
		Integer[] orders = {InventoryTools.ORDER_TYPE, InventoryTools.ORDER_NAME, InventoryTools.ORDER_AMOUNT, InventoryTools.ORDER_ID};
		onlyIf(on);
		widget((x, y, w, h) -> CycleButton.<Integer>builder(v -> Component.translatable("mobcounter.inv.order." + v), cfg.sortOrder)
				.withValues(orders)
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.inv.order.tip")))
				.create(x, y, w, h, Component.translatable("mobcounter.inv.order"), (b, v) -> {
					cfg.sortOrder = v;
					MobCounterConfig.save();
				}));
		onlyIf(on);
		onOff("mobcounter.inv.sort_hotbar", cfg.sortHotbar, v -> cfg.sortHotbar = v);
		onlyIf(on);
		onOff("mobcounter.inv.sort_restock", cfg.sortRestock, v -> cfg.sortRestock = v);
		onlyIf(on && cfg.sortButtons);
		onOff("mobcounter.inv.sort_lines", cfg.sortLineButtons, v -> cfg.sortLineButtons = v);
		key(MobCounterClient.sortKey, "mobcounter.inv.sort_key");
		key(MobCounterClient.sortColumnsKey, "mobcounter.inv.sort_columns_key");
		key(MobCounterClient.sortRowsKey, "mobcounter.inv.sort_rows_key");

		header("mobcounter.inv.layout");
		onlyIf(on);
		onOff("mobcounter.inv.layout_buttons", cfg.layoutButtons, v -> cfg.layoutButtons = v);
		onOff("mobcounter.inv.layout_similar", cfg.layoutSimilar, v -> cfg.layoutSimilar = v);
		key(MobCounterClient.layoutKey, "mobcounter.inv.layout_key");
		key(MobCounterClient.nextGearKey, "mobcounter.inv.next_gear_key");
		for (int i = 0; i < MobCounterClient.GEAR_KEYS.length; i++) {
			key(MobCounterClient.GEAR_KEYS[i], "mobcounter.inv.gear_key" + (i + 1));
		}
		boolean inWorld = this.minecraft != null && this.minecraft.player != null;
		onlyIf(inWorld);
		button("mobcounter.inv.save_now", () -> {
			InventoryTools.saveLayout(this.minecraft);
			rebuild();
		});
		onlyIf(InventoryTools.hasLayout());
		widget((x, y, w, h) -> net.minecraft.client.gui.components.Button.builder(
						Component.translatable("mobcounter.inv.clear", cfg.inventoryLayout.size()), b -> {
							cfg.inventoryLayout.clear();
							cfg.gearSets.remove(String.valueOf(cfg.gearSet));
							MobCounterConfig.save();
							rebuild();
						})
				.tooltip(Tooltip.create(Component.translatable("mobcounter.inv.clear.tip")))
				.bounds(x, y, w, h).build());
	}
}
