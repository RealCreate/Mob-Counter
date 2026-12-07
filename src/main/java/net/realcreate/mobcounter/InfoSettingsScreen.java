package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Settings for the info panel: on/off, mod name, size, what to do with boss bars, position and key. */
public class InfoSettingsScreen extends Screen {
	private final @Nullable Screen parent;
	private final KeyBinder keys = new KeyBinder();
	/** While the mouse is on the Size slider (or it is selected), a sample panel shows the size live. */
	private @Nullable ScaleSlider sizeSlider;

	public InfoSettingsScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.info_settings.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		keys.clear();
		MobCounterConfig cfg = MobCounterConfig.get();
		int w = Math.min(260, this.width - 16);
		int x = this.width / 2 - w / 2;
		int rowH = Math.clamp((this.height - 40) / 8, 18, 24);
		int bh = Math.min(20, rowH - 2);
		int y = Math.max(22, (this.height - 8 * rowH) / 2 + 6);

		addRenderableWidget(onOff(x, y, w, bh, "mobcounter.features.info", cfg.infoPanel, v -> cfg.infoPanel = v));
		y += rowH;
		addRenderableWidget(onOff(x, y, w, bh, "mobcounter.features.info_mod", cfg.infoShowMod, v -> cfg.infoShowMod = v));
		y += rowH;
		ScaleSlider size = addRenderableWidget(new ScaleSlider(x, y, w, bh));
		sizeSlider = size;
		size.setTooltip(Tooltip.create(Component.translatable("mobcounter.info_settings.size.tip")));
		y += rowH;
		addRenderableWidget(CycleButton.<Integer>builder(v -> Component.translatable("mobcounter.info_settings.boss." + v), cfg.infoBossBar)
				.withValues(MobCounterConfig.BOSS_BELOW, MobCounterConfig.BOSS_HIDE, MobCounterConfig.BOSS_OVER)
				.withTooltip(v -> Tooltip.create(Component.translatable("mobcounter.info_settings.boss.tip")))
				.create(x, y, w, bh, Component.translatable("mobcounter.info_settings.boss"), (b, v) -> {
					cfg.infoBossBar = v;
					MobCounterConfig.save();
				}));
		y += rowH;
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.info_settings.move"),
						b -> this.minecraft.gui.setScreen(new HudPositionScreen(this, true)))
				.tooltip(Tooltip.create(Component.translatable("mobcounter.info_settings.move.tip")))
				.bounds(x, y, w, bh).build());
		y += rowH;
		addRenderableWidget(keys.button(x, y, w - bh - 4, bh, MobCounterClient.infoKey, "mobcounter.features.key_info"));
		addRenderableWidget(KeyBinder.helpButton(this, x + w - bh, y, bh));
		keys.refresh();
		y += rowH + 4;
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(this.width / 2 - Ui.BOTTOM_BUTTON_W / 2, Math.min(y, this.height - bh - 2), Ui.BOTTOM_BUTTON_W, bh).build());
	}

	private static CycleButton<Boolean> onOff(int x, int y, int w, int h, String key, boolean value, java.util.function.Consumer<Boolean> setter) {
		return CycleButton.onOffBuilder(value)
				.withTooltip(v -> Tooltip.create(Component.translatable(key + ".tip")))
				.create(x, y, w, h, Component.translatable(key), (b, v) -> {
					setter.accept(v);
					MobCounterConfig.save();
				});
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (keys.keyPressed(event)) return true;
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (keys.mouseClicked(event)) return true;
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		return keys.keyReleased(event) || super.keyReleased(event);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		return keys.mouseReleased(event) || super.mouseReleased(event);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, keys.isListening() ? keys.listeningTitle() : this.title,
				this.width / 2, 8, keys.isListening() ? 0xFFFFFF55 : Ui.WHITE);
		if (sizeSlider != null && sizeSlider.isHoveredOrFocused() && !keys.isListening()) {
			InfoPanel.drawPreview(graphics, this.font, partialTick);
		}
	}

	@Override
	public void onClose() {
		MobCounterConfig.save();
		this.minecraft.options.save();
		this.minecraft.gui.setScreen(parent);
	}

	/**
	 * Info panel size: 50% to 150% in 5% steps. The knob follows the mouse smoothly (it doesn't jump from step to
	 * step); the arrow keys move it one step at a time.
	 */
	private static final class ScaleSlider extends AbstractSliderButton {
		private static final float MIN = MobCounterConfig.INFO_SCALE_MIN, MAX = MobCounterConfig.INFO_SCALE_MAX;
		private static final float STEP = MobCounterConfig.INFO_SCALE_STEP;

		ScaleSlider(int x, int y, int w, int h) {
			super(x, y, w, h, Component.empty(), (MobCounterConfig.get().infoScale - MIN) / (MAX - MIN));
			updateMessage();
		}

		private float scale() {
			return MobCounterConfig.roundInfoScale(MIN + (float) this.value * (MAX - MIN));
		}

		@Override
		public boolean keyPressed(KeyEvent event) {
			int dir = event.isLeft() ? -1 : event.isRight() ? 1 : 0;
			if (dir != 0 && isFocused()) {
				float s = Math.clamp(MobCounterConfig.get().infoScale + dir * STEP, MIN, MAX);
				this.value = (s - MIN) / (MAX - MIN);
				applyValue();
				updateMessage();
				return true;
			}
			return super.keyPressed(event);
		}

		@Override
		protected void updateMessage() {
			setMessage(Component.translatable("mobcounter.info_settings.size", Math.round(scale() * 100)));
		}

		@Override
		protected void applyValue() {
			float s = scale();
			if (MobCounterConfig.get().infoScale != s) {
				MobCounterConfig.get().infoScale = s;
				MobCounterConfig.save();
			}
		}
	}
}
