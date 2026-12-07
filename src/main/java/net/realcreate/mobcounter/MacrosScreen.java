package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Utilities → Macros: for each macro a key and the text it sends (a chat message or a /command; several
 * separated by ;;). The button at the top switches between the macros for all worlds and the ones for only the
 * world or server you are in (those win there; an empty one falls back to the all-worlds text). Shows as many
 * macros as fit, with page buttons on small windows.
 */
public class MacrosScreen extends Screen {
	private final @Nullable Screen parent;
	private final KeyBinder keys = new KeyBinder();
	private int page, pages = 1, pageY;
	/** The world or server you are in (null on the title screen), and whether its own macros are being edited. */
	private final @Nullable String world;
	private final String worldName;
	private boolean thisWorld;

	public MacrosScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.macros.title"));
		this.parent = parent;
		Minecraft client = Minecraft.getInstance();
		this.world = Macros.worldKey(client);
		this.worldName = world == null ? "" : Macros.worldName(client);
		// In a world that already has its own macros, start on those.
		this.thisWorld = world != null && MobCounterConfig.get().worldMacros.containsKey(world);
	}

	@Override
	protected void init() {
		keys.clear();
		int w = Math.min(360, this.width - 16);
		int x = this.width / 2 - w / 2;
		Button scope = addRenderableWidget(Button.builder(scopeLabel(), b -> {
					thisWorld = !thisWorld;
					rebuild();
				})
				.tooltip(Tooltip.create(Component.translatable(world == null ? "mobcounter.macros.scope.no_world" : "mobcounter.macros.scope.tip")))
				.bounds(x, 33, w, 20).build());
		scope.active = world != null;
		int top = 57;
		int bh = 20;
		int bottom = this.height - bh - 6;
		int rowH = 22;
		int perPage = Math.max(1, Math.min(Macros.COUNT, (bottom - 4 - top) / rowH));
		if (perPage < Macros.COUNT) {
			// Room for the "Page 1 of 2" line above the buttons.
			perPage = Math.max(1, (bottom - 16 - top) / rowH);
		}
		pages = (Macros.COUNT + perPage - 1) / perPage;
		pageY = bottom - 12;
		page = Math.clamp(page, 0, pages - 1);
		int keyW = Math.min(130, w / 3);
		int y = top;
		for (int i = page * perPage; i < Macros.COUNT && i < (page + 1) * perPage; i++) {
			int index = i;
			addRenderableWidget(keys.button(x, y, keyW, bh, Macros.KEYS[i], "mobcounter.macros.macro" + (i + 1)));
			EditBox box = new EditBox(this.font, x + keyW + 4, y + 1, w - keyW - 4, bh - 2, Component.translatable("mobcounter.macros.text"));
			box.setMaxLength(512);
			String shared = Macros.text(i).trim();
			if (shared.length() > 28) shared = shared.substring(0, 27) + "…";
			if (thisWorld && world != null) {
				// Empty here = the all-worlds text is used: show it greyed out as the hint.
				box.setHint(shared.isEmpty() ? Component.translatable("mobcounter.macros.hint_world")
						: Component.translatable("mobcounter.macros.hint_uses", shared));
				box.setValue(Macros.worldText(world, i));
				box.setResponder(v -> Macros.setWorldText(world, worldName, index, v));
			} else {
				box.setHint(Component.translatable(i == 0 ? "mobcounter.macros.hint_first" : "mobcounter.macros.hint"));
				box.setValue(Macros.text(i));
				box.setResponder(v -> Macros.setText(index, v));
			}
			addRenderableWidget(box);
			y += rowH;
		}
		keys.refresh();

		int half = 70;
		if (pages > 1) {
			Button prev = addRenderableWidget(Button.builder(Component.literal("<"), b -> {
				page--;
				rebuild();
			}).bounds(x, bottom, 20, bh).build());
			Button next = addRenderableWidget(Button.builder(Component.literal(">"), b -> {
				page++;
				rebuild();
			}).bounds(x + w - 20, bottom, 20, bh).build());
			prev.active = page > 0;
			next.active = page < pages - 1;
		}
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(this.width / 2 - half, bottom, half * 2, bh).build());
	}

	private Component scopeLabel() {
		return thisWorld && world != null
				? Component.translatable("mobcounter.macros.scope.world", worldName)
				: Component.translatable("mobcounter.macros.scope.all");
	}

	private void rebuild() {
		MobCounterConfig.save();
		clearWidgets();
		init();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		return keys.keyPressed(event) || super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		return keys.mouseClicked(event) || super.mouseClicked(event, doubleClick);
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
		if (keys.isListening()) {
			graphics.centeredText(this.font, keys.listeningTitle(), this.width / 2, 8, 0xFFFFFF55);
		} else {
			graphics.centeredText(this.font, this.title, this.width / 2, 8, Ui.WHITE);
		}
		graphics.centeredText(this.font, Component.translatable("mobcounter.macros.help"), this.width / 2, 21, Ui.GRAY);
		if (pages > 1) {
			graphics.centeredText(this.font, Component.translatable("mobcounter.macros.page", page + 1, pages), this.width / 2, pageY, Ui.GRAY);
		}
	}

	@Override
	public void onClose() {
		MobCounterConfig.save();
		this.minecraft.options.save();
		this.minecraft.gui.setScreen(parent);
	}
}
