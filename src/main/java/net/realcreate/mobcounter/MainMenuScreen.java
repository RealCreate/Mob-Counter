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
 * Mobs, Chest tracker, Info panel, Other tools, Visuals, X-ray and Utilities. In one column if they fit with their
 * descriptions, else in two columns; on very small windows only the buttons (the description is in the tooltip).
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

	/** Height of a section with its description (button, two lines of text, gap), and without. */
	private static final int TALL = 46, SHORT = 24;
	private static final int GAP = 12;

	@Override
	protected void init() {
		drawn.clear();
		List<Section> sections = sections();
		int n = sections.size();
		int oneW = Math.min(280, this.width - 16);
		int twoW = Math.min(220, (this.width - 16 - GAP) / 2);
		int half = (n + 1) / 2;
		int room = this.height - 70;
		// The first layout that fits: descriptions are worth a second column; short buttons only when there's no room.
		boolean twoCols, descriptions;
		if (n * TALL <= room && fitsTwoLines(sections, oneW - 20)) {
			twoCols = false;
			descriptions = true;
		} else if (this.width >= 300 && half * TALL <= room && fitsTwoLines(sections, twoW - 20)) {
			twoCols = true;
			descriptions = true;
		} else {
			twoCols = n * SHORT > room && this.width >= 300;
			descriptions = false;
		}
		int colW = twoCols ? twoW : oneW;
		int perCol = twoCols ? half : n;
		int sectionH = descriptions ? Math.min(52, room / perCol) : SHORT;
		int totalW = twoCols ? 2 * colW + GAP : colW;
		int left = this.width / 2 - totalW / 2;
		int top = Math.max(24, (this.height - perCol * sectionH - 30) / 2 + 6);
		int bw = colW - 20;
		int maxY = top;
		for (int i = 0; i < n; i++) {
			Section s = sections.get(i);
			int col = i / perCol, row = i % perCol;
			int cellX = left + col * (colW + GAP);
			int x = cellX + 20;
			int y = top + row * sectionH;
			Component name = Component.translatable("mobcounter.menu." + s.id());
			Component desc = Component.translatable("mobcounter.menu." + s.id() + ".desc");
			addRenderableWidget(Button.builder(name, b -> this.minecraft.gui.setScreen(s.open().apply(this)))
					.tooltip(Tooltip.create(desc))
					.bounds(x, y, bw, 20).build());
			List<FormattedCharSequence> lines = descriptions ? this.font.split(desc, bw) : List.of();
			// On the title screen (no world yet) items can't be made: no icons there.
			drawn.add(new Drawn(Ui.itemsReady() ? s.icon().get() : null, cellX, y + 2, lines, x, y + 22));
			maxY = Math.max(maxY, y + sectionH);
		}
		int bottomW = Math.min(280, totalW);
		int bhalf = (bottomW - 4) / 2;
		int bx = this.width / 2 - bottomW / 2;
		int by = Math.min(maxY + (descriptions ? 0 : 6), this.height - 24);
		addRenderableWidget(Button.builder(Component.translatable("mobcounter.menu.keys_help"),
						b -> this.minecraft.gui.setScreen(new KeyHelpScreen(this)))
				.bounds(bx, by, bhalf, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(bx + bottomW - bhalf, by, bhalf, 20).build());
	}

	/** Whether every description fits in two lines this wide (else they are left out instead of cut off). */
	private boolean fitsTwoLines(List<Section> sections, int width) {
		for (Section s : sections) {
			if (this.font.split(Component.translatable("mobcounter.menu." + s.id() + ".desc"), width).size() > 2) return false;
		}
		return true;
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
