package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The first settings screen (from Mod Menu or the settings key): one button per part of the mod, each with an
 * icon and a short line saying what it is, so every setting is easy to find:
 * Mobs, Chest tracker, Info panel and Other tools.
 */
public class MainMenuScreen extends Screen {
	/** {@code icon} makes the item to show; items can only be made once a world is loaded. */
	private record Section(String id, Supplier<ItemStack> icon, Function<Screen, Screen> open) {}

	private final @Nullable Screen parent;
	private final List<Drawn> drawn = new ArrayList<>();

	/** Icon and description drawn next to / under a section button. */
	private record Drawn(@Nullable ItemStack icon, int iconX, int iconY, List<FormattedCharSequence> lines, int textX, int textY) {}

	public MainMenuScreen(@Nullable Screen parent) {
		super(Component.translatable("mobcounter.menu.title"));
		this.parent = parent;
	}

	private static List<Section> sections() {
		return List.of(
				new Section("mobs", () -> new ItemStack(Items.ZOMBIE_HEAD), SettingsScreen::new),
				new Section("chests", () -> new ItemStack(Items.CHEST), p -> new ChestSearchScreen(p, ChestSearchScreen.TAB_SETTINGS)),
				new Section("info", () -> new ItemStack(Items.SPYGLASS), InfoSettingsScreen::new),
				new Section("tools", () -> new ItemStack(Items.SPAWNER), FeaturesScreen::new));
	}

	@Override
	protected void init() {
		drawn.clear();
		List<Section> sections = sections();
		int w = Math.min(280, this.width - 16);
		int x = this.width / 2 - w / 2 + 12;
		int bw = w - 24;
		// Each section: a button and up to two lines of description; leave the description out on short windows.
		int sectionH = Math.clamp((this.height - 70) / sections.size(), 24, 50);
		boolean descriptions = sectionH >= 44;
		int y = Math.max(24, (this.height - sections.size() * sectionH - 30) / 2 + 8);
		for (Section s : sections) {
			Component name = Component.translatable("mobcounter.menu." + s.id());
			Component desc = Component.translatable("mobcounter.menu." + s.id() + ".desc");
			addRenderableWidget(Button.builder(name, b -> this.minecraft.gui.setScreen(s.open().apply(this)))
					.tooltip(Tooltip.create(desc))
					.bounds(x, y, bw, 20).build());
			List<FormattedCharSequence> lines = descriptions ? this.font.split(desc, bw) : List.of();
			if (lines.size() > 2) lines = lines.subList(0, 2);
			// On the title screen (no world yet) items can't be made: no icons there.
			drawn.add(new Drawn(Ui.itemsReady() ? s.icon().get() : null, x - 20, y + 2, lines, x, y + 23));
			y += sectionH;
		}
		int half = (w - 4) / 2;
		int by = Math.min(y + 4, this.height - 24);
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.menu.keys_help"),
						b -> this.minecraft.gui.setScreen(new KeyHelpScreen(this)))
				.bounds(this.width / 2 - w / 2, by, half, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(this.width / 2 - w / 2 + w - half, by, half, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		graphics.centeredText(this.font, this.title, this.width / 2, 8, Ui.WHITE);
		for (Drawn d : drawn) {
			if (d.icon() != null) graphics.item(d.icon(), d.iconX(), d.iconY());
			int ty = d.textY();
			for (FormattedCharSequence line : d.lines()) {
				graphics.text(this.font, line, d.textX(), ty, Ui.GRAY, true);
				ty += this.font.lineHeight + 1;
			}
		}
	}

	@Override
	public void onClose() {
		MobCounterConfig.save();
		this.minecraft.gui.setScreen(parent);
	}
}
