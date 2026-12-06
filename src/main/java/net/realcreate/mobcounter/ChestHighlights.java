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
 * one of them (the nearest, furthest, the one with the most or the fewest of the item: see
 * {@link MobCounterConfig#chestTracerTarget}), and (with Xaero's Minimap) waypoints on the minimap and world map. A container stops being
 * highlighted when you open it (while it is open, the slots holding the searched item are marked); all of
 * them go away after the highlight time or when cleared.
 */
public final class ChestHighlights {
	/** One highlighted container and its label ("32× Iron Ingot"). */
	public record Entry(ChestTracker.Record record, String label) {}

	private static final List<Entry> entries = new ArrayList<>();
	private static long expiresAt;
	private static @Nullable String dimension;
	private static Marker.@Nullable Target marker;
	/** The item being looked for (null when highlighting a container rather than an item). */
	private static @Nullable ItemStack searched;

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
		pointTracer(client);
		XaeroBridge.showFound(entries);
	}

	/** Points the tracer again, e.g. after the tracer setting or the colour was changed. */
	static void refreshTracer(Minecraft client) {
		if (!entries.isEmpty()) pointTracer(client);
	}

	/**
	 * Moves the tracer to the container picked by the tracer setting (also after one was opened):
	 * the nearest, the furthest, or the one with the most or the fewest of the searched item.
	 * Containers with the same amount are sorted nearest first.
	 */
	private static void pointTracer(Minecraft client) {
		if (marker != null && Marker.get() == marker) Marker.clear();
		marker = null;
		if (entries.isEmpty() || client.player == null) return;
		Vec3 me = client.player.position();
		int mode = MobCounterConfig.get().chestTracerTarget;
		Entry best = entries.getFirst();
		for (Entry e : entries) {
			if (better(e, best, mode, me)) best = e;
		}
		ChestTracker.Record r = best.record();
		marker = new Marker.Target(r.center(), r.box().inflate(0.05), Component.literal(best.label()),
				MobCounterConfig.get().highlightColor(), 2.5);
		Marker.set(marker);
	}

	private static boolean better(Entry a, Entry b, int mode, Vec3 me) {
		double da = a.record().center().distanceToSqr(me), db = b.record().center().distanceToSqr(me);
		if (mode == MobCounterConfig.TRACER_FURTHEST) return da > db;
		if (mode == MobCounterConfig.TRACER_MOST || mode == MobCounterConfig.TRACER_FEWEST) {
			long na = amount(a.record()), nb = amount(b.record());
			if (na != nb) return mode == MobCounterConfig.TRACER_MOST ? na > nb : na < nb;
		}
		return da < db;
	}

	/**
	 * How much of the searched item a container holds, counting what is inside shulker boxes too.
	 * When a container (not an item) is highlighted, all its items are counted.
	 */
	static long amount(ChestTracker.Record r) {
		ItemStack want = searched;
		long n = 0;
		for (ItemStack s : r.items()) {
			if (want == null || ItemStack.isSameItemSameComponents(s, want)) n += s.getCount();
			if (want == null) continue;
			ItemContainerContents inner = s.get(DataComponents.CONTAINER);
			if (inner != null) {
				for (ItemStack i : inner.nonEmptyItemCopyStream().toList()) {
					if (ItemStack.isSameItemSameComponents(i, want)) n += i.getCount();
				}
			}
		}
		return n;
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
				pointTracer(Minecraft.getInstance());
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
		graphics.fill(x, y, x + 16, y + 16, Ui.withAlpha(MobCounterConfig.get().highlightColor(), 0xA0));
	}

	/** Border drawn over the item, so the slot stands out even with a busy item texture. */
	public static void drawSlotFront(GuiGraphicsExtractor graphics, int x, int y) {
		int border = MobCounterConfig.get().highlightColor();
		graphics.fill(x - 1, y - 1, x + 17, y, border);
		graphics.fill(x - 1, y + 16, x + 17, y + 17, border);
		graphics.fill(x - 1, y, x, y + 16, border);
		graphics.fill(x + 16, y, x + 17, y + 16, border);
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
