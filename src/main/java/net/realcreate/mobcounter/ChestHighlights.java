package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The containers you are looking for: drawn as glowing boxes through walls with a label, a tracer line to
 * the nearest one, and (with Xaero's Minimap) waypoints on the minimap and world map. A container stops being
 * highlighted when you open it (while it is open, the slots holding the searched item are marked); all of
 * them go away after the highlight time or when cleared.
 */
public final class ChestHighlights {
	/** One highlighted container and its label ("32× Iron Ingot"). */
	public record Entry(ChestTracker.Record record, String label) {}

	public static final int COLOR = 0xFF55FF55;

	private static final List<Entry> entries = new ArrayList<>();
	private static long expiresAt;
	private static @Nullable String dimension;
	private static Marker.@Nullable Target marker;
	/** The item being looked for (null when highlighting a container rather than an item). */
	private static @Nullable ItemStack searched;
	/** Slot highlight inside containers: green like the boxes in the world. */
	private static final int SLOT_BACK = 0xA040E040, SLOT_BORDER = 0xFF55FF55;

	private ChestHighlights() {}

	public static List<Entry> entries() {
		return entries;
	}

	/** Highlights these containers; {@code what} is the item they were found for (or null for "this chest"). */
	static void show(Minecraft client, List<Entry> list) {
		show(client, list, null);
	}

	/** Same, and while the highlight lasts, slots holding {@code item} are marked inside containers you open. */
	static void show(Minecraft client, List<Entry> list, @Nullable ItemStack item) {
		clear();
		if (client.level == null || client.player == null || list.isEmpty()) return;
		entries.addAll(list);
		searched = item == null ? null : item.copyWithCount(1);
		dimension = ChestTracker.dimId(client.level);
		int seconds = MobCounterConfig.get().chestHighlightSeconds;
		expiresAt = seconds == MobCounterConfig.HIGHLIGHT_FOREVER ? Long.MAX_VALUE : client.level.getGameTime() + seconds * 20L;
		pointAtNearest(client);
		XaeroBridge.showFound(entries);
	}

	/** Moves the tracer to the nearest highlighted container (also after one was opened). */
	private static void pointAtNearest(Minecraft client) {
		if (marker != null && Marker.get() == marker) Marker.clear();
		marker = null;
		if (entries.isEmpty() || client.player == null) return;
		Vec3 me = client.player.position();
		Entry nearest = entries.getFirst();
		for (Entry e : entries) {
			if (e.record().center().distanceToSqr(me) < nearest.record().center().distanceToSqr(me)) nearest = e;
		}
		ChestTracker.Record r = nearest.record();
		marker = new Marker.Target(r.center(), r.box().inflate(0.05), Component.literal(nearest.label()), COLOR, 2.5);
		Marker.set(marker);
	}

	static void clear() {
		boolean had = !entries.isEmpty();
		entries.clear();
		searched = null;
		if (marker != null && Marker.get() == marker) Marker.clear();
		marker = null;
		if (had) XaeroBridge.showFound(entries);
	}

	/** You opened a highlighted container: you found it, stop highlighting that one. */
	static void onOpened(ChestTracker.Record opened) {
		if (entries.removeIf(e -> e.record().pos().equals(opened.pos()))) {
			if (entries.isEmpty()) {
				clear();
			} else {
				pointAtNearest(Minecraft.getInstance());
				XaeroBridge.showFound(entries);
			}
		}
	}

	/** The item being searched for right now, or null. */
	public static @Nullable ItemStack searched() {
		return searched;
	}

	/**
	 * True if this slot of an open container holds the searched item (or a shulker box with it inside).
	 * Your own inventory slots are left alone.
	 */
	public static boolean slotMatches(Slot slot) {
		ItemStack want = searched;
		if (want == null || slot.container instanceof Inventory || !slot.hasItem()) return false;
		ItemStack stack = slot.getItem();
		if (ItemStack.isSameItemSameComponents(stack, want)) return true;
		ItemContainerContents inner = stack.get(DataComponents.CONTAINER);
		return inner != null && inner.nonEmptyItemCopyStream().anyMatch(i -> ItemStack.isSameItemSameComponents(i, want));
	}

	/** Coloured square behind the item in a slot at (x, y). */
	public static void drawSlotBack(GuiGraphicsExtractor graphics, int x, int y) {
		graphics.fill(x, y, x + 16, y + 16, SLOT_BACK);
	}

	/** Border drawn over the item, so the slot stands out even with a busy item texture. */
	public static void drawSlotFront(GuiGraphicsExtractor graphics, int x, int y) {
		graphics.fill(x - 1, y - 1, x + 17, y, SLOT_BORDER);
		graphics.fill(x - 1, y + 16, x + 17, y + 17, SLOT_BORDER);
		graphics.fill(x - 1, y, x, y + 16, SLOT_BORDER);
		graphics.fill(x + 16, y, x + 17, y + 16, SLOT_BORDER);
	}

	static void onRemoved(ChestTracker.Record removed) {
		onOpened(removed);
	}

	static void tick(Minecraft client) {
		if (entries.isEmpty()) return;
		if (client.level == null || !ChestTracker.dimId(client.level).equals(dimension)
				|| client.level.getGameTime() > expiresAt) {
			clear();
		}
	}
}
