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
		onOff("mobcounter.inv.sort_buttons", cfg.sortButtons, v -> cfg.sortButtons = v);
		Integer[] orders = {InventoryTools.ORDER_TYPE, InventoryTools.ORDER_NAME, InventoryTools.ORDER_AMOUNT};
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
		key(MobCounterClient.sortKey, "mobcounter.inv.sort_key");

		header("mobcounter.inv.layout");
		onlyIf(on);
		onOff("mobcounter.inv.layout_buttons", cfg.layoutButtons, v -> cfg.layoutButtons = v);
		onOff("mobcounter.inv.layout_similar", cfg.layoutSimilar, v -> cfg.layoutSimilar = v);
		key(MobCounterClient.layoutKey, "mobcounter.inv.layout_key");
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
							MobCounterConfig.save();
							rebuild();
						})
				.tooltip(Tooltip.create(Component.translatable("mobcounter.inv.clear.tip")))
				.bounds(x, y, w, h).build());
	}
}
