package net.realcreate.mobcounter;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.module.MinimapSession;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.WaypointPurpose;
import xaero.hud.minimap.waypoint.WaypointVisibilityType;
import xaero.hud.minimap.waypoint.thirdparty.ThirdPartyWaypoints;
import xaero.hud.minimap.world.MinimapWorld;

import java.util.Collection;
import java.util.List;

/**
 * The actual Xaero calls, using Xaero's "third-party waypoints" (waypoints added by other mods; they are not
 * saved to Xaero's waypoint files). Only loaded through {@link XaeroBridge} when Xaero's Minimap is installed.
 */
final class XaeroWaypoints {
	private static final Identifier FOUND = Identifier.fromNamespaceAndPath(MobCounterClient.MOD_ID, "found_chests");
	private static final Identifier ALL = Identifier.fromNamespaceAndPath(MobCounterClient.MOD_ID, "known_chests");
	/** More than this many remembered containers on the world map would only be clutter. */
	private static final int MAX_ALL = 2000;

	/**
	 * The group the found waypoints were last put in. After a dimension change the current group is another
	 * one, so the old group is emptied too (otherwise its waypoints would still be there when you come back).
	 */
	private static ThirdPartyWaypoints lastFoundGroup;

	private XaeroWaypoints() {}

	/** Our group of waypoints in the world (dimension) the minimap shows now, or null if it isn't ready yet. */
	private static ThirdPartyWaypoints group(Identifier id) {
		MinimapSession session = BuiltInHudModules.MINIMAP.getCurrentSession();
		if (session == null) return null;
		MinimapWorld world = session.getWorldManager().getCurrentWorld();
		if (world == null || world.getContainer() == null) return null;
		return world.getContainer().getThirdPartyWaypointManager().get(id);
	}

	static Boolean setFound(List<ChestHighlights.Entry> entries) {
		ThirdPartyWaypoints g = group(FOUND);
		if (lastFoundGroup != null && lastFoundGroup != g) {
			lastFoundGroup.clear();
			lastFoundGroup = null;
		}
		if (g == null) return entries.isEmpty(); // nothing to show anyway: no need to retry
		g.clear();
		lastFoundGroup = entries.isEmpty() ? null : g;
		int i = 0;
		for (ChestHighlights.Entry e : entries) {
			BlockPos p = e.record().pos();
			Waypoint wp = new Waypoint(p.getX(), p.getY(), p.getZ(), e.label(), "C", WaypointColor.GREEN, WaypointPurpose.NORMAL);
			wp.setVisibility(WaypointVisibilityType.LOCAL);
			g.add("found_" + i++, wp);
		}
		return true;
	}

	static Boolean setAll(Collection<ChestTracker.Record> records) {
		ThirdPartyWaypoints g = group(ALL);
		if (g == null) return false;
		g.clear();
		int i = 0;
		for (ChestTracker.Record r : records) {
			if (i >= MAX_ALL) break;
			BlockPos p = r.pos();
			String name = r.displayTitle();
			Waypoint wp = new Waypoint(p.getX(), p.getY(), p.getZ(), name, "c", WaypointColor.GRAY, WaypointPurpose.NORMAL);
			// Only on the world map: dozens of chest waypoints in the world itself would be in the way.
			wp.setVisibility(WaypointVisibilityType.WORLD_MAP_LOCAL);
			g.add("chest_" + i++, wp);
		}
		return true;
	}

	static int[] counts() {
		ThirdPartyWaypoints found = group(FOUND), all = group(ALL);
		return new int[]{found == null ? -1 : found.getCount(), all == null ? -1 : all.getCount()};
	}
}
