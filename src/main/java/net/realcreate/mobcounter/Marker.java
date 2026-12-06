package net.realcreate.mobcounter;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * One place in the world you are heading to (a laggy chunk from the lag finder, later a chest): a box and
 * label in the world, visible through walls, and a tracer line from the crosshair. It goes away when you
 * get there, change dimension, or when it is cleared.
 */
public final class Marker {
	/** {@code area} is drawn as a box; {@code arriveDistance} is how close (in blocks) counts as "arrived". */
	public record Target(Vec3 pos, AABB area, Component label, int color, double arriveDistance) {}

	private static @Nullable Target target;
	/** The dimension the marker was set in: it is cleared when you go to another one. */
	private static @Nullable String dimension;

	private Marker() {}

	public static @Nullable Target get() {
		return target;
	}

	public static void set(Target t) {
		target = t;
		Minecraft client = Minecraft.getInstance();
		dimension = client.level != null ? ChestTracker.dimId(client.level) : null;
	}

	public static void clear() {
		target = null;
		dimension = null;
	}

	/** Clears the marker once the player has arrived. Called every tick. */
	static void tick(Minecraft client) {
		if (target == null) return;
		if (client.player == null || client.level == null
				|| (dimension != null && !dimension.equals(ChestTracker.dimId(client.level)))) {
			clear();
			return;
		}
		Vec3 p = client.player.position();
		double dx = p.x - target.pos().x, dz = p.z - target.pos().z;
		if (dx * dx + dz * dz <= target.arriveDistance() * target.arriveDistance()) {
			client.player.sendOverlayMessage(Component.translatable("mobcounter.marker.arrived", target.label()));
			clear();
		}
	}

	/** HUD tracer from the crosshair to the marker. */
	static void extractHud(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		Target t = target;
		if (t == null || client.player == null || client.gui.hud.isHidden()) return;
		MobEsp.Projector projector = MobEsp.projector(client, graphics);
		float[] end = projector.towards(t.pos().x, t.pos().y, t.pos().z);
		MobEsp.drawLine(graphics, graphics.guiWidth() / 2.0f, graphics.guiHeight() / 2.0f, end[0], end[1], 2,
				0xE0000000 | (t.color() & 0xFFFFFF));
	}
}
