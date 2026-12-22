package net.realcreate.mobcounter;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;

/**
 * Small view tweaks (replacing Full Brightness Toggle, No Darkness and Clear Water/Lava/Powder Snow):
 * fullbright, no Darkness effect, no fog in water/lava/powder snow and no screen overlays.
 * The drawing is changed by the mixins; this class only answers "is it on right now?".
 */
public final class Visuals {
	private Visuals() {}

	/** Fullbright is on by itself, or because X-ray is on. */
	public static boolean fullbright() {
		MobCounterConfig cfg = MobCounterConfig.get();
		return cfg.fullbright || Xray.active();
	}

	public static boolean noDarkness() {
		return MobCounterConfig.get().noDarkness;
	}

	/** Whether the fog the camera is in right now should be cleared. */
	public static boolean clearFog(Camera camera) {
		MobCounterConfig cfg = MobCounterConfig.get();
		FogType type = UiCompat.fluidInCamera(camera);
		if (type == FogType.WATER) return cfg.clearWater;
		if (type == FogType.LAVA) return cfg.clearLava;
		if (type == FogType.POWDER_SNOW) return cfg.clearPowderSnow;
		var player = Minecraft.getInstance().player;
		return cfg.noDarkness && player != null && player.hasEffect(MobEffects.DARKNESS) && !player.hasEffect(MobEffects.BLINDNESS);
	}

	static void toggleFullbright(Minecraft client) {
		MobCounterConfig cfg = MobCounterConfig.get();
		cfg.fullbright = !cfg.fullbright;
		MobCounterConfig.save();
		if (client.player != null) {
			client.player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable(
					cfg.fullbright ? "mobcounter.msg.fullbright_on" : "mobcounter.msg.fullbright_off"));
		}
	}
}
