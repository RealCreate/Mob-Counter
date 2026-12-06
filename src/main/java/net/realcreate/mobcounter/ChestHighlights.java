package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The containers you are looking for: drawn as glowing boxes through walls with a label, a tracer line to
 * the nearest one, and (with Xaero's Minimap) waypoints on the minimap and world map. A container stops being
 * highlighted when you open it; all of them go away after the highlight time or when cleared.
 */
public final class ChestHighlights {
	/** One highlighted container and its label ("32× Iron Ingot"). */
	public record Entry(ChestTracker.Record record, String label) {}

	public static final int COLOR = 0xFF55FF55;

	private static final List<Entry> entries = new ArrayList<>();
	private static long expiresAt;
	private static @Nullable String dimension;
	private static Marker.@Nullable Target marker;

	private ChestHighlights() {}

	public static List<Entry> entries() {
		return entries;
	}

	/** Highlights these containers; {@code what} is the item they were found for (or null for "this chest"). */
	static void show(Minecraft client, List<Entry> list) {
		clear();
		if (client.level == null || client.player == null || list.isEmpty()) return;
		entries.addAll(list);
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
