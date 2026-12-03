package net.realcreate.mobcounter;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Mob ESP: a glowing outline through walls (via {@code EntityRendererMixin}), tracer lines from the
 * crosshair to each mob, and optional 2D boxes. The list of mobs comes from {@link MobScanner}.
 */
public final class MobEsp {
	private static final Map<EntityType<?>, String> IDS = new IdentityHashMap<>();

	private static List<Mob> targets = Collections.emptyList();
	private static Set<Entity> targetSet = Collections.emptySet();

	private MobEsp() {}

	/** Mob id like "minecraft:zombie", cached because it is looked up every frame. */
	public static String id(EntityType<?> type) {
		return IDS.computeIfAbsent(type, t -> EntityType.getKey(t).toString());
	}

	public static int colorOf(Mob mob) {
		EntityType<?> type = mob.getType();
		return MobCounterConfig.get().colorFor(id(type), MobKind.of(type.getCategory()));
	}

	static boolean wants(Mob mob) {
		EntityType<?> type = mob.getType();
		return MobCounterConfig.get().espFor(id(type), MobKind.of(type.getCategory()));
	}

	static void setTargets(List<Mob> mobs) {
		targets = mobs;
		Set<Entity> set = Collections.newSetFromMap(new IdentityHashMap<>());
		set.addAll(mobs);
		targetSet = set;
	}

	static void clear() {
		targets = Collections.emptyList();
		targetSet = Collections.emptySet();
	}

	static List<Mob> targets() {
		return targets;
	}

	/** Called from the entity renderer for every entity, every frame. Returns 0 for "no outline". */
	public static int outlineColor(Entity entity) {
		MobCounterConfig cfg = MobCounterConfig.get();
		if (!cfg.espEnabled || !cfg.espOutline || !(entity instanceof Mob mob) || !targetSet.contains(entity)) {
			return 0;
		}
		return 0xFF000000 | colorOf(mob);
	}

	// ---------------------------------------------------------------- tracers and boxes

	/** HUD callback, drawn underneath the rest of the HUD. */
	static void extractHud(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		MobCounterConfig cfg = MobCounterConfig.get();
		Minecraft client = Minecraft.getInstance();
		if (!cfg.espEnabled || (!cfg.espTracers && !cfg.espBoxes) || client.player == null
				|| client.gui.hud.isHidden() || targets.isEmpty()) {
			return;
		}
		Projector projector = new Projector(client.gameRenderer.mainCamera(), graphics.guiWidth(), graphics.guiHeight());
		float partialTick = delta.getGameTimeDeltaPartialTick(false);
		float cx = graphics.guiWidth() / 2.0f;
		float cy = graphics.guiHeight() / 2.0f;
		int width = cfg.espLineWidth;

		for (Mob mob : targets) {
			if (mob.isRemoved()) continue;
			int color = 0xD0000000 | (colorOf(mob) & 0xFFFFFF);
			Vec3 pos = mob.getPosition(partialTick);
			AABB box = mob.getBoundingBox().move(pos.subtract(mob.position()));

			if (cfg.espBoxes) {
				drawBox(graphics, projector, box, width, color);
			}
			if (cfg.espTracers) {
				float[] end = projector.towards(pos.x, box.minY + box.getYsize() / 2.0, pos.z);
				drawLine(graphics, cx, cy, end[0], end[1], width, color);
			}
		}
	}

