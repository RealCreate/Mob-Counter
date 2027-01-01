package net.realcreate.mobcounter;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

/**
 * A text box for one value (a number or a colour code). Clicking it selects the old value, so typing replaces it;
 * in a normal text box "12" typed behind a 4 makes 412, which isn't used. A second click puts the cursor somewhere.
 * When you leave the box it shows the value that is really in use.
 */
final class ValueBox extends EditBox {
	private final Supplier<String> inUse;

	ValueBox(Font font, int x, int y, int w, int h, Component name, Supplier<String> inUse) {
		super(font, x, y, w, h, name);
		this.inUse = inUse;
	}

	@Override
	public void setFocused(boolean focused) {
		boolean was = isFocused();
		super.setFocused(focused);
		if (focused && !was) {
			moveCursorToEnd(false);
			setHighlightPos(0);
		} else if (!focused && was && !getValue().equals(inUse.get())) {
			setValue(inUse.get());
		}
	}
}
