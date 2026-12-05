package net.realcreate.mobcounter;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Things drawn in the world itself (with depth, so they sit on the blocks): spawn spots and the marker.
 * Uses Minecraft's own "gizmo" shapes, which work the same on 26.2 and 26.3. Called once per frame, while
 * the world is being prepared for drawing.
 */
final class WorldOverlay {
	private static final int ALWAYS_FILL = 0x60FF2020, ALWAYS_LINE = 0xC0FF3030;
	private static final int NIGHT_FILL = 0x50FFD020, NIGHT_LINE = 0xB0FFD020;

	private WorldOverlay() {}

	static void onEndExtraction(LevelExtractionContext context) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null) return;
		boolean spots = MobCounterConfig.get().spawnSpots && !SpawnSpots.spots().isEmpty();
		Marker.Target marker = Marker.get();
		if (!spots && marker == null) return;

		try (var ignored = client.levelRenderer.collectPerFrameRenderThreadGizmos()) {
			if (spots) {
				GizmoStyle always = GizmoStyle.strokeAndFill(ALWAYS_LINE, 1.0f, ALWAYS_FILL);
				GizmoStyle night = GizmoStyle.strokeAndFill(NIGHT_LINE, 1.0f, NIGHT_FILL);
				for (SpawnSpots.Spot s : SpawnSpots.spots()) {
					// A thin tile lying on the floor of the spot.
					Gizmos.cuboid(new AABB(s.x() + 0.15, s.y() + 0.01, s.z() + 0.15, s.x() + 0.85, s.y() + 0.04, s.z() + 0.85),
							s.always() ? always : night);
				}
			}
			if (marker != null) {
				int line = 0xFF000000 | (marker.color() & 0xFFFFFF);
				int fill = 0x30000000 | (marker.color() & 0xFFFFFF);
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
}
