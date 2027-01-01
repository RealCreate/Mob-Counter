package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.OptionalLong;

/** Asks for the seed of the world you are in, for {@link SeedOres}, and says whether it fits when that can be checked. */
public class SeedScreen extends ModScreen {
	private final Screen parent;
	/** The world the seed is for (see {@link SeedOres#seedKey}). */
	private final String key;
	private EditBox seed;
	private Button save;

	public SeedScreen(Screen parent, String key) {
		super(Component.translatable("mobcounter.xray.seed.title"));
		this.parent = parent;
		this.key = key;
	}

	@Override
	protected void init() {
		String saved = MobCounterConfig.get().xraySeeds.get(key);
		String text = seed != null ? seed.getValue() : saved != null ? saved : "";
		int w = Math.min(240, this.width - 20);
		int x = this.width / 2 - w / 2;
		int y = this.height / 2 - 20;
		seed = new EditBox(this.font, x, y, w, 20, this.title);
		seed.setMaxLength(64);
		seed.setHint(Component.translatable("mobcounter.xray.seed.hint"));
		seed.setValue(text);
		seed.setResponder(v -> save.active = !v.isBlank());
		addRenderableWidget(seed);
		int bw = (w - 8) / 3;
		save = addRenderableWidget(Button.builder(Component.translatable("mobcounter.xray.seed.save"), b -> store(seed.getValue().trim()))
				.bounds(x, y + 42, bw, 20).build());
		save.active = !text.isBlank();
		Button remove = addRenderableWidget(Button.builder(Component.translatable("mobcounter.xray.seed.remove"), b -> store(""))
				.bounds(x + bw + 4, y + 42, bw, 20).build());
		remove.active = saved != null;
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(x + w - bw, y + 42, bw, 20).build());
		setInitialFocus(seed);
		seed.setHighlightPos(0); // typing replaces the old seed
	}

	private void store(String text) {
		if (text.isEmpty()) MobCounterConfig.get().xraySeeds.remove(key);
		else MobCounterConfig.get().xraySeeds.put(key, text);
		MobCounterConfig.save();
		onClose();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation() && save.active && seed.isFocused()) {
			store(seed.getValue().trim());
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	protected void drawScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.drawScreen(graphics, mouseX, mouseY, partialTick);
		int middle = this.width / 2, y = this.height / 2;
		graphics.centeredText(this.font, this.title, middle, y - 50, Ui.WHITE);
		graphics.centeredText(this.font, Component.translatable("mobcounter.xray.seed.message"), middle, y - 36, Ui.GRAY);
		OptionalLong typed = SeedOres.parse(seed.getValue());
		if (typed.isEmpty()) return;
		switch (SeedOres.check(this.minecraft, typed.getAsLong())) {
			case RIGHT -> graphics.centeredText(this.font, Component.translatable("mobcounter.xray.seed.right"), middle, y + 6, 0xFF55FF55);
			case WRONG -> graphics.centeredText(this.font, Component.translatable("mobcounter.xray.seed.wrong"), middle, y + 6, 0xFFFFAA00);
			case UNKNOWN -> graphics.centeredText(this.font, Component.translatable("mobcounter.xray.seed.unknown"), middle, y + 6, Ui.GRAY);
		}
	}

	@Override
	public void onClose() {
		GameCompat.setScreen(parent);
	}
}
