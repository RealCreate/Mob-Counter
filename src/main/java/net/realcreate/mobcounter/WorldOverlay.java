package net.realcreate.mobcounter;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Things drawn in the world itself (with depth, so they sit on the blocks): spawn spots and the marker.
 * Uses Minecraft's own "gizmo" shapes, which work the same on every 26.x version. Called once per frame, while
 * the world is being prepared for drawing.
 */
final class WorldOverlay {
	private static final int ALWAYS_FILL = 0x60FF2020, ALWAYS_LINE = 0xC0FF3030;
	private static final int NIGHT_FILL = 0x50FFD020, NIGHT_LINE = 0xB0FFD020;

	private WorldOverlay() {}

	static void onEndExtraction(LevelExtractionContext context) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) return;
		BrewRun.frame(client);
		boolean spots = MobCounterConfig.get().spawnSpots && !SpawnSpots.spots().isEmpty();
		Marker.Target marker = Marker.get();
		var chests = ChestHighlights.entries();
		var xray = Xray.found();
		var seedOres = SeedOres.found();
		if (!spots && marker == null && chests.isEmpty() && xray.isEmpty() && seedOres.isEmpty() && !BrewRun.picking()) return;

		try (var ignored = GameCompat.gizmos()) {
			if (spots) {
				GizmoStyle always = GizmoStyle.strokeAndFill(ALWAYS_LINE, 1.0f, ALWAYS_FILL);
				GizmoStyle night = GizmoStyle.strokeAndFill(NIGHT_LINE, 1.0f, NIGHT_FILL);
				for (SpawnSpots.Spot s : SpawnSpots.spots()) {
					// A thin tile lying on the floor of the spot.
					Gizmos.cuboid(new AABB(s.x() + 0.15, s.y() + 0.01, s.z() + 0.15, s.x() + 0.85, s.y() + 0.04, s.z() + 0.85),
							s.always() ? always : night);
				}
			}
			if (BrewRun.picking()) brewSetup(client);
			xrayBoxes(xray);
			xrayBoxes(seedOres);
			if (!chests.isEmpty()) {
				// Found containers: a glowing box through walls, and what is in it above.
				int colour = MobCounterConfig.get().highlightColor();
				GizmoStyle box = GizmoStyle.strokeAndFill(colour, 2.5f, Ui.withAlpha(colour, 0x40));
				for (ChestHighlights.Entry e : chests) {
					AABB b = e.record().box().inflate(0.03);
					Gizmos.cuboid(b, box).setAlwaysOnTop();
					double distance = Math.sqrt(client.player.distanceToSqr(b.getCenter()));
					float scale = (float) Math.max(0.5, distance / 14.0) * TextGizmo.Style.DEFAULT_SCALE;
					Gizmos.billboardText(e.label(), new Vec3(b.getCenter().x, b.maxY + 0.35, b.getCenter().z),
							TextGizmo.Style.forColorAndCentered(colour).withScale(scale)).setAlwaysOnTop();
				}
			}
			// A chest marker is already drawn above with its contents; only draw other markers here.
			if (marker != null && chests.stream().noneMatch(e -> marker.area().intersects(e.record().box()))) {
				int line = marker.color();
				int fill = Ui.withAlpha(marker.color(), 0x30);
				Gizmos.cuboid(marker.area(), GizmoStyle.strokeAndFill(line, 2.0f, fill)).setAlwaysOnTop();
				double distance = Math.sqrt(client.player.distanceToSqr(marker.pos()));
				Vec3 textPos = new Vec3(marker.pos().x, marker.area().maxY + 0.6, marker.pos().z);
				// Keep the label readable from far away by scaling it with the distance.
				float scale = (float) Math.max(0.6, distance / 12.0) * TextGizmo.Style.DEFAULT_SCALE;
				Gizmos.billboardText(marker.label().getString() + "  (" + Math.round(distance) + "m)", textPos,
						TextGizmo.Style.forColorAndCentered(line).withScale(scale)).setAlwaysOnTop();
			}
		}
	}

	/** While choosing the lever and stands of a brewing run: a box around each, and the stands' order. */
	private static void brewSetup(Minecraft client) {
		MobCounterConfig.BrewSetup setup = BrewRun.setup(client);
		if (setup.lever != null) brewBox(BlockPos.of(setup.lever), 0xFFFFAA00, Component.translatable("mobcounter.brew.lever").getString());
		for (int i = 0; i < setup.stands.size(); i++) brewBox(BlockPos.of(setup.stands.get(i)), 0xFF55FF55, String.valueOf(i + 1));
	}

	private static void brewBox(BlockPos pos, int colour, String label) {
		Gizmos.cuboid(new AABB(pos).inflate(0.02), GizmoStyle.strokeAndFill(colour, 2.0f, Ui.withAlpha(colour, 0x30))).setAlwaysOnTop();
		Vec3 above = new Vec3(pos.getX() + 0.5, pos.getY() + 1.4, pos.getZ() + 0.5);
		// Readable from across the room too.
		float scale = (float) Math.max(1, Math.sqrt(Minecraft.getInstance().player.distanceToSqr(above)) / 5.0) * TextGizmo.Style.DEFAULT_SCALE;
		Gizmos.billboardText(label, above, TextGizmo.Style.forColorAndCentered(colour).withScale(scale)).setAlwaysOnTop();
	}

	/** X-ray boxes: an outline in each block's colour, through walls. */
	private static void xrayBoxes(List<Xray.Found> boxes) {
		for (Xray.Found f : boxes) {
			GizmoStyle style = GizmoStyle.strokeAndFill(f.color() | 0xFF000000, 1.5f, Ui.withAlpha(f.color(), 0x30));
			Gizmos.cuboid(new AABB(f.x() + 0.02, f.y() + 0.02, f.z() + 0.02, f.x() + 0.98, f.y() + 0.98, f.z() + 0.98), style)
					.setAlwaysOnTop();
		}
	}
}
