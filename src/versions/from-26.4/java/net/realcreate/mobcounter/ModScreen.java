package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Base of Mob Counter's screens. 26.4 changed what the game passes to a screen when drawing it, so screens draw in
 * {@link #drawScreen} and {@link #drawBackground}, which are the same in every version.
 */
public abstract class ModScreen extends Screen {
	protected ModScreen(Component title) {
		super(title);
	}

	@Override
	public final void extractRenderState(GuiGraphicsExtractor graphics) {
		drawScreen(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
	}

	@Override
	public final void extractBackground(GuiGraphicsExtractor graphics) {
		drawBackground(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
	}

	/** Draws the screen's widgets; screens add their own things before or after. */
	protected void drawScreen(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics);
		Theme.drawWidgets(this, graphics);
	}

	/** Draws what is behind the screen (vanilla's blur or menu background). */
	protected void drawBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractBackground(graphics);
		Theme.drawBackground(this, graphics);
	}
}
