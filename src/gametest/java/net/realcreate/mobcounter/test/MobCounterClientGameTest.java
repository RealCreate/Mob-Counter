package net.realcreate.mobcounter.test;

import com.mojang.blaze3d.platform.InputConstants;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.realcreate.mobcounter.HudPositionScreen;
import net.realcreate.mobcounter.MobCounterConfig;
import net.realcreate.mobcounter.SettingsScreen;

/**
 * Starts the real game, spawns mobs and checks the counter: screenshots of the HUD and screens,
 * rebinding a key through the settings screen, dragging the box, and the Mod Menu button.
 */
@SuppressWarnings("UnstableApiUsage")
public class MobCounterClientGameTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		// Mod Menu hook: our entry point must give Mod Menu our settings screen.
		boolean modMenuOk = context.computeOnClient(mc -> FabricLoader.getInstance().getEntrypointContainers("modmenu", ModMenuApi.class).stream()
				.filter(c -> c.getProvider().getMetadata().getId().equals("mobcounter"))
				.anyMatch(c -> c.getEntrypoint().getModConfigScreenFactory().create(null) instanceof SettingsScreen));
		check(modMenuOk, "Mod Menu config screen is not the Mob Counter settings screen");

		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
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

			// The default toggle key (M) turns the counter on.
			context.runOnClient(mc -> MobCounterConfig.get().enabled = false);
			context.getInput().pressKey(InputConstants.getKey("key.keyboard.m"));
			context.waitTicks(40);
			check(context.computeOnClient(mc -> MobCounterConfig.get().enabled), "M did not turn the counter on");
			context.takeScreenshot("1-hud-top-left");

			context.runOnClient(mc -> {
				MobCounterConfig.get().hudX = 1.0f;
				MobCounterConfig.get().hudY = 0.5f;
				MobCounterConfig.get().hostileColor = "#FF55FF";
			});
			context.waitTicks(5);
			context.takeScreenshot("2-hud-moved-right-pink-hostile");

			context.runOnClient(mc -> MobCounterConfig.get().showNames = false);
			context.waitTicks(5);
			context.takeScreenshot("3-hud-heads-and-counts-only");
			context.runOnClient(mc -> MobCounterConfig.get().showNames = true);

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
			context.getInput().holdMouse(0);
			context.waitTick();
			for (int step = 0; step < 10; step++) {
				context.getInput().moveCursor(-40 * start[2], -8 * start[2]);
				context.waitTick();
			}
			context.getInput().releaseMouse(0);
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
	}

	private static String keyName(String id, KeyMapping[] all) {
		for (KeyMapping k : all) {
			if (k.getName().equals(id)) return k.saveString();
		}
		return "missing";
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}
}
