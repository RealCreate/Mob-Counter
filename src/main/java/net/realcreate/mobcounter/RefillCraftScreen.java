package net.realcreate.mobcounter;

import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Utilities → Refill, crafting, trading...: see {@link AutoRefill}, {@link CraftHelper} and {@link TradeHelper}. */
public class RefillCraftScreen extends RowsScreen {
	public RefillCraftScreen(@Nullable Screen parent) {
		super(parent, Component.translatable("mobcounter.refill.title"));
	}

	@Override
	protected void build() {
		MobCounterConfig cfg = MobCounterConfig.get();
		boolean on = !InventoryTools.otherModInstalled();
		header(on ? "mobcounter.refill.hand" : "mobcounter.inv.other_mod");
		onlyIf(on);
		onOffParent("mobcounter.refill.auto", cfg.autoRefill, v -> cfg.autoRefill = v);
		onlyIf(on && cfg.autoRefill);
		onOff("mobcounter.refill.similar", cfg.refillSimilar, v -> cfg.refillSimilar = v);
		Integer[] uses = new Integer[MobCounterConfig.REFILL_USES.length];
		for (int i = 0; i < uses.length; i++) uses[i] = MobCounterConfig.REFILL_USES[i];
		onlyIf(on && cfg.autoRefill);
		widget((x, y, w, h) -> CycleButton.<Integer>builder(v -> v == 0
						? Component.translatable("mobcounter.refill.uses.never") : Component.translatable("mobcounter.refill.uses.n", v), cfg.refillToolUses)
				.withValues(uses)
				.withTooltip(v -> tip("mobcounter.refill.uses"))
				.create(x, y, w, h, Component.translatable("mobcounter.refill.uses"), (b, v) -> {
					cfg.refillToolUses = v;
					MobCounterConfig.save();
				}));

		header("mobcounter.refill.crafting");
		onlyIf(on);
		onOff("mobcounter.refill.continuous", cfg.craftContinuous, v -> cfg.craftContinuous = v);
		onlyIf(on);
		onOff("mobcounter.refill.panel", cfg.craftRecipePanel, v -> cfg.craftRecipePanel = v);
		key(MobCounterClient.craftAllKey, "mobcounter.refill.craft_all_key");

		header("mobcounter.refill.trading");
		onlyIf(on);
		onOff("mobcounter.refill.trade", cfg.tradeTools, v -> cfg.tradeTools = v);
	}
}
