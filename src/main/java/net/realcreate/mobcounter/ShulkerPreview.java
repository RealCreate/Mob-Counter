package net.realcreate.mobcounter;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import org.jspecify.annotations.Nullable;

/**
 * Shulker box preview (replaces Shulker Box Tooltip): the tooltip of a shulker box shows its contents as a grid
 * of 9 × 3 slots in the box's colour, instead of the list of names. Hooked in by {@code ItemStackMixin} and
 * {@code ItemContainerContentsMixin}; Fabric's tooltip event turns the data into the drawn grid.
 */
public final class ShulkerPreview {
	private static final int SLOT = 18, COLS = 9;

	/** What the tooltip needs: the 27 slots and the box colour (ARGB). */
	public record Data(NonNullList<ItemStack> items, int color) implements TooltipComponent {}

	private ShulkerPreview() {}

	/** Whether this stack is a shulker box whose contents we draw as a grid. */
	public static boolean handles(ItemStack stack) {
		return MobCounterConfig.get().shulkerPreview && stack.getItem() instanceof BlockItem b && b.getBlock() instanceof ShulkerBoxBlock;
	}

	/** The grid data for a shulker box with something in it, or null. */
	public static @Nullable Data data(ItemStack stack) {
		if (!handles(stack)) return null;
		ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
		if (contents == null || contents.nonEmptyItemCopyStream().findAny().isEmpty()) return null;
		NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
		contents.copyInto(items);
		DyeColor dye = ((ShulkerBoxBlock) ((BlockItem) stack.getItem()).getBlock()).getColor();
		int color = dye == null ? 0xFF8B5F8B : dyeColour(dye);
		return new Data(items, color);
	}

	/** The colour of a dye, as drawn on shulker boxes. A list of our own: 26.4 no longer has these in the game's code. */
	private static int dyeColour(DyeColor dye) {
		return 0xFF000000 | switch (dye) {
			case WHITE -> 0xF9FFFE;
			case ORANGE -> 0xF9801D;
			case MAGENTA -> 0xC74EBD;
			case LIGHT_BLUE -> 0x3AB3DA;
			case YELLOW -> 0xFED83D;
			case LIME -> 0x80C71F;
			case PINK -> 0xF38BAA;
			case GRAY -> 0x474F52;
			case LIGHT_GRAY -> 0x9D9D97;
			case CYAN -> 0x169C9C;
			case PURPLE -> 0x8932B8;
			case BLUE -> 0x3C44AA;
			case BROWN -> 0x835432;
			case GREEN -> 0x5E7C16;
			case RED -> 0xB02E26;
			case BLACK -> 0x1D1D21;
		};
	}

	/** The drawn grid. */
	public static final class Grid implements ClientTooltipComponent {
		private final Data data;
		private final int rows;

		public Grid(Data data) {
			this.data = data;
			this.rows = (data.items().size() + COLS - 1) / COLS;
		}

		@Override
		public int getHeight(Font font) {
			return rows * SLOT + 4;
		}

		@Override
		public int getWidth(Font font) {
			return COLS * SLOT + 2;
		}

		@Override
		public void extractImage(Font font, int x, int y, int w, int h, GuiGraphicsExtractor graphics) {
			int bg = Ui.withAlpha(darker(data.color()), 0xE0);
			graphics.fill(x, y, x + COLS * SLOT + 2, y + rows * SLOT + 2, bg);
			for (int i = 0; i < data.items().size(); i++) {
				int sx = x + 1 + (i % COLS) * SLOT;
				int sy = y + 1 + (i / COLS) * SLOT;
				graphics.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, 0x60000000);
				ItemStack item = data.items().get(i);
				if (item.isEmpty()) continue;
				graphics.item(item, sx + 1, sy + 1);
				graphics.itemDecorations(font, item, sx + 1, sy + 1);
			}
		}

		private static int darker(int argb) {
			int r = (argb >> 16 & 0xFF) * 3 / 5, g = (argb >> 8 & 0xFF) * 3 / 5, b = (argb & 0xFF) * 3 / 5;
			return 0xFF000000 | r << 16 | g << 8 | b;
		}
	}
}
