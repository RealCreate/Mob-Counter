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
import org.jspecify.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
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
	/** Points closer to the camera than this (in blocks) count as "behind" it. */
	private static final float NEAR = 0.05f;
	/** How long a captured world projection stays usable (1/4 second), in case the hook stops firing. */
	private static final long PROJECTION_MAX_AGE_NANOS = 250_000_000L;

	private static final Map<EntityType<?>, String> IDS = new IdentityHashMap<>();

	private static List<Mob> targets = Collections.emptyList();
	private static Set<Entity> targetSet = Collections.emptySet();

	private static final Matrix4f worldProjection = new Matrix4f();
	private static long worldProjectionTime = 0;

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

	/** Called by {@code GameRendererMixin} with the projection the world is drawn with this frame. */
	public static void setWorldProjection(Matrix4f projection) {
		worldProjection.set(projection);
		worldProjectionTime = System.nanoTime();
	}

	/** True if the world projection was captured recently (used by the game test). */
	public static boolean hasWorldProjection() {
		return worldProjectionTime != 0 && System.nanoTime() - worldProjectionTime < PROJECTION_MAX_AGE_NANOS;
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
		Projector projector = new Projector(client.gameRenderer.mainCamera(), graphics.guiWidth(), graphics.guiHeight(),
				hasWorldProjection() ? worldProjection : null);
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

	/** Box edges as pairs of corner numbers (bit 0 = x, bit 1 = y, bit 2 = z). */
	private static final int[][] EDGES = {
			{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};

	private static void drawBox(GuiGraphicsExtractor graphics, Projector p, AABB box, int width, int color) {
		Vector3f[] corners = new Vector3f[8];
		for (int i = 0; i < 8; i++) {
			corners[i] = p.toCamera((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY, (i & 4) == 0 ? box.minZ : box.maxZ);
		}
		// Use the corners in front of the camera, plus where edges cross the camera plane, so a mob
		// right next to you still gets a box (cut off at the screen edge) instead of none.
		List<Vector3f> points = new ArrayList<>(12);
		for (Vector3f c : corners) {
			if (-c.z >= NEAR) points.add(c);
		}
		if (points.isEmpty()) return; // completely behind you
		if (points.size() < 8) {
			for (int[] e : EDGES) {
				Vector3f a = corners[e[0]], b = corners[e[1]];
				float da = -a.z - NEAR, db = -b.z - NEAR;
				if ((da < 0) != (db < 0)) {
					float t = da / (da - db);
					points.add(new Vector3f(a).lerp(b, t));
				}
			}
		}
		float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
		for (Vector3f v : points) {
			float[] s = p.projectCamera(v);
			if (s == null) continue;
			minX = Math.min(minX, s[0]);
			minY = Math.min(minY, s[1]);
			maxX = Math.max(maxX, s[0]);
			maxY = Math.max(maxY, s[1]);
		}
		if (minX > maxX) return;
		// Keep the numbers sensible for points very close to the camera.
		float limit = 4 * Math.max(p.width, p.height);
		int x0 = Math.round(Math.clamp(minX, -limit, limit)), y0 = Math.round(Math.clamp(minY, -limit, limit));
		int x1 = Math.round(Math.clamp(maxX, -limit, limit)), y1 = Math.round(Math.clamp(maxY, -limit, limit));
		if (x1 - x0 < 2 || y1 - y0 < 2) return;
		graphics.fill(x0, y0, x1, y0 + width, color);
		graphics.fill(x0, y1 - width, x1, y1, color);
		graphics.fill(x0, y0 + width, x0 + width, y1 - width, color);
		graphics.fill(x1 - width, y0 + width, x1, y1 - width, color);
	}

	/** Projector for this frame (with camera shake when available). */
	static Projector projector(Minecraft client, GuiGraphicsExtractor graphics) {
		return new Projector(client.gameRenderer.mainCamera(), graphics.guiWidth(), graphics.guiHeight(),
				hasWorldProjection() ? worldProjection : null);
	}

	/** Draws a straight line as a thin rotated rectangle. */
	static void drawLine(GuiGraphicsExtractor graphics, float x0, float y0, float x1, float y1, int width, int color) {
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

	/**
	 * Projects world positions onto the GUI. Uses the world's own projection matrix for this frame when
	 * available (so camera shake is included), otherwise the camera's field of view.
	 */
	static final class Projector {
		private final Vec3 camPos;
		private final Quaternionf inverseRotation;
		private final Matrix4f projection;
		/** True if the projection's Y axis points down (checked once per frame, so any graphics backend works). */
		private final boolean flipY;
		final float width, height;

		Projector(Camera camera, int guiWidth, int guiHeight, @Nullable Matrix4f worldProjection) {
			this.camPos = camera.position();
			this.inverseRotation = new Quaternionf(camera.rotation()).conjugate();
			this.width = guiWidth;
			this.height = guiHeight;
			if (worldProjection != null) {
				this.projection = new Matrix4f(worldProjection);
			} else {
				this.projection = new Matrix4f().perspective((float) Math.toRadians(camera.getFov()), width / height, NEAR, 1024f);
			}
			Vector4f up = projection.transform(new Vector4f(0, 1, -10, 1));
			this.flipY = up.w != 0 && up.y / up.w < 0;
		}

		Vector3f toCamera(double x, double y, double z) {
			return new Vector3f((float) (x - camPos.x), (float) (y - camPos.y), (float) (z - camPos.z)).rotate(inverseRotation);
		}

		/** Screen position of a point given relative to the camera, or null if it is behind the camera. */
		float @Nullable [] projectCamera(Vector3f v) {
			Vector4f clip = projection.transform(new Vector4f(v, 1));
			if (clip.w < NEAR * 0.5f) return null;
			float ndcX = clip.x / clip.w;
			float ndcY = clip.y / clip.w;
			if (flipY) ndcY = -ndcY;
			return new float[]{width / 2 * (1 + ndcX), height / 2 * (1 - ndcY)};
		}

		/**
		 * Where a tracer to this point should end: the point itself when it is on screen, otherwise
		 * the edge of the screen in its direction (also works for mobs behind you).
		 */
		float[] towards(double x, double y, double z) {
			Vector3f v = toCamera(x, y, z);
			float cx = width / 2, cy = height / 2;
			float dirX, dirY;
			float[] s = -v.z > NEAR ? projectCamera(v) : null;
			if (s != null) {
				if (s[0] >= 0 && s[0] <= width && s[1] >= 0 && s[1] <= height) {
					return s;
				}
				dirX = s[0] - cx;
				dirY = s[1] - cy;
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
			if (scale == Float.MAX_VALUE) return new float[]{cx, cy};
			return new float[]{cx + dirX * scale, cy + dirY * scale};
		}
	}
}
