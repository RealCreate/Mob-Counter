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
				new Section("tools", () -> new ItemStack(Items.SPAWNER), FeaturesScreen::new),
				new Section("visuals", () -> new ItemStack(Items.GLOWSTONE), VisualsScreen::new),
				new Section("xray", () -> new ItemStack(Items.DIAMOND_ORE), XraySettingsScreen::new),
				new Section("utils", () -> new ItemStack(Items.FISHING_ROD), UtilitiesScreen::new));
	}

	@Override
	protected void init() {
		drawn.clear();
		List<Section> sections = sections();
		int w = Math.min(280, this.width - 16);
		// Two columns of buttons when one column doesn't fit (small windows, big GUI scale).
		boolean twoCols = sections.size() * 24 + 60 > this.height && this.width >= 300;
		int perCol = twoCols ? (sections.size() + 1) / 2 : sections.size();
		int colW = twoCols ? Math.min(200, (this.width - 16 - 28) / 2) : w;
		int bw = colW - 24;
		// Each section: a button and up to two lines of description; leave the description out on short windows.
		int sectionH = Math.clamp((this.height - 70) / perCol, 22, 50);
		boolean descriptions = sectionH >= 44;
		int top = Math.max(24, (this.height - perCol * sectionH - 30) / 2 + 8);
		int y = top;
		int maxY = top;
		for (int i = 0; i < sections.size(); i++) {
			Section s = sections.get(i);
			int col = twoCols && i >= perCol ? 1 : 0;
			int row = twoCols ? i % perCol : i;
			int x = twoCols ? this.width / 2 - colW - 4 + col * (colW + 8) + 20 : this.width / 2 - w / 2 + 12;
			y = top + row * sectionH;
			Component name = Component.translatable("mobcounter.menu." + s.id());
			Component desc = Component.translatable("mobcounter.menu." + s.id() + ".desc");
			addRenderableWidget(Button.builder(name, b -> this.minecraft.gui.setScreen(s.open().apply(this)))
					.tooltip(Tooltip.create(desc))
					.bounds(x, y, bw, 20).build());
			List<FormattedCharSequence> lines = descriptions ? this.font.split(desc, bw) : List.of();
			if (lines.size() > 2) lines = lines.subList(0, 2);
			// On the title screen (no world yet) items can't be made: no icons there.
			drawn.add(new Drawn(Ui.itemsReady() ? s.icon().get() : null, x - 20, y + 2, lines, x, y + 23));
			maxY = Math.max(maxY, y + sectionH);
		}
		y = maxY;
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
