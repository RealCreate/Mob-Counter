package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Explains how to set keys and key combinations ("Ctrl + B", "G → H"), with examples. */
public class KeyHelpScreen extends Screen {
	private static final String[] SECTIONS = {"single", "combo", "order", "remove", "where"};

	private final @Nullable Screen parent;
	private final List<Line> lines = new ArrayList<>();
	private int scroll;

	private record Line(FormattedCharSequence text, boolean header) {}

	public KeyHelpScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.keys.help.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		lines.clear();
		int w = Math.min(320, this.width - 24);
		for (String s : SECTIONS) {
			for (FormattedCharSequence l : this.font.split(Component.translatable("mobcounter.keys.help." + s + ".title"), w)) {
				lines.add(new Line(l, true));
			}
			for (FormattedCharSequence l : this.font.split(Component.translatable("mobcounter.keys.help." + s), w)) {
				lines.add(new Line(l, false));
			}
			lines.add(new Line(FormattedCharSequence.EMPTY, false));
		}
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(this.width / 2 - Ui.BOTTOM_BUTTON_W / 2, this.height - 26, Ui.BOTTOM_BUTTON_W, 20).build());
	}

	private int visibleLines() {
		return Math.max(1, (this.height - 26 - 28) / (this.font.lineHeight + 2));
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		scroll = Math.clamp(scroll - (int) Math.signum(scrollY) * 2, 0, Math.max(0, lines.size() - visibleLines()));
		return true;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, this.title, this.width / 2, 8, Ui.WHITE);
		int w = Math.min(320, this.width - 24);
		int x = this.width / 2 - w / 2;
		int y = 24;
		int end = Math.min(lines.size(), scroll + visibleLines());
		for (int i = scroll; i < end; i++) {
			Line l = lines.get(i);
			graphics.text(this.font, l.text(), x, y, l.header() ? Ui.HEADER : 0xFFDDDDDD, true);
			y += this.font.lineHeight + 2;
		}
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}
}
