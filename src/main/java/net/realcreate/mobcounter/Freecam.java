package net.realcreate.mobcounter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;

/**
 * Freecam: the camera leaves your body and flies around freely (through walls), while your player stands still
 * where it was. Move with the normal walk keys, Jump to go up, Sneak to go down, Sprint to go faster.
 * The camera is moved by {@code CameraMixin}, the mouse by {@code MouseHandlerMixin}.
 *
 * <p>While it is on, the player gets an empty input, so the walk keys don't move it; the real input is put back
 * when freecam is switched off.
 */
public final class Freecam {
	private static boolean active;
	private static double x, y, z, prevX, prevY, prevZ;
	private static float yaw, pitch;
	private static @Nullable LocalPlayer player;
	private static @Nullable ClientInput savedInput;
	/** Still showing the hurt animation from before freecam started: that doesn't count as new damage. */
	private static boolean hurtAtStart;

	private Freecam() {}

	public static boolean active() {
		return active;
	}

	static void toggle(Minecraft client) {
		BrewRun.stop(client); // it has its own input in the player, like freecam
		if (active) {
			stop(client);
		} else if (client.player != null && client.level != null) {
			start(client);
		}
		if (client.player != null) {
			client.player.sendOverlayMessage(Component.translatable(active ? "mobcounter.msg.freecam_on" : "mobcounter.msg.freecam_off"));
		}
	}

	private static void start(Minecraft client) {
		LocalPlayer p = client.player;
		player = p;
		x = prevX = p.getX();
		y = prevY = p.getEyeY();
		z = prevZ = p.getZ();
		yaw = p.getYRot();
		pitch = p.getXRot();
		savedInput = p.input;
		p.input = new ClientInput();
		hurtAtStart = p.hurtTime > 0;
		active = true;
	}

	static void stop(Minecraft client) {
		if (!active) return;
		active = false;
		if (player != null && savedInput != null && player == client.player) player.input = savedInput;
		player = null;
		savedInput = null;
	}

	/** Called every tick: moves the camera with the walk keys, and switches off when you leave or respawn. */
	static void tick(Minecraft client) {
		if (!active) return;
		if (client.player == null || client.player != player || client.level == null || !client.player.isAlive()) {
			stop(client);
			return;
		}
		if (MobCounterConfig.get().freecamExitOnDamage && client.player.hurtTime > 0 && !hurtAtStart) {
			stop(client);
			client.player.sendOverlayMessage(Component.translatable("mobcounter.msg.freecam_hurt"));
			return;
		}
		if (client.player.hurtTime == 0) hurtAtStart = false;
		prevX = x;
		prevY = y;
		prevZ = z;
		if (GameCompat.screen() != null) return;
		var o = client.options;
		float forward = (o.keyUp.isDown() ? 1 : 0) - (o.keyDown.isDown() ? 1 : 0);
		float strafe = (o.keyLeft.isDown() ? 1 : 0) - (o.keyRight.isDown() ? 1 : 0);
		float up = (o.keyJump.isDown() ? 1 : 0) - (o.keyShift.isDown() ? 1 : 0);
		double speed = 0.7 * MobCounterConfig.get().freecamSpeed * (o.keySprint.isDown() ? 2.5 : 1.0);
		double len = Math.sqrt(forward * forward + strafe * strafe);
		if (len > 0) {
			forward /= (float) len;
			strafe /= (float) len;
		}
		float sin = Mth.sin(yaw * Mth.DEG_TO_RAD), cos = Mth.cos(yaw * Mth.DEG_TO_RAD);
		x += (strafe * cos - forward * sin) * speed;
		z += (forward * cos + strafe * sin) * speed;
		y += up * speed;
	}

	/** Mouse movement, the same way the player turns. */
	public static void turn(double xo, double yo) {
		yaw += (float) xo * 0.15F;
		pitch = Math.clamp(pitch + (float) yo * 0.15F, -90.0F, 90.0F);
	}

	public static float yaw() {
		return yaw;
	}

	public static float pitch() {
		return pitch;
	}

	public static double x(float partialTicks) {
		return Mth.lerp(partialTicks, prevX, x);
	}

	public static double y(float partialTicks) {
		return Mth.lerp(partialTicks, prevY, y);
	}

	public static double z(float partialTicks) {
		return Mth.lerp(partialTicks, prevZ, z);
	}
}
