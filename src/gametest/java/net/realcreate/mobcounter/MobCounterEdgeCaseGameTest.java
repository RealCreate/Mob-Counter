package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Edge cases found in the December 2026 audit: a broken config file, ESP with a shaking camera,
 * small windows, the ESP list, key binding, the colour picker, Reset, F3, mob farms, changing
 * dimension and dying. Each check fails the test if the old bug comes back; screenshots are named
 * "edge-*". Results are also logged as "EDGE:" lines.
 */
@SuppressWarnings("UnstableApiUsage")
public class MobCounterEdgeCaseGameTest implements FabricClientGameTest {
	private static void log(String s) {
		MobCounterClient.LOGGER.info("EDGE: {}", s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
		log("ok - " + message);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!net.realcreate.mobcounter.TestFilter.runs("edge")) return;
		context.runOnClient(mc -> {
			for (KeyMapping k : mc.options.keyMappings) {
				if (k.getName().startsWith("key.mobcounter.")) k.setKey(k.getDefaultKey());
			}
			KeyMapping.resetMapping();
		});
		// Runs first, before any world has been joined: like a player opening the settings from Mod Menu
		// right after starting the game (item data isn't loaded yet at that point).
		titleScreenTests(context);
		configFileTests(context);
		smallWindowTests(context);
		configScreenTests(context);

		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestWorld.waitForChunks(sp);
			sp.getServer().runCommand("difficulty normal");
			sp.getServer().runCommand("time set 18000");
			sp.getServer().runCommand("gamerule spawn_mobs false");
			sp.getServer().runCommand("gamemode survival @p");
			sp.getServer().runCommand("effect give @p resistance infinite 4 true");
			String[][] mobs = {{"zombie", "5"}, {"skeleton", "3"}, {"cow", "4"}, {"sheep", "2"}, {"villager", "1"}};
			int i = 0;
			for (String[] m : mobs) {
				for (int n = 0; n < Integer.parseInt(m[1]); n++, i++) {
					int dx = 4 + (i % 6) * 2, dz = 4 + (i / 6) * 2;
					sp.getServer().runCommand("execute as @p at @p run summon " + m[0] + " ~" + dx + " ~ ~" + dz + " {NoAI:1b,PersistenceRequired:1b}");
				}
			}
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ facing ~9 ~1 ~7");
			context.runOnClient(mc -> {
				MobCounterConfig cfg = MobCounterConfig.get();
				cfg.enabled = true;
				cfg.hudX = 0;
				cfg.hudY = 0;
				cfg.espEnabled = true;
				cfg.espOutline = true;
				cfg.espBoxes = true;
				cfg.espTracers = true;
				mc.options.bobView().set(true);
			});
			context.waitTicks(30);
			check(context.computeOnClient(mc -> MobEsp.hasWorldProjection()),
					"ESP gets the world's projection matrix (hook works on this Minecraft version)");
			context.takeScreenshot("edge-01-esp-standing-still");

			// --- View bobbing: walk backwards; outlines (world) vs boxes/tracers (HUD) ---
			context.getInput().holdKey(o -> o.keyDown);
			context.waitTicks(12);
			context.takeScreenshot("edge-02-esp-while-walking-view-bobbing");
			context.getInput().releaseKey(o -> o.keyDown);
			context.waitTicks(20);
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ facing ~9 ~1 ~7");
			context.waitTicks(5);

			// --- Hurt camera tilt ---
			sp.getServer().runCommand("damage @p 1 minecraft:generic");
			context.waitTicks(2);
			context.takeScreenshot("edge-03-esp-right-after-taking-damage");
			context.waitTicks(20);

			// --- A mob right next to the camera still gets a (cut-off) box ---
			sp.getServer().runCommand("execute as @p at @p run summon zombie ^ ^ ^0.6 {NoAI:1b,PersistenceRequired:1b,Tags:[\"close\"]}");
			context.waitTicks(10);
			context.takeScreenshot("edge-04-esp-box-for-mob-right-in-front");
			sp.getServer().runCommand("kill @e[tag=close]");
			context.waitTicks(5);

			// --- Third person ---
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			context.waitTicks(5);
			context.takeScreenshot("edge-05-esp-third-person");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

			// --- Vanilla Glowing effect + team colour: cows keep their blue team outline ---
			sp.getServer().runCommand("team add blue");
			sp.getServer().runCommand("team modify blue color blue");
			sp.getServer().runCommand("team join blue @e[type=cow]");
			sp.getServer().runCommand("effect give @e[type=cow] glowing infinite 0 true");
			context.runOnClient(mc -> {
				MobCounterConfig.get().espBoxes = false;
				MobCounterConfig.get().espTracers = false;
			});
			context.waitTicks(10);
			context.takeScreenshot("edge-06-glowing-blue-team-cows-keep-blue");
			sp.getServer().runCommand("effect clear @e[type=cow]");

			// --- F3: the counter steps aside ---
			context.getInput().pressKey(InputConstants.getKey("key.keyboard.f3"));
			context.waitTicks(5);
			context.takeScreenshot("edge-07-f3-counter-hidden");
			context.getInput().pressKey(InputConstants.getKey("key.keyboard.f3"));
			context.waitTicks(5);

			// --- Invisible nearest skeleton: spawn egg instead of an empty slot ---
			context.runOnClient(mc -> MobCounterConfig.get().espEnabled = false);
			sp.getServer().runCommand("execute as @p at @p run effect give @e[type=skeleton,sort=nearest,limit=1] invisibility infinite 0 true");
			context.waitTicks(10);
			context.takeScreenshot("edge-08-hud-invisible-nearest-skeleton");

			// --- ESP settings: per-mob "Type" label follows the mob type ---
			context.runOnClient(mc -> MobCounterConfig.get().setEspForKind(MobKind.HOSTILE, true));
			context.setScreen(() -> new EspSettingsScreen(null));
			context.waitTicks(3);
			context.getInput().typeChars("zombie");
			context.waitTicks(3);
			clickButtonContaining(context, "Hostile");
			context.waitTicks(3);
			check(!context.computeOnClient(mc -> MobCounterConfig.get().espForKind(MobKind.HOSTILE)), "clicking Hostile switches it off");
			check(context.computeOnClient(mc -> findButtonText(mc, "Type:")).equals("Type: Off"), "zombie row then says 'Type: Off'");
			context.takeScreenshot("edge-09-esp-list-after-hostile-off");
			context.runOnClient(mc -> MobCounterConfig.get().setEspForKind(MobKind.HOSTILE, true));
			context.setScreen(() -> null);

			// --- Esc while a key button is waiting: unbind (like vanilla); Delete: unbind too ---
			bindToggleToM(context);
			context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.MOBS));
			context.waitTicks(3);
			context.clickScreenButton("M");
			context.waitTicks(2);
			context.takeScreenshot("edge-10-settings-waiting-for-key");
			context.getInput().pressKey(InputConstants.getKey("key.keyboard.escape"));
			context.waitTicks(2);
			check(context.computeOnClient(mc -> GameCompat.screen() instanceof ConfigScreen), "Esc while waiting keeps the settings open");
			check(context.computeOnClient(mc -> MobCounterClient.toggleKey.isUnbound()), "Esc while waiting unbinds the key");
			context.runOnClient(mc -> {
				MobCounterClient.toggleKey.setKey(MobCounterClient.toggleKey.getDefaultKey());
				KeyMapping.resetMapping();
			});
			bindToggleToM(context);
			context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.MOBS));
			context.waitTicks(3);
			context.clickScreenButton("M");
			context.waitTicks(2);
			context.getInput().pressKey(InputConstants.getKey("key.keyboard.delete"));
			context.waitTicks(2);
			check(context.computeOnClient(mc -> MobCounterClient.toggleKey.isUnbound()), "Delete while waiting unbinds the key");
			context.runOnClient(mc -> {
				MobCounterClient.toggleKey.setKey(MobCounterClient.toggleKey.getDefaultKey());
				KeyMapping.resetMapping();
			});
			context.setScreen(() -> null);

			// --- Key combinations: hold Ctrl and B together while setting the key, then use them in game ---
			keyComboTests(context);

			// --- Colour picker: Cancel keeps; invalid hex greys out Done ---
			AtomicReference<String> got = new AtomicReference<>("(not called)");
			context.setScreen(() -> new ColourPickerScreen(null, Component.literal("Colour: test"), "#FF0000", false, c -> got.set(String.valueOf(c))));
			context.waitTicks(3);
			context.runOnClient(mc -> findEditBox(mc).setValue("#00FF00"));
			context.clickScreenButton("gui.cancel");
			context.waitTicks(2);
			check(got.get().equals("(not called)"), "colour picker Cancel changes nothing");
			context.setScreen(() -> new ColourPickerScreen(null, Component.literal("Colour: test"), "#FF0000", false, c -> got.set(String.valueOf(c))));
			context.waitTicks(3);
			context.runOnClient(mc -> findEditBox(mc).setValue("#12"));
			context.waitTicks(2);
			check(!context.computeOnClient(mc -> findButton(mc, "Done").active), "Done is greyed out while the hex code is invalid");
			context.takeScreenshot("edge-11-colour-picker-invalid-hex");
			context.runOnClient(mc -> findEditBox(mc).setValue("#00ff00"));
			context.waitTicks(2);
			context.clickScreenButton("gui.done");
			context.waitTicks(2);
			check(got.get().equals("#00FF00"), "colour picker gives the solid colour as #RRGGBB (got " + got.get() + ")");
			// Transparency: #RRGGBBAA in the hex box comes back as #RRGGBBAA, and 50% shows on the slider.
			context.setScreen(() -> new ColourPickerScreen(null, Component.literal("Colour: test"), "#FF000080", false, c -> got.set(String.valueOf(c))));
			context.waitTicks(3);
			check(context.computeOnClient(mc -> findButtonText(mc, "Transparency")).equals("Transparency: 50%"), "transparency slider shows 50% for alpha 80 (got "
					+ context.computeOnClient(mc -> findButtonText(mc, "Transparency")) + ")");
			context.takeScreenshot("edge-11b-colour-picker-transparent");
			context.runOnClient(mc -> findEditBox(mc).setValue("#00FF0040"));
			context.waitTicks(2);
			context.clickScreenButton("gui.done");
			context.waitTicks(2);
			check(got.get().equals("#00FF0040"), "colour picker keeps the transparency (got " + got.get() + ")");
			check(MobCounterConfig.parseColor("#00FF0040") == 0x4000FF00, "#RRGGBBAA parses to ARGB 0x4000FF00");
			check(MobCounterConfig.parseColor("#00ff00") == 0xFF00FF00, "#RRGGBB is solid");
			check(MobCounterConfig.parseColor("#00FF004") == null, "7 hex digits is not a colour");

			// --- Reset to defaults asks first ---
			context.runOnClient(mc -> {
				MobCounterConfig cfg = MobCounterConfig.get();
				cfg.espRange = 256;
				cfg.range = 128;
			});
			context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.MOBS));
			context.waitTicks(3);
			context.takeScreenshot("edge-12-settings-in-world");
			context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.MOBS, "reset the counter"));
			context.waitTicks(3);
			context.clickScreenButton("mobcounter.settings.reset");
			context.waitTicks(2);
			check(context.computeOnClient(mc -> GameCompat.screen() instanceof ConfirmScreen), "Reset asks for confirmation");
			context.takeScreenshot("edge-13-reset-confirmation");
			context.clickScreenButton("gui.no");
			context.waitTicks(2);
			check(context.computeOnClient(mc -> MobCounterConfig.get().range) == 128, "answering No changes nothing");
			context.clickScreenButton("mobcounter.settings.reset");
			context.waitTicks(2);
			context.clickScreenButton("gui.yes");
			context.waitTicks(2);
			check(context.computeOnClient(mc -> MobCounterConfig.get().range) == 32, "answering Yes resets the range");
			check(context.computeOnClient(mc -> MobCounterConfig.get().espRange) == 256, "Reset keeps the ESP settings");
			context.setScreen(() -> null);
			context.runOnClient(mc -> MobCounterConfig.get().espRange = 64);

			// --- Head icons for awkward mobs ---
			sp.getServer().runCommand("execute as @p at @p run tp @s ~-100 ~ ~");
			context.waitTicks(60);
			TestWorld.waitForChunks(sp);
			String[] awkward = {"horse", "donkey", "llama", "camel", "goat", "enderman", "wither_skeleton", "cat", "panda", "ghast"};
			for (int k = 0; k < awkward.length; k++) {
				sp.getServer().runCommand("execute as @p at @p run summon " + awkward[k] + " ~" + (-12 + 3 * k) + " ~ ~12 {NoAI:1b,PersistenceRequired:1b,Silent:1b}");
			}
			context.waitTicks(20);
			context.takeScreenshot("edge-14-head-icons");

			// --- Mob farm: ~45 types, ~270 mobs; hostile types come first ---
			sp.getServer().runCommand("execute as @p at @p run tp @s ~200 ~ ~200");
			context.waitTicks(80);
			TestWorld.waitForChunks(sp);
			context.runOnClient(mc -> {
				mc.options.framerateLimit().set(260);
				mc.options.enableVsync().set(false);
			});
			String[] farm = {"zombie", "skeleton", "creeper", "spider", "cave_spider", "enderman", "witch", "slime", "husk",
					"stray", "drowned", "pillager", "vindicator", "evoker", "ravager", "blaze", "piglin", "zombified_piglin", "hoglin",
					"cow", "sheep", "pig", "chicken", "rabbit", "horse", "donkey", "llama", "goat", "fox", "wolf", "cat", "ocelot",
					"panda", "polar_bear", "bee", "frog", "camel", "sniffer", "armadillo", "villager", "iron_golem", "snow_golem",
					"wandering_trader", "parrot", "turtle"};
			int n = 0;
			for (String type : farm) {
				for (int k = 0; k < 6; k++, n++) {
					int x = -11 + (n % 22), z = 3 + (n / 22) % 22;
					sp.getServer().runCommand("execute as @p at @p run summon " + type + " ~" + x + " ~ ~" + z + " {NoAI:1b,PersistenceRequired:1b,Silent:1b}");
				}
			}
			context.waitTicks(40);
			context.runOnClient(mc -> MobCounterConfig.get().enabled = true);
			context.waitTicks(20);
			context.takeScreenshot("edge-15-mob-farm-hud");
			check(context.computeOnClient(mc -> MobScanner.total()) == 270, "mob farm: all 270 mobs counted");
			check(context.computeOnClient(mc -> MobScanner.groups().get(0).kind() == MobKind.HOSTILE), "mob farm: hostile types are listed first");

			// --- Babies: 3 baby cows get their own line right below the 6 adult cows; with the option off, one line of 9. ---
			for (int k = 0; k < 3; k++) {
				sp.getServer().runCommand("execute as @p at @p run summon cow ~" + (-9 + 2 * k) + " ~ ~1 {NoAI:1b,PersistenceRequired:1b,Silent:1b,Age:-24000,Tags:[\"babytest\"]}");
			}
			context.waitTicks(20);
			context.runOnClient(mc -> MobScanner.forceRescan());
			context.waitTicks(2);
			String babyRows = context.computeOnClient(mc -> {
				List<MobScanner.Group> g = MobScanner.groups();
				for (int k = 0; k + 1 < g.size(); k++) {
					if (g.get(k).type() == GameCompat.COW && !g.get(k).baby()) {
						MobScanner.Group next = g.get(k + 1);
						return g.get(k).count() + "/" + (next.type() == GameCompat.COW && next.baby() ? next.count() : -1)
								+ "/" + next.name().getString();
					}
				}
				return "no adult cow line";
			});
			check(babyRows.equals("6/3/Baby Cow"), "babies: expected 6 cows then 3 baby cows, got " + babyRows);
			context.runOnClient(mc -> { MobCounterConfig.get().splitBabies = false; MobScanner.forceRescan(); });
			context.waitTicks(2);
			int together = context.computeOnClient(mc -> MobScanner.groups().stream()
					.filter(g -> g.type() == GameCompat.COW).mapToInt(g -> g.baby() ? -100 : g.count()).sum());
			check(together == 9, "babies off: expected one line of 9 cows, got " + together);
			context.runOnClient(mc -> MobCounterConfig.get().splitBabies = true);
			sp.getServer().runCommand("kill @e[tag=babytest]");
			context.waitTicks(10);

			long scanNanos = context.computeOnClient(mc -> {
				for (int k = 0; k < 20; k++) { MobScanner.forceRescan(); MobScanner.tick(mc); }
				long t = System.nanoTime();
				for (int k = 0; k < 200; k++) { MobScanner.forceRescan(); MobScanner.tick(mc); }
				return (System.nanoTime() - t) / 200;
			});
			log("one scan with 270 mobs: " + scanNanos / 1000 + " microseconds (runs every 5 ticks)");
			fps(context, "counter off", mc -> { MobCounterConfig.get().enabled = false; MobCounterConfig.get().espEnabled = false; });
			fps(context, "counter on, heads off", mc -> { MobCounterConfig.get().enabled = true; MobCounterConfig.get().showHeads = false; });
			fps(context, "counter on, heads on", mc -> MobCounterConfig.get().showHeads = true);
			fps(context, "counter + ESP outline/tracers/boxes", mc -> {
				MobCounterConfig cfg = MobCounterConfig.get();
				cfg.espEnabled = true; cfg.espOutline = true; cfg.espTracers = true; cfg.espBoxes = true;
			});
			// ESP mobs count as glowing for the game (and for Sodium / Entity Culling, which check the same thing).
			check(context.computeOnClient(mc -> {
				for (var e : mc.level.entitiesForRendering()) {
					if (MobEsp.outlineColor(e) != 0) return mc.shouldEntityAppearGlowing(e);
				}
				return false;
			}), "an ESP mob is reported as glowing to the game");
			context.runOnClient(mc -> MobCounterConfig.get().espEnabled = false);

			// --- Dimension change (a marker from the lag finder must not follow you) ---
			context.runOnClient(mc -> Marker.set(new Marker.Target(new net.minecraft.world.phys.Vec3(500, 70, 500),
					new net.minecraft.world.phys.AABB(499, 69, 499, 501, 71, 501), net.minecraft.network.chat.Component.literal("test"), 0xFFFF5555, 8)));
			sp.getServer().runCommand("execute in minecraft:the_nether run tp @p 0 120 0");
			context.waitTicks(60);
			context.takeScreenshot("edge-16-after-going-to-nether");
			check(context.computeOnClient(mc -> MobScanner.total()) == 0, "no stale mobs after changing dimension");
			check(context.computeOnClient(mc -> Marker.get() == null), "the marker is cleared after changing dimension");

			// --- Death and respawn ---
			sp.getServer().runCommand("effect clear @p");
			sp.getServer().runCommand("kill @p");
			context.waitTicks(20);
			context.runOnClient(mc -> mc.player.respawn());
			context.waitTicks(40);
			check(context.computeOnClient(mc -> mc.player != null && mc.player.isAlive()), "respawn works with the counter on");
		}
		check(context.computeOnClient(mc -> MobScanner.groups().isEmpty()), "counter is cleared after leaving the world");

		// Leave default settings behind for the next test.
		try {
			Files.deleteIfExists(MobCounterConfig.file());
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
		context.runOnClient(mc -> MobCounterConfig.load());
	}

	private static void fps(ClientGameTestContext context, String name, org.apache.commons.lang3.function.FailableConsumer<Minecraft, RuntimeException> setup) {
		context.runOnClient(setup);
		context.waitTicks(70);
		int a = context.computeOnClient(Minecraft::getFps);
		context.waitTicks(25);
		int b = context.computeOnClient(Minecraft::getFps);
		log("FPS with " + name + ": " + a + ", " + b);
	}

	private static void configFileTests(ClientGameTestContext context) {
		Path file = MobCounterConfig.file();
		Path backup = file.resolveSibling("mobcounter.json.bak");
		try {
			// A broken file: defaults, a backup of the original, and a message for the player.
			Files.deleteIfExists(backup);
			String broken = "{\n  \"range\": 64,\n  \"enabled\": true\n  oops this line is broken\n}";
			Files.writeString(file, broken);
			context.runOnClient(mc -> MobCounterConfig.load());
			check(Files.exists(backup) && Files.readString(backup).equals(broken), "broken config: original copied to mobcounter.json.bak");
			check(MobCounterConfig.takeLoadProblem() != null, "broken config: the player is told");

			// One bad value only resets that value. An old (version 1) file is converted.
			Files.writeString(file, "{\"range\": \"far\", \"showHeads\": false, \"hostileColor\": \"#00ff00\", \"espAmbient\": true}");
			context.runOnClient(mc -> MobCounterConfig.load());
			MobCounterConfig cfg = MobCounterConfig.get();
			check(!cfg.showHeads && cfg.range == 32, "one bad value (range) is reset, the others are kept");
			check(cfg.colorString(MobKind.HOSTILE).equals("#00FF00") && cfg.espForKind(MobKind.AMBIENT),
					"old config fields (hostileColor, espAmbient) are converted");
			check(Files.readString(file).contains("\"configVersion\": " + MobCounterConfig.CURRENT_VERSION), "the file is rewritten with a version number");

			Files.writeString(file, "{\"configVersion\": 2, \"range\": 48, \"mobs\": {\"minecraft:zombie\": {\"color\": \"banana\", \"esp\": false}}, \"hudX\": \"NaN\"}");
			context.runOnClient(mc -> MobCounterConfig.load());
			cfg = MobCounterConfig.get();
			check(cfg.range == 48 && cfg.hudX == 0f, "NaN position is replaced");
			check(cfg.mob("minecraft:zombie") != null && cfg.mob("minecraft:zombie").color == null && Boolean.FALSE.equals(cfg.mob("minecraft:zombie").esp),
					"a bad per-mob colour is dropped, the rest of that mob's settings kept");
			MobCounterConfig.takeLoadProblem();

			check(MobCounterConfig.parseColor("-00001") == null && MobCounterConfig.parseColor("+FFFFF") == null
					&& MobCounterConfig.parseColor("#-1234F") == null && MobCounterConfig.parseColor("ff8800") != null,
					"only real 6-digit hex codes count as colours");

			Files.deleteIfExists(file);
			Files.deleteIfExists(backup);
			context.runOnClient(mc -> MobCounterConfig.load());
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
	}

	private static void titleScreenTests(ClientGameTestContext context) {
		// Wide window so the Settings screen has room for its live preview.
		context.getInput().resizeWindow(1920, 1080);
		context.runOnClient(Minecraft::resizeGui);
		context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.MOBS));
		context.waitTicks(5);
		context.takeScreenshot("edge-17-settings-from-title-screen-before-any-world");
		context.getInput().resizeWindow(854, 480);
		context.runOnClient(Minecraft::resizeGui);
		context.setScreen(() -> new HudPositionScreen(new ConfigScreen(null, ConfigScreen.Tab.MOBS)));
		context.waitTicks(5);
		context.takeScreenshot("edge-17-move-screen-from-title-screen");
		context.setScreen(() -> new EspSettingsScreen(null));
		context.waitTicks(5);
		context.takeScreenshot("edge-18-esp-settings-from-title-screen");
		context.setScreen(() -> null);
	}

	/** Every widget of each screen must lie inside the window, at several window sizes and GUI scales. */
	private static void smallWindowTests(ClientGameTestContext context) {
		int[][] sizes = {{640, 480, 0}, {854, 480, 0}, {854, 480, 3}, {1280, 720, 4}, {1920, 1080, 4}, {1920, 1080, 2}};
		for (int[] s : sizes) {
			context.runOnClient(mc -> mc.options.guiScale().set(s[2]));
			context.getInput().resizeWindow(s[0], s[1]);
			context.runOnClient(Minecraft::resizeGui);
			context.waitTicks(3);
			String tag = s[0] + "x" + s[1] + "-scale" + (s[2] == 0 ? "auto" : s[2]);
			String gui = context.computeOnClient(mc -> mc.getWindow().getGuiScaledWidth() + "x" + mc.getWindow().getGuiScaledHeight());
			context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.MOBS));
			context.waitTicks(3);
			checkFits(context, "Settings at " + tag + " (" + gui + ")");
			context.takeScreenshot("edge-20-settings-" + tag);
			context.setScreen(() -> new EspSettingsScreen(null));
			context.waitTicks(3);
			checkFits(context, "Mob ESP at " + tag + " (" + gui + ")");
			context.takeScreenshot("edge-21-esp-" + tag);
			context.setScreen(() -> new ColourPickerScreen(null, Component.literal("Colour: Hostile"), "#FF5555", true, c -> {}));
			context.waitTicks(3);
			checkFits(context, "Colour picker at " + tag + " (" + gui + ")");
			context.takeScreenshot("edge-22-picker-" + tag);
			for (ConfigScreen.Tab t : ConfigScreen.Tab.values()) {
				context.setScreen(() -> new ConfigScreen(null, t));
				context.waitTicks(2);
				checkFits(context, "Settings tab " + t + " at " + tag + " (" + gui + ")");
				if (t == ConfigScreen.Tab.ALL || t == ConfigScreen.Tab.UTILITIES || t == ConfigScreen.Tab.HOTKEYS) {
					context.takeScreenshot("edge-23-tab-" + t.name().toLowerCase(java.util.Locale.ROOT) + "-" + tag);
				}
			}
			context.setScreen(() -> new KeyHelpScreen(null));
			context.waitTicks(3);
			checkFits(context, "Key help at " + tag + " (" + gui + ")");
			context.takeScreenshot("edge-28-key-help-" + tag);
			Object[][] extra = {
					{"X-ray blocks", (java.util.function.Supplier<net.minecraft.client.gui.screens.Screen>) () -> new XrayBlocksScreen(null), "edge-31-xray-blocks-"},
					{"Macros", (java.util.function.Supplier<net.minecraft.client.gui.screens.Screen>) () -> new MacrosScreen(null), "edge-33-macros-"}};
			for (Object[] e : extra) {
				@SuppressWarnings("unchecked")
				var make = (java.util.function.Supplier<net.minecraft.client.gui.screens.Screen>) e[1];
				context.setScreen(make::get);
				context.waitTicks(3);
				checkFits(context, e[0] + " at " + tag + " (" + gui + ")");
				context.takeScreenshot(e[2] + tag);
			}
		}
		context.setScreen(() -> null);
		context.runOnClient(mc -> mc.options.guiScale().set(0));
		context.getInput().resizeWindow(854, 480);
		context.runOnClient(Minecraft::resizeGui);
		context.waitTicks(3);
	}

	/** The settings screen: every row has a name, searching, true/false, typing a number, RESET, scrolling and the themes. */
	private static void configScreenTests(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			java.util.Set<String> names = new java.util.HashSet<>();
			for (Setting s : Settings.all()) {
				check(net.minecraft.locale.Language.getInstance().has("mobcounter.set." + s.id), "setting " + s.id + " has a name");
				check(names.add(s.name().getString()), "the name \"" + s.name().getString() + "\" is used once");
			}
			for (ConfigScreen.Tab t : ConfigScreen.Tab.values()) {
				check(net.minecraft.locale.Language.getInstance().has("mobcounter.tab." + t.name().toLowerCase(java.util.Locale.ROOT)), "tab " + t + " has a name");
			}
			check(Setting.parse("52", Setting.range(50, 150, 5)) == 50, "a typed number goes to the nearest step");
			check(Setting.parse("200", Setting.range(50, 150, 5)) == 150 && Setting.parse("x", Setting.range(50, 150, 5)) == null, "a number out of range goes to the nearest one, a letter isn't used");
			MobCounterConfig.get().clearWater = false;
		});
		context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.ALL));
		context.waitTicks(2);
		context.getInput().typeChars("water fog");
		context.waitTicks(2);
		check(!context.computeOnClient(mc -> findButton(mc, "RESET").active), "RESET is greyed out at the default");
		context.clickScreenButton("false");
		context.waitTicks(2);
		check(context.computeOnClient(mc -> MobCounterConfig.get().clearWater), "clicking false switches the setting on");
		check(context.computeOnClient(mc -> findButton(mc, "RESET").active && findButton(mc, "true") != null), "it then says true and can be reset");
		context.takeScreenshot("config-01-search-water-fog");
		clickButtonContaining(context, "RESET");
		context.waitTicks(2);
		check(!context.computeOnClient(mc -> MobCounterConfig.get().clearWater), "RESET puts it back");

		context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.INFO, "size"));
		context.waitTicks(2);
		context.runOnClient(mc -> lastEditBox().setValue("85"));
		check(context.computeOnClient(mc -> Math.round(MobCounterConfig.get().infoScale * 100)) == 85, "typing a number sets it");
		context.clickScreenButton("↔");
		context.waitTicks(2);
		check(context.computeOnClient(mc -> findButtonText(mc, "85%")).equals("85%"), "the slider shows the same number");
		context.takeScreenshot("config-02-number-as-slider");
		context.clickScreenButton("#");
		context.waitTicks(1);
		context.clickScreenButton("mobcounter.config.reset");
		check(context.computeOnClient(mc -> MobCounterConfig.get().infoScale) == 1f, "RESET works for numbers");

		context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.ALL));
		context.waitTicks(2);
		context.runOnClient(mc -> {
			for (int i = 0; i < 100; i++) GameCompat.screen().mouseScrolled(100, 200, 0, -1);
		});
		context.waitTicks(2);
		context.takeScreenshot("config-03-all-scrolled-to-the-end");
		checkFits(context, "Settings scrolled to the end");

		context.getInput().resizeWindow(1440, 810);
		context.runOnClient(Minecraft::resizeGui);
		for (Theme t : Theme.values()) {
			context.runOnClient(mc -> MobCounterConfig.get().settingsTheme = t.ordinal());
			context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.ALL));
			context.waitTicks(3);
			context.takeScreenshot("config-04-theme-" + t.name().toLowerCase(java.util.Locale.ROOT));
		}
		context.setScreen(() -> new EspSettingsScreen(null));
		context.waitTicks(3);
		context.takeScreenshot("config-05-esp-list-high-contrast");
		context.runOnClient(mc -> {
			MobCounterConfig.get().settingsTheme = 0;
			MobCounterConfig.save();
		});
		context.setScreen(() -> null);
		context.getInput().resizeWindow(854, 480);
		context.runOnClient(Minecraft::resizeGui);
		context.waitTicks(3);
	}

	/** The search box is the first text box on the settings screen; this is the one of the (only) setting shown. */
	private static EditBox lastEditBox() {
		EditBox last = null;
		for (GuiEventListener l : GameCompat.screen().children()) if (l instanceof EditBox b) last = b;
		return last;
	}

	private static void checkFits(ClientGameTestContext context, String what) {
		String outside = context.computeOnClient(mc -> {
			int w = GameCompat.screen().width, h = GameCompat.screen().height;
			for (GuiEventListener l : GameCompat.screen().children()) {
				if (l instanceof AbstractWidget a && (a.getX() < 0 || a.getY() < 0 || a.getX() + a.getWidth() > w || a.getY() + a.getHeight() > h)) {
					return a.getMessage().getString() + " at " + a.getX() + "," + a.getY() + " size " + a.getWidth() + "x" + a.getHeight();
				}
			}
			return null;
		});
		check(outside == null, what + ": everything fits on screen" + (outside == null ? "" : " (outside: " + outside + ")"));
		// No two buttons on top of each other (like "Alert mobs..." running into the Profiles row in 1.8.4).
		String overlap = context.computeOnClient(mc -> {
			List<AbstractWidget> widgets = new ArrayList<>();
			for (GuiEventListener l : GameCompat.screen().children()) {
				if (l instanceof AbstractWidget a && UiCompat.isVisible(a)) widgets.add(a);
			}
			for (int i = 0; i < widgets.size(); i++) {
				for (int j = i + 1; j < widgets.size(); j++) {
					AbstractWidget a = widgets.get(i), b = widgets.get(j);
					if (a.getX() < b.getX() + b.getWidth() && b.getX() < a.getX() + a.getWidth()
							&& a.getY() < b.getY() + b.getHeight() && b.getY() < a.getY() + a.getHeight()) {
						return "\"" + a.getMessage().getString() + "\" and \"" + b.getMessage().getString() + "\"";
					}
				}
			}
			return null;
		});
		check(overlap == null, what + ": no buttons overlap" + (overlap == null ? "" : " (" + overlap + ")"));
	}

	/**
	 * Key combinations: Ctrl+B set on the show/hide key works when both are held; with "in this order",
	 * B then Ctrl does nothing but Ctrl then B does. A single key set afterwards replaces the combination.
	 */
	private static void keyComboTests(ClientGameTestContext context) {
		InputConstants.Key ctrl = InputConstants.getKey("key.keyboard.left.control");
		InputConstants.Key b = InputConstants.getKey("key.keyboard.b");
		bindToggleToM(context);
		context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.MOBS));
		context.waitTicks(3);
		context.clickScreenButton("M");
		context.waitTicks(2);
		context.getInput().holdKey(ctrl);
		context.waitTicks(1);
		context.getInput().holdKey(b);
		context.waitTicks(2);
		context.takeScreenshot("edge-10b-settings-recording-combo");
		context.getInput().releaseKey(b);
		context.getInput().releaseKey(ctrl);
		context.waitTicks(2);
		check(context.computeOnClient(mc -> findButtonText(mc, "Control")).equals("Left Control + B"),
				"holding Ctrl and B sets a combination (button says " + context.computeOnClient(mc -> findButtonText(mc, "Control")) + ")");
		check(context.computeOnClient(mc -> MobCounterClient.toggleKey.isUnbound()), "the Minecraft key is unset while there is a combination");
		context.takeScreenshot("edge-10c-settings-combo-set");
		context.setScreen(() -> null);
		context.waitTicks(3);

		boolean before = context.computeOnClient(mc -> MobCounterConfig.get().enabled);
		context.getInput().holdKey(ctrl);
		context.waitTicks(2);
		context.getInput().holdKey(b);
		context.waitTicks(3);
		context.getInput().releaseKey(b);
		context.getInput().releaseKey(ctrl);
		context.waitTicks(3);
		check(context.computeOnClient(mc -> MobCounterConfig.get().enabled) != before, "Ctrl + B in game shows/hides the counter");

		// B alone does nothing.
		context.getInput().pressKey(b);
		context.waitTicks(3);
		check(context.computeOnClient(mc -> MobCounterConfig.get().enabled) != before, "B alone does nothing");

		// In this order: B then Ctrl does nothing, Ctrl then B works.
		context.runOnClient(mc -> KeyCombos.toggleOrdered(MobCounterClient.toggleKey));
		context.getInput().holdKey(b);
		context.waitTicks(2);
		context.getInput().holdKey(ctrl);
		context.waitTicks(3);
		context.getInput().releaseKey(ctrl);
		context.getInput().releaseKey(b);
		context.waitTicks(3);
		check(context.computeOnClient(mc -> MobCounterConfig.get().enabled) != before, "in-order combination: B then Ctrl does nothing");
		context.getInput().holdKey(ctrl);
		context.waitTicks(2);
		context.getInput().holdKey(b);
		context.waitTicks(3);
		context.getInput().releaseKey(b);
		context.getInput().releaseKey(ctrl);
		context.waitTicks(3);
		check(context.computeOnClient(mc -> MobCounterConfig.get().enabled) == before, "in-order combination: Ctrl then B works");
		context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.MOBS));
		context.waitTicks(3);
		check(context.computeOnClient(mc -> findButtonText(mc, "Control")).equals("Left Control → B"), "in-order combination is shown with an arrow");
		context.setScreen(() -> null);

		// A single key replaces the combination.
		bindToggleToM(context);
		context.runOnClient(mc -> KeyCombos.setSingle(MobCounterClient.toggleKey, InputConstants.getKey("key.keyboard.m")));
		check(context.computeOnClient(mc -> !MobCounterConfig.get().keyCombos.containsKey("key.mobcounter.toggle")), "setting one key removes the combination");
		context.waitTicks(2);
	}

	private static String findButtonText(Minecraft mc, String contains) {
		for (GuiEventListener l : GameCompat.screen().children()) {
			if (l instanceof AbstractWidget w && w.getMessage().getString().contains(contains)) return w.getMessage().getString();
		}
		return "(none)";
	}

	private static AbstractWidget findButton(Minecraft mc, String text) {
		for (GuiEventListener l : GameCompat.screen().children()) {
			if (l instanceof AbstractWidget w && w.getMessage().getString().equals(text)) return w;
		}
		throw new AssertionError("no button " + text);
	}

	private static EditBox findEditBox(Minecraft mc) {
		for (GuiEventListener l : GameCompat.screen().children()) {
			if (l instanceof EditBox b) return b;
		}
		throw new AssertionError("no edit box");
	}

	/** Moves the real mouse over a button whose text contains {@code text} and clicks it with the left button. */
	private static void clickButtonContaining(ClientGameTestContext context, String text) {
		double[] pos = context.computeOnClient(mc -> {
			double scale = mc.getWindow().getGuiScale();
			for (GuiEventListener l : GameCompat.screen().children()) {
				if (l instanceof AbstractWidget w && w.getMessage().getString().contains(text)) {
					return new double[]{(w.getX() + w.getWidth() / 2.0) * scale, (w.getY() + w.getHeight() / 2.0) * scale};
				}
			}
			throw new AssertionError("no button containing " + text);
		});
		context.getInput().setCursorPos(pos[0], pos[1]);
		// Look the left button up by name: it is 0 on 26.2 (GLFW) but 1 on 26.3 (SDL).
		context.getInput().pressMouse(InputConstants.getKey("key.mouse.left").getValue());
	}

	/** The toggle key has no default any more; the key tests bind it to M first. */
	private static void bindToggleToM(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			MobCounterClient.toggleKey.setKey(InputConstants.getKey("key.keyboard.m"));
			KeyMapping.resetMapping();
		});
	}
}