	private static void drawBox(GuiGraphicsExtractor graphics, Projector p, AABB box, int width, int color) {
		float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
		for (int i = 0; i < 8; i++) {
			float[] s = p.project((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
			if (s == null) return; // part of the mob is behind the camera
			minX = Math.min(minX, s[0]);
			minY = Math.min(minY, s[1]);
			maxX = Math.max(maxX, s[0]);
			maxY = Math.max(maxY, s[1]);
		}
		int x0 = Math.round(minX), y0 = Math.round(minY), x1 = Math.round(maxX), y1 = Math.round(maxY);
		if (x1 - x0 < 2 || y1 - y0 < 2) return;
		graphics.fill(x0, y0, x1, y0 + width, color);
		graphics.fill(x0, y1 - width, x1, y1, color);
		graphics.fill(x0, y0 + width, x0 + width, y1 - width, color);
		graphics.fill(x1 - width, y0 + width, x1, y1 - width, color);
	}

	/** Draws a straight line as a thin rotated rectangle. */
	private static void drawLine(GuiGraphicsExtractor graphics, float x0, float y0, float x1, float y1, int width, int color) {
		float dx = x1 - x0, dy = y1 - y0;
		float length = (float) Math.sqrt(dx * dx + dy * dy);
		if (length < 1) return;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x0, y0);
		graphics.pose().rotate((float) Math.atan2(dy, dx));
		int half = width / 2;
		graphics.fill(0, -half, Math.round(length), width - half, color);
		graphics.pose().popMatrix();
	}

	/** Projects world positions onto the GUI, using the camera's position, rotation and field of view. */
	static final class Projector {
		private final Vec3 camPos;
		private final Quaternionf inverseRotation;
		private final float tanHalfFov;
		private final float width, height, aspect;

		Projector(Camera camera, int guiWidth, int guiHeight) {
			this.camPos = camera.position();
			this.inverseRotation = new Quaternionf(camera.rotation()).conjugate();
			this.tanHalfFov = (float) Math.tan(Math.toRadians(camera.getFov()) / 2.0);
			this.width = guiWidth;
			this.height = guiHeight;
			this.aspect = width / height;
		}

		private Vector3f toCamera(double x, double y, double z) {
			return new Vector3f((float) (x - camPos.x), (float) (y - camPos.y), (float) (z - camPos.z)).rotate(inverseRotation);
		}

		/** Screen position of a point in front of the camera, or null if it is behind. */
		float[] project(double x, double y, double z) {
			Vector3f v = toCamera(x, y, z);
			float depth = -v.z; // the camera looks down -Z
			if (depth < 0.05f) return null;
			float ndcX = v.x / (depth * tanHalfFov * aspect);
			float ndcY = v.y / (depth * tanHalfFov);
			return new float[]{width / 2 * (1 + ndcX), height / 2 * (1 - ndcY)};
		}

		/**
		 * Where a tracer to this point should end: the point itself when it is on screen, otherwise
		 * the edge of the screen in its direction (also works for mobs behind you).
		 */
		float[] towards(double x, double y, double z) {
			Vector3f v = toCamera(x, y, z);
			float depth = -v.z;
			float cx = width / 2, cy = height / 2;
			float dirX, dirY;
			if (depth > 0.05f) {
				float sx = cx * (1 + v.x / (depth * tanHalfFov * aspect));
				float sy = cy * (1 - v.y / (depth * tanHalfFov));
				if (sx >= 0 && sx <= width && sy >= 0 && sy <= height) {
					return new float[]{sx, sy};
				}
				dirX = sx - cx;
				dirY = sy - cy;
			} else {
				// Behind the camera: point left or right (the way you'd turn). Mostly sideways, so the line
				// meets the side of the screen; a mob straight behind you points to the bottom.
				float side = v.x / (-v.z + Math.abs(v.x) + 1e-4f); // about -1..1, 0 = straight behind
				if (Math.abs(side) < 0.15f) {
					dirX = side;
					dirY = 1;
				} else {
					dirX = Math.signum(side);
					dirY = -v.y / (Math.abs(v.x) + Math.abs(v.z) + 1e-4f) * 0.5f;
				}
			}
			// Clip the ray from the centre to the screen border.
			float scale = Float.MAX_VALUE;
			if (dirX != 0) scale = Math.min(scale, (dirX > 0 ? width - 1 - cx : -cx) / dirX);
			if (dirY != 0) scale = Math.min(scale, (dirY > 0 ? height - 1 - cy : -cy) / dirY);
			return new float[]{cx + dirX * scale, cy + dirY * scale};
		}
	}
}
