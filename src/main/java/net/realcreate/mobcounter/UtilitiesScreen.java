package net.realcreate.mobcounter;

import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Main menu → Utilities: freecam, autofish, autoclicker, quickcraft, shulker box preview, Mouse Tweaks, the inventory tools, and macro keys. */
public class UtilitiesScreen extends RowsScreen {
	public UtilitiesScreen(@Nullable Screen parent) {
		super(parent, Component.translatable("mobcounter.utils.title"));
	}

	@Override
	protected void build() {
		MobCounterConfig cfg = MobCounterConfig.get();
		header("mobcounter.utils.freecam");
		key(MobCounterClient.freecamKey, "mobcounter.utils.freecam_key");
		Float[] speeds = new Float[MobCounterConfig.FREECAM_SPEEDS.length];
		float current = MobCounterConfig.FREECAM_SPEEDS[0];
		for (int i = 0; i < speeds.length; i++) {
			speeds[i] = MobCounterConfig.FREECAM_SPEEDS[i];
			if (Math.abs(speeds[i] - cfg.freecamSpeed) < Math.abs(current - cfg.freecamSpeed)) current = speeds[i];
		}
		float start = current;
		widget((x, y, w, h) -> CycleButton.<Float>builder(v -> Component.literal(trim(v) + "×"), start)
				.withValues(speeds)
				.withTooltip(v -> tip("mobcounter.utils.freecam_speed"))
				.create(x, y, w, h, Component.translatable("mobcounter.utils.freecam_speed"), (b, v) -> {
					cfg.freecamSpeed = v;
					MobCounterConfig.save();
				}));
		onOff("mobcounter.utils.freecam_damage", cfg.freecamExitOnDamage, v -> cfg.freecamExitOnDamage = v);
		header("mobcounter.utils.fishing");
		onOffParent("mobcounter.utils.autofish", cfg.autofish, v -> cfg.autofish = v);
		onlyIf(cfg.autofish);
		onOff("mobcounter.utils.recast", cfg.autofishRecast, v -> cfg.autofishRecast = v);
		onlyIf(cfg.autofish);
		onOff("mobcounter.utils.save_rod", cfg.autofishSaveRod, v -> cfg.autofishSaveRod = v);
		onlyIf(cfg.autofish);
		onOff("mobcounter.utils.multi_rod", cfg.autofishMultiRod, v -> cfg.autofishMultiRod = v);
		key(MobCounterClient.autofishKey, "mobcounter.utils.autofish_key");
		header("mobcounter.utils.autoclick_header");
		key(MobCounterClient.autoclickKey, "mobcounter.utils.autoclick_key");
		button("mobcounter.utils.autoclick", () -> GameCompat.setScreen(new AutoClickerScreen(this)));
		header("mobcounter.utils.inventory");
		onOff("mobcounter.utils.quickcraft", cfg.quickcraft, v -> cfg.quickcraft = v);
		onOff("mobcounter.utils.shulker", cfg.shulkerPreview, v -> cfg.shulkerPreview = v);
		button("mobcounter.utils.mouse_tweaks", () -> GameCompat.setScreen(new MouseTweaksScreen(this)));
		button("mobcounter.utils.inventory_tools", () -> GameCompat.setScreen(new InventoryToolsScreen(this)));
		button("mobcounter.utils.item_moving", () -> GameCompat.setScreen(new ItemMovingScreen(this)));
		button("mobcounter.utils.refill_craft", () -> GameCompat.setScreen(new RefillCraftScreen(this)));
		header("mobcounter.utils.macros_header");
		button("mobcounter.utils.macros", () -> GameCompat.setScreen(new MacrosScreen(this)));
	}

	private static String trim(float v) {
		return v == Math.floor(v) ? String.valueOf((int) v) : String.valueOf(v);
	}
}
