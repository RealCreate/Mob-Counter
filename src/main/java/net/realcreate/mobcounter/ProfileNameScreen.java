package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Asks for a name, then saves the current settings as a new profile with that name. */
public class ProfileNameScreen extends Screen {
	private final FeaturesScreen parent;
	private EditBox name;
	private Button save;

	public ProfileNameScreen(FeaturesScreen parent) {
		super(Component.translatable("mobcounter.profile_name.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int w = Math.min(200, this.width - 20);
		int x = this.width / 2 - w / 2;
		int y = this.height / 2 - 20;
		name = new EditBox(this.font, x, y, w, 20, this.title);
		name.setMaxLength(24);
		name.setHint(Component.translatable("mobcounter.profile_name.hint"));
		name.setResponder(v -> save.active = !v.isBlank());
		addRenderableWidget(name);
		int bw = (w - 4) / 2;
		save = addRenderableWidget(Button.builder(Component.translatable("mobcounter.profile_name.save"), b -> done())
				.bounds(x, y + 28, bw, 20).build());
		save.active = false;
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(x + w - bw, y + 28, bw, 20).build());
		setInitialFocus(name);
	}

	private void done() {
		String n = name.getValue().trim();
		if (n.isEmpty()) return;
		MobCounterConfig.saveAsProfile(n);
		parent.afterProfileChange();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isConfirmation() && save.active) {
			done();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, this.title, this.width / 2, this.height / 2 - 50, Ui.WHITE);
		graphics.centeredText(this.font, Component.translatable("mobcounter.profile_name.message"), this.width / 2, this.height / 2 - 36, Ui.GRAY);
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}
}
