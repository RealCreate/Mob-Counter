package net.realcreate.mobcounter.test;

import net.realcreate.mobcounter.GameCompat;
import net.realcreate.mobcounter.TestWorld;
import com.mojang.blaze3d.platform.InputConstants;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.realcreate.mobcounter.ColourPickerScreen;
import net.realcreate.mobcounter.MainMenuScreen;
import net.realcreate.mobcounter.EspSettingsScreen;
import net.realcreate.mobcounter.HeadGalleryScreen;
import net.realcreate.mobcounter.HudPositionScreen;
import net.realcreate.mobcounter.MobCounterConfig;
import net.realcreate.mobcounter.MobKind;
import net.realcreate.mobcounter.SettingsScreen;

/**
 * Starts the real game, spawns mobs and checks the counter: screenshots of the HUD and screens,
 * rebinding a key through the settings screen, dragging the box, and the Mod Menu button.
 */
@SuppressWarnings("UnstableApiUsage")
public class MobCounterClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!net.realcreate.mobcounter.TestFilter.runs("client")) return;
		// Mod Menu hook: our entry point must give Mod Menu our settings menu.
		boolean modMenuOk = context.computeOnClient(mc -> FabricLoader.getInstance().getEntrypointContainers("modmenu", ModMenuApi.class).stream()
				.filter(c -> c.getProvider().getMetadata().getId().equals("mobcounter"))
				.anyMatch(c -> c.getEntrypoint().getModConfigScreenFactory().create(null) instanceof MainMenuScreen));
		check(modMenuOk, "Mod Menu config screen is not the Mob Counter settings menu");

		// Start from the default keys (an earlier run may have saved the rebind to K in options.txt).
		context.runOnClient(mc -> {
			for (KeyMapping k : mc.options.keyMappings) {
				if (k.getName().startsWith("key.mobcounter.")) k.setKey(k.getDefaultKey());
			}
			KeyMapping.resetMapping();
		});

		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestWorld.waitForChunks(sp);
			headGallery(context);
			net.realcreate.mobcounter.PanelShots.run(context, sp);
			sp.getServer().runCommand("difficulty normal");
			sp.getServer().runCommand("time set 18000");
			sp.getServer().runCommand("gamerule spawn_mobs false");
			String[][] mobs = {
					{"zombie", "5"}, {"skeleton", "3"}, {"creeper", "2"}, {"spider", "1"},
					{"cow", "4"}, {"sheep", "2"}, {"pig", "2"}, {"chicken", "3"},
					{"villager", "1"}, {"iron_golem", "1"}, {"wolf", "1"}, {"enderman", "1"}};
			int i = 0;
			for (String[] m : mobs) {
				for (int n = 0; n < Integer.parseInt(m[1]); n++, i++) {
					int dx = 4 + (i % 6) * 2, dz = 4 + (i / 6) * 2;
					sp.getServer().runCommand("execute as @p at @p run summon " + m[0] + " ~" + dx + " ~ ~" + dz + " {NoAI:1b,PersistenceRequired:1b}");
				}
			}

			// The toggle key has no default (M clashes with Xaero's World Map); with it set to M, M turns the counter on.
			check(context.computeOnClient(mc -> toggleKey(mc).isUnbound()), "the toggle key has no default key");
			context.runOnClient(mc -> {
				MobCounterConfig.get().enabled = false;
				toggleKey(mc).setKey(InputConstants.getKey("key.keyboard.m"));
				net.minecraft.client.KeyMapping.resetMapping();
			});
			context.getInput().pressKey(InputConstants.getKey("key.keyboard.m"));
			context.waitTicks(40);
			check(context.computeOnClient(mc -> MobCounterConfig.get().enabled), "M did not turn the counter on");
			context.takeScreenshot("1-hud-top-left");

			context.runOnClient(mc -> {
				MobCounterConfig.get().hudX = 1.0f;
				MobCounterConfig.get().hudY = 0.5f;
				MobCounterConfig.get().setColorString(MobKind.HOSTILE, "#FF55FF");
			});
			context.waitTicks(5);
			context.takeScreenshot("2-hud-moved-right-pink-hostile");

			context.runOnClient(mc -> MobCounterConfig.get().showNames = false);
			context.waitTicks(5);
			context.takeScreenshot("3-hud-heads-and-counts-only");
			context.runOnClient(mc -> MobCounterConfig.get().showNames = true);

			// --- ESP: put a stone wall between the player and the mobs, then turn ESP on. ---
			sp.getServer().runCommand("execute as @p at @p run fill ~-2 ~ ~3 ~18 ~5 ~3 stone");
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ facing ~9 ~1 ~7");
			context.runOnClient(mc -> {
				MobCounterConfig cfg = MobCounterConfig.get();
				cfg.hudX = 0f;
				cfg.hudY = 0f;
				cfg.espEnabled = false;
			});
			context.waitTicks(20);
			context.takeScreenshot("esp-1-off-mobs-behind-wall");
			context.runOnClient(mc -> {
				MobCounterConfig cfg = MobCounterConfig.get();
				cfg.espEnabled = true;
				cfg.espOutline = true;
				cfg.espTracers = true;
				cfg.espBoxes = false;
			});
			context.waitTicks(20);
			context.takeScreenshot("esp-2-outline-and-tracers-through-wall");
			context.runOnClient(mc -> {
				MobCounterConfig cfg = MobCounterConfig.get();
				cfg.espOutline = false;
				cfg.espTracers = false;
				cfg.espBoxes = true;
				cfg.espLineWidth = 2;
				// Give zombies their own colour and switch cows off.
				cfg.mobForEdit("minecraft:zombie").color = "#00FFFF";
				cfg.mobForEdit("minecraft:cow").esp = false;
			});
			context.waitTicks(20);
			context.takeScreenshot("esp-3-boxes-cyan-zombies-no-cows");
			context.runOnClient(mc -> {
				MobCounterConfig cfg = MobCounterConfig.get();
				cfg.espBoxes = false;
				cfg.espTracers = true;
				cfg.espLineWidth = 1;
			});
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ facing ~-9 ~1 ~-7");
			context.waitTicks(20);
			context.takeScreenshot("esp-4-tracers-to-mobs-behind-you");
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ facing ~9 ~1 ~7");

			context.setScreen(() -> new EspSettingsScreen(null));
			context.waitTicks(5);
			context.takeScreenshot("esp-5-settings");
			context.getInput().typeChars("zom");
			context.waitTicks(3);
			context.takeScreenshot("esp-6-settings-search-zom");
			context.setScreen(() -> new ColourPickerScreen(null, Component.literal("Colour: Zombie"), "#00FFFF", true, c -> {}));
			context.waitTicks(5);
			context.takeScreenshot("esp-7-colour-picker");
			context.setScreen(() -> null);
			context.runOnClient(mc -> {
				MobCounterConfig cfg = MobCounterConfig.get();
				cfg.espEnabled = false;
				cfg.mobs.clear();
				cfg.hudX = 1.0f;
				cfg.hudY = 0.5f;
			});
			sp.getServer().runCommand("execute as @p at @p run fill ~-2 ~ ~3 ~18 ~5 ~3 air");
			context.waitTicks(5);

			// --- Entity rendering off: mobs are hidden, your own player is not. ---
			context.runOnClient(mc -> MobCounterConfig.get().renderEntities = false);
			context.waitTicks(5);
			context.takeScreenshot("entities-off");
			// shouldRender has an extra partial-tick argument in 26.3, so call whichever version exists.
			boolean hidden = context.computeOnClient(mc -> {
				var dispatcher = mc.getEntityRenderDispatcher();
				var cam = mc.player.position();
				var frustum = new net.minecraft.client.renderer.culling.Frustum(new org.joml.Matrix4f(), new org.joml.Matrix4f());
				try {
					java.lang.reflect.Method m = java.util.Arrays.stream(dispatcher.getClass().getMethods())
							.filter(x -> x.getName().equals("shouldRender")).findFirst().orElseThrow();
					boolean anyMobDrawn = false;
					for (var e : mc.level.entitiesForRendering()) {
						if (e == mc.player) continue;
						Object[] args = m.getParameterCount() == 6
								? new Object[]{e, frustum, cam.x, cam.y, cam.z, 1.0f}
								: new Object[]{e, frustum, cam.x, cam.y, cam.z};
						if ((Boolean) m.invoke(dispatcher, args)) anyMobDrawn = true;
					}
					return !anyMobDrawn;
				} catch (ReflectiveOperationException ex) {
					throw new RuntimeException(ex);
				}
			});
			check(hidden, "Entity rendering off still drew mobs");
			context.runOnClient(mc -> MobCounterConfig.get().renderEntities = true);
			context.waitTicks(5);

			// Rebind the toggle key from M to K in the settings screen.
			context.setScreen(() -> new SettingsScreen(null));
			context.waitTicks(5);
			context.takeScreenshot("4-settings-screen");
			context.clickScreenButton("Show/hide: M");
			context.waitTicks(2);
			context.takeScreenshot("5-settings-waiting-for-key");
			context.getInput().pressKey(InputConstants.getKey("key.keyboard.k"));
			context.waitTicks(2);
			String bound = context.computeOnClient(mc -> keyName("key.mobcounter.toggle", mc.options.keyMappings));
			check("key.keyboard.k".equals(bound), "toggle key should be K but is " + bound);
			context.takeScreenshot("6-settings-key-rebound-to-K");

			// Drag the box from the right edge to the left side.
			context.clickScreenButton("mobcounter.settings.move");
			context.waitTicks(5);
			context.takeScreenshot("7-move-screen-before-drag");
			double[] start = context.computeOnClient(mc -> {
				double scale = mc.getWindow().getGuiScale();
				int guiW = mc.getWindow().getGuiScaledWidth();
				int guiH = mc.getWindow().getGuiScaledHeight();
				// Box is at the right edge, vertically centred: grab near its right edge.
				return new double[]{(guiW - 20) * scale, (guiH / 2.0) * scale, scale};
			});
			context.getInput().setCursorPos(start[0], start[1]);
			// Left button looked up by name: it is 0 on 26.2 (GLFW) but 1 on 26.3 (SDL).
			int left = InputConstants.getKey("key.mouse.left").getValue();
			context.getInput().holdMouse(left);
			context.waitTick();
			for (int step = 0; step < 10; step++) {
				context.getInput().moveCursor(-40 * start[2], -8 * start[2]);
				context.waitTick();
			}
			context.getInput().releaseMouse(left);
			context.waitTicks(2);
			float x = context.computeOnClient(mc -> MobCounterConfig.get().hudX);
			check(x < 0.5f, "dragging did not move the box (hudX=" + x + ")");
			context.takeScreenshot("8-move-screen-after-drag");
			context.clickScreenButton("gui.done");
			context.waitTicks(2);
			context.clickScreenButton("gui.done");
			context.waitTicks(5);

			// The new key K now toggles the counter off.
			context.getInput().pressKey(InputConstants.getKey("key.keyboard.k"));
			context.waitTicks(2);
			check(!context.computeOnClient(mc -> MobCounterConfig.get().enabled), "K did not turn the counter off");
			context.getInput().pressKey(InputConstants.getKey("key.keyboard.k"));
			context.waitTicks(10);
			context.takeScreenshot("9-hud-after-drag");
		}

		context.setScreen(() -> new SettingsScreen(null));
		context.waitTicks(5);
		context.takeScreenshot("10-settings-from-title-screen");
		context.clickScreenButton("gui.done");
		context.waitTicks(2);

		// The same screens in a 1920x1080 window.
		context.getInput().resizeWindow(1920, 1080);
		context.waitTicks(5);
		context.setScreen(() -> new SettingsScreen(null));
		context.waitTicks(5);
		context.takeScreenshot("11-settings-1080p");
		context.setScreen(() -> new EspSettingsScreen(null));
		context.waitTicks(5);
		context.takeScreenshot("12-esp-settings-1080p");
		context.setScreen(() -> null);
		context.getInput().resizeWindow(854, 480);
		context.waitTicks(5);
	}

	/** Screenshots of every vanilla mob's head icon, big and at the real size, to spot ones that look wrong. */
	private static void headGallery(ClientGameTestContext context) {
		context.getInput().resizeWindow(1920, 1080);
		context.runOnClient(mc -> mc.options.guiScale().set(2));
		context.waitTicks(5);
		for (int page = 0; page < 4; page++) {
			int p = page;
			context.setScreen(() -> new HeadGalleryScreen(p));
			context.waitTicks(5);
			boolean more = context.computeOnClient(mc -> GameCompat.screen() instanceof HeadGalleryScreen g && p * g.perPage() < g.count());
			if (!more) break;
			context.takeScreenshot("heads-" + (page + 1));
		}
		context.setScreen(() -> null);
		context.runOnClient(mc -> mc.options.guiScale().set(0));
		context.getInput().resizeWindow(854, 480);
		context.waitTicks(5);
	}

	private static String keyName(String id, KeyMapping[] all) {
		for (KeyMapping k : all) {
			if (k.getName().equals(id)) return k.saveString();
		}
		return "missing";
	}

	private static net.minecraft.client.KeyMapping toggleKey(net.minecraft.client.Minecraft mc) {
		for (var k : mc.options.keyMappings) if (k.getName().equals("key.mobcounter.toggle")) return k;
		throw new AssertionError("toggle key not registered");
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}
}
