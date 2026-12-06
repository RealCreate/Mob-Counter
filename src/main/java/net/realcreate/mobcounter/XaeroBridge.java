package net.realcreate.mobcounter;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.util.List;

/**
 * Talks to Xaero's Minimap (and through it Xaero's World Map) when it is installed: found containers become
 * waypoints, and optionally every remembered container is shown on the world map. Does nothing without
 * Xaero, and switches itself off if Xaero changes in a way it doesn't understand (no crash).
 */
final class XaeroBridge {
	static final boolean PRESENT = FabricLoader.getInstance().isModLoaded("xaerominimap");
	private static boolean broken;
	private static int seenChanges = -1;
	private static boolean shownAll;
	private static int retryTicks;

	private XaeroBridge() {}

	static boolean available() {
		return PRESENT && !broken;
	}

	static void showFound(List<ChestHighlights.Entry> entries) {
		if (!available()) return;
		boolean on = MobCounterConfig.get().chestXaero >= MobCounterConfig.XAERO_FOUND;
		run(() -> XaeroWaypoints.setFound(on ? entries : List.of()));
	}

	/** Keeps the "all remembered containers" layer up to date. */
	static void tick(Minecraft client) {
		if (!available() || client.level == null) return;
		boolean wantAll = MobCounterConfig.get().chestXaero == MobCounterConfig.XAERO_ALL && MobCounterConfig.get().chestTracker;
		if (--retryTicks > 0) return;
		retryTicks = 20;
		if (wantAll && (seenChanges != ChestTracker.changes || !shownAll)) {
			Boolean ok = call(() -> XaeroWaypoints.setAll(ChestTracker.records(client.level)));
			if (Boolean.TRUE.equals(ok)) {
				seenChanges = ChestTracker.changes;
				shownAll = true;
			}
		} else if (!wantAll && shownAll) {
			run(() -> XaeroWaypoints.setAll(List.of()));
			shownAll = false;
		}
	}

	/** Number of our waypoints Xaero has (found, all), for the game test; null without Xaero. */
	static int[] counts() {
		if (!available()) return null;
		return call(XaeroWaypoints::counts);
	}

	private static void run(Runnable r) {
		call(() -> {
			r.run();
			return Boolean.TRUE;
		});
	}

	private static <T> T call(java.util.function.Supplier<T> s) {
		try {
			return s.get();
		} catch (Throwable t) {
			broken = true;
			MobCounterClient.LOGGER.warn("Xaero's Minimap waypoints don't work with this version of Xaero; switched off", t);
			return null;
		}
	}
}
