package net.realcreate.mobcounter;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/** Utilities → Autoclicker...: what to click (attack, use, jump), how fast, and when not to. */
public class AutoClickerScreen extends RowsScreen {
	public AutoClickerScreen(@Nullable Screen parent) {
		super(parent, Component.translatable("mobcounter.autoclick.title"));
	}

	@Override
	protected void build() {
		MobCounterConfig cfg = MobCounterConfig.get();

		header("mobcounter.autoclick.attack_header");
		onOffParent("mobcounter.autoclick.attack", cfg.autoclickAttack, v -> cfg.autoclickAttack = v);
		onlyIf(cfg.autoclickAttack);
		widget((x, y, w, h) -> CycleButton.<Integer>builder(v -> Component.translatable("mobcounter.autoclick.mode." + v), cfg.autoclickAttackMode)
				.withValues(AutoClicker.SPAM, AutoClicker.CHARGED, AutoClicker.HOLD)
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.autoclick.mode." + v + ".tip")))
				.create(x, y, w, h, Component.translatable("mobcounter.autoclick.mode"), (b, v) -> {
					cfg.autoclickAttackMode = v;
					MobCounterConfig.save();
					this.minecraft.execute(this::rebuild);
				}));
		onlyIf(cfg.autoclickAttack && cfg.autoclickAttackMode == AutoClicker.SPAM);
		delay(cfg.autoclickAttackDelay, v -> cfg.autoclickAttackDelay = v);
		onlyIf(cfg.autoclickAttack);
		onOff("mobcounter.autoclick.mobs_only", cfg.autoclickMobsOnly, v -> cfg.autoclickMobsOnly = v);
		onlyIf(cfg.autoclickAttack);
		onOff("mobcounter.autoclick.protect", cfg.autoclickProtect, v -> cfg.autoclickProtect = v);
		onlyIf(cfg.autoclickAttack);
		onOff("mobcounter.autoclick.shield", cfg.autoclickShield, v -> cfg.autoclickShield = v);
		onlyIf(cfg.autoclickAttack);
		onOff("mobcounter.autoclick.save_tool", cfg.autoclickSaveTool, v -> cfg.autoclickSaveTool = v);

		header("mobcounter.autoclick.use_header");
		onOffParent("mobcounter.autoclick.use", cfg.autoclickUse, v -> cfg.autoclickUse = v);
		onlyIf(cfg.autoclickUse);
		holdOrClick(cfg.autoclickUseHold, v -> cfg.autoclickUseHold = v);
		onlyIf(cfg.autoclickUse && !cfg.autoclickUseHold);
		delay(cfg.autoclickUseDelay, v -> cfg.autoclickUseDelay = v);

		header("mobcounter.autoclick.jump_header");
		onOffParent("mobcounter.autoclick.jump", cfg.autoclickJump, v -> cfg.autoclickJump = v);
		onlyIf(cfg.autoclickJump);
		holdOrClick(cfg.autoclickJumpHold, v -> cfg.autoclickJumpHold = v);
		onlyIf(cfg.autoclickJump && !cfg.autoclickJumpHold);
		delay(cfg.autoclickJumpDelay, v -> cfg.autoclickJumpDelay = v);

		header("mobcounter.autoclick.general_header");
		key(MobCounterClient.autoclickKey, "mobcounter.utils.autoclick_key");
		onOff("mobcounter.autoclick.background", cfg.autoclickBackground, v -> cfg.autoclickBackground = v);
		onOff("mobcounter.autoclick.low_health", cfg.autoclickLowHealth, v -> cfg.autoclickLowHealth = v);
		onOffParent("mobcounter.autoclick.hud", cfg.autoclickHud, v -> cfg.autoclickHud = v);
		onlyIf(cfg.autoclickHud);
		widget((x, y, w, h) -> CycleButton.<Integer>builder(v -> Component.translatable("mobcounter.autoclick.corner." + v), cfg.autoclickHudCorner)
				.withValues(0, 1, 2, 3)
				.create(x, y, w, h, Component.translatable("mobcounter.autoclick.corner"), (b, v) -> {
					cfg.autoclickHudCorner = v;
					MobCounterConfig.save();
				}));
	}

	/** "Hold down" / "Click" button (rebuilds the screen: the speed slider only matters when clicking). */
	private void holdOrClick(boolean hold, Consumer<Boolean> setter) {
		widget((x, y, w, h) -> CycleButton.<Boolean>builder(v -> Component.translatable(v ? "mobcounter.autoclick.hold" : "mobcounter.autoclick.click"), hold)
				.withValues(false, true)
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.autoclick.how.tip")))
				.create(x, y, w, h, Component.translatable("mobcounter.autoclick.how"), (b, v) -> {
					setter.accept(v);
					MobCounterConfig.save();
					this.minecraft.execute(this::rebuild);
				}));
	}

	private void delay(int value, Consumer<Integer> setter) {
		widget((x, y, w, h) -> {
			DelaySlider s = new DelaySlider(x, y, w, h, value, setter);
			s.setTooltip(Tooltip.create(Component.translatable("mobcounter.autoclick.delay.tip")));
			return s;
		});
	}

	/** Time between clicks: 1 to 40 ticks, also shown as clicks per second. */
	private static final class DelaySlider extends AbstractSliderButton {
		private static final int MIN = AutoClicker.MIN_DELAY, MAX = AutoClicker.MAX_DELAY;
		private final Consumer<Integer> setter;

		DelaySlider(int x, int y, int w, int h, int ticks, Consumer<Integer> setter) {
			super(x, y, w, h, Component.empty(), (ticks - MIN) / (double) (MAX - MIN));
			this.setter = setter;
			updateMessage();
		}

		private int ticks() {
			return (int) Math.round(MIN + this.value * (MAX - MIN));
		}

		@Override
		protected void updateMessage() {
			int t = ticks();
			double cps = 20.0 / t;
			String perSecond = cps == Math.floor(cps) ? String.valueOf((int) cps) : String.format(java.util.Locale.ROOT, "%.1f", cps);
			setMessage(Component.translatable("mobcounter.autoclick.delay", t, perSecond));
		}

		@Override
		protected void applyValue() {
			setter.accept(ticks());
			MobCounterConfig.save();
		}
	}
}
