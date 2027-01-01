package net.realcreate.mobcounter;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.util.List;

/**
 * The "More features" batch: profiles, compact mode, the chunk line, alerts, the info panel, spawn spots,
 * the lag finder with its marker, and export. Screenshots are named "feat-*"; results are logged as "FEAT:".
 */
@SuppressWarnings("UnstableApiUsage")
public class MobCounterFeaturesGameTest implements FabricClientGameTest {
	private static void log(String s) {
		MobCounterClient.LOGGER.info("FEAT: {}", s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
		log("ok - " + message);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!net.realcreate.mobcounter.TestFilter.runs("feat")) return;
		context.runOnClient(mc -> {
			try {
				Files.deleteIfExists(MobCounterConfig.file());
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			MobCounterConfig.load();
		});
		profileTests(context);

		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestWorld.waitForChunks(sp);
			sp.getServer().runCommand("time set 18000");
			sp.getServer().runCommand("gamerule spawn_mobs false");
			sp.getServer().runCommand("gamemode survival @p");
			sp.getServer().runCommand("effect give @p resistance infinite 4 true");
			sp.getServer().runCommand("effect give @p night_vision infinite 0 true");
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ 0 20");
			String[][] mobs = {{"zombie", "3"}, {"cow", "4"}, {"sheep", "2"}, {"pig", "2"}};
			int i = 0;
			for (String[] m : mobs) {
				for (int n = 0; n < Integer.parseInt(m[1]); n++, i++) {
					sp.getServer().runCommand("execute as @p at @p run summon " + m[0] + " ~" + (-4 + i % 6 * 2) + " ~ ~" + (6 + i / 6 * 2) + " {NoAI:1b,PersistenceRequired:1b}");
				}
			}
			context.runOnClient(mc -> {
				MobCounterConfig cfg = MobCounterConfig.get();
				cfg.enabled = true;
				cfg.hudX = 0;
				cfg.hudY = 0.3f;
			});
			context.waitTicks(30);

			// --- Compact mode and the chunk line ---
			context.runOnClient(mc -> {
				MobCounterConfig.get().compact = true;
				MobCounterConfig.get().showChunkCount = true;
				MobScanner.forceRescan();
			});
			context.waitTicks(10);
			context.takeScreenshot("feat-01-compact-with-chunk-line");
			int compactW = context.computeOnClient(mc -> MobListHud.layout(mc.font, 400, 300, MobScanner.groups(), MobScanner.total()).width());
			check(compactW < 160, "compact counter is narrow (" + compactW + " px)");
			check(context.computeOnClient(mc -> MobScanner.chunkEntities() >= MobScanner.chunkMobs()), "chunk line counts entities and mobs");
			context.runOnClient(mc -> MobCounterConfig.get().compact = false);
			context.waitTicks(5);
			context.takeScreenshot("feat-02-normal-with-chunk-line");
			context.runOnClient(mc -> MobCounterConfig.get().showChunkCount = false);

			// --- Alerts: mark creepers, then one comes near ---
			int before = context.computeOnClient(mc -> MobScanner.alertsShown);
			context.runOnClient(mc -> {
				MobCounterConfig.get().mobForEdit("minecraft:creeper").alert = true;
				MobCounterConfig.get().alertsEnabled = true;
			});
			sp.getServer().runCommand("execute as @p at @p run summon creeper ~6 ~ ~-6 {NoAI:1b,PersistenceRequired:1b}");
			context.waitTicks(30);
			check(context.computeOnClient(mc -> MobScanner.alertsShown) == before + 1, "a creeper coming near gives one alert");
			context.waitTicks(20);
			check(context.computeOnClient(mc -> MobScanner.alertsShown) == before + 1, "the same creeper doesn't alert again");
			context.takeScreenshot("feat-03-creeper-alert-in-chat");
			sp.getServer().runCommand("kill @e[type=creeper]");

			// --- Info panel: a cow right in front of us ---
			sp.getServer().runCommand("execute as @p at @p run summon cow ~ ~ ~5 {NoAI:1b,PersistenceRequired:1b,CustomName:\"Daisy\",Age:-24000}");
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ 0 12");
			context.waitTicks(20);
			List<String> cow = context.computeOnClient(mc -> InfoPanel.describeText(mc, InfoPanel.pick(mc, 1f)));
			log("info panel for cow: " + cow);
			check(cow != null && cow.get(0).equals("Daisy") && cow.stream().anyMatch(l -> l.startsWith("❤ "))
					&& cow.contains("Baby") && cow.get(cow.size() - 1).equals("Minecraft"), "info panel shows a cow's name, health, Baby and mod");
			context.takeScreenshot("feat-04-info-panel-cow");
			sp.getServer().runCommand("kill @e[name=Daisy]");

			// --- Info panel: a half-grown wheat crop, then stone with an empty hand ---
			sp.getServer().runCommand("execute as @p at @p run setblock ~ ~-1 ~2 farmland");
			sp.getServer().runCommand("execute as @p at @p run setblock ~ ~ ~2 wheat[age=3]");
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ 0 30");
			context.waitTicks(10);
			List<String> wheat = context.computeOnClient(mc -> InfoPanel.describeText(mc, InfoPanel.pick(mc, 1f)));
			log("info panel for wheat: " + wheat);
			check(wheat != null && wheat.contains("Growth: 43%"), "info panel shows crop growth");
			context.takeScreenshot("feat-05-info-panel-wheat");
			sp.getServer().runCommand("execute as @p at @p run setblock ~ ~ ~2 stone");
			context.waitTicks(5);
			List<String> stone = context.computeOnClient(mc -> InfoPanel.describeText(mc, InfoPanel.pick(mc, 1f)));
			log("info panel for stone: " + stone);
			check(stone != null && stone.contains("Needs Wooden Pickaxe or better"), "info panel: stone needs a wooden pickaxe");
			context.takeScreenshot("feat-06-info-panel-stone");
			String[][] ores = {{"iron_ore", "Needs Stone Pickaxe or better"}, {"diamond_ore", "Needs Iron Pickaxe or better"},
					{"obsidian", "Needs Diamond Pickaxe or better"}, {"oak_log", "Best tool: Axe"}};
			for (String[] ore : ores) {
				sp.getServer().runCommand("execute as @p at @p run setblock ~ ~ ~2 " + ore[0]);
				context.waitTicks(5);
				List<String> lines = context.computeOnClient(mc -> InfoPanel.describeText(mc, InfoPanel.pick(mc, 1f)));
				check(lines != null && lines.contains(ore[1]), "info panel tool for " + ore[0] + ": " + lines);
			}
			sp.getServer().runCommand("item replace entity @p weapon.mainhand with iron_pickaxe");
			sp.getServer().runCommand("execute as @p at @p run setblock ~ ~ ~2 diamond_ore");
			context.waitTicks(5);
			List<String> held = context.computeOnClient(mc -> InfoPanel.describeText(mc, InfoPanel.pick(mc, 1f)));
			check(held != null && held.contains("Can harvest with what you hold"), "info panel: iron pickaxe can harvest diamond ore");
			context.takeScreenshot("feat-06b-info-panel-diamond-ore-with-iron-pickaxe");
			sp.getServer().runCommand("item replace entity @p weapon.mainhand with air");
			sp.getServer().runCommand("execute as @p at @p run setblock ~ ~ ~2 obsidian");
			context.waitTicks(5);
			context.takeScreenshot("feat-06c-info-panel-obsidian-empty-hand");
			sp.getServer().runCommand("execute as @p at @p run setblock ~ ~ ~2 air");

			// --- Spawn spots: a dark room next to the open (night) field ---
			sp.getServer().runCommand("execute as @p at @p run fill ~-12 ~-1 ~-12 ~-4 ~3 ~-4 stone hollow");
			context.runOnClient(mc -> {
				MobCounterConfig.get().spawnSpots = true;
				MobCounterConfig.get().enabled = false;
			});
			context.waitTicks(25);
			int[] spots = context.computeOnClient(mc -> {
				int always = 0, night = 0;
				for (SpawnSpots.Spot s : SpawnSpots.spots()) if (s.always()) always++; else night++;
				return new int[]{always, night};
			});
			log("spawn spots: " + spots[0] + " any time, " + spots[1] + " at night");
			check(spots[0] > 0 && spots[1] > 0, "spawn spots: red ones in the dark room, yellow ones outside");
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ -135 30");
			context.waitTicks(10);
			context.takeScreenshot("feat-07-spawn-spots-outside");
			sp.getServer().runCommand("execute as @p at @p run tp @s ~-8 ~ ~-8 0 40");
			context.waitTicks(15);
			context.takeScreenshot("feat-08-spawn-spots-inside-dark-room");
			sp.getServer().runCommand("execute as @p at @p run tp @s ~8 ~ ~8 0 20");
			context.runOnClient(mc -> MobCounterConfig.get().spawnSpots = false);

			// --- Lag finder: a pile of 60 items far away, then mark it ---
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ 0 0");
			for (int k = 0; k < 60; k++) {
				sp.getServer().runCommand("execute as @p at @p run summon item " + (40 + k % 3) + " ~1 " + (40 + k / 20) + " {Item:{id:\"minecraft:cobblestone\",count:1},PickupDelay:32767,Age:-32768}");
			}
			context.waitTicks(30);
			context.setScreen(() -> new LagFinderScreen(null));
			context.waitTicks(5);
			context.takeScreenshot("feat-09-lag-finder");
			List<LagFinder.ChunkReport> reports = context.computeOnClient(LagFinder::scan);
			check(!reports.isEmpty() && reports.get(0).entities() >= 60, "lag finder puts the item pile first (" + reports.get(0).entities() + ")");
			context.runOnClient(mc -> LagFinder.mark(mc, LagFinder.scan(mc).get(0)));
			context.setScreen(() -> null);
			context.waitTicks(10);
			context.takeScreenshot("feat-10-marker-tracer-and-box");
			check(context.computeOnClient(mc -> Marker.get() != null), "marker is set");
			sp.getServer().runCommand("execute as @p at @p run tp @s 41 ~ 41");
			context.waitTicks(10);
			check(context.computeOnClient(mc -> Marker.get() == null), "marker goes away when you get there");
			sp.getServer().runCommand("kill @e[type=item]");

			// --- Export ---
			context.runOnClient(Exporter::export);
			String text = context.computeOnClient(mc -> {
				try {
					return Files.readString(Exporter.lastExport);
				} catch (Exception e) {
					return "";
				}
			});
			log("export:\n" + text);
			check(text.contains("Mobs within") && text.contains("Cow"), "export file has the mob counts");

			context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.UTILITIES));
			context.waitTicks(5);
			context.takeScreenshot("feat-11-features-screen");
			context.setScreen(() -> new EspSettingsScreen(null));
			context.waitTicks(5);
			context.getInput().typeChars("creep");
			context.waitTicks(3);
			context.takeScreenshot("feat-12-alert-button-in-mob-list");
			context.setScreen(() -> null);
			TestWorld.beforeClosing(context);
		}

		context.runOnClient(mc -> {
			try {
				Files.deleteIfExists(MobCounterConfig.file());
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			MobCounterConfig.load();
		});
	}

	/** Profiles keep their own settings, survive a restart (reload from disk), and can be deleted. */
	private static void profileTests(ClientGameTestContext context) {
		context.runOnClient(mc -> {
			MobCounterConfig.get().range = 64;
			MobCounterConfig.save();
			MobCounterConfig.saveAsProfile("Farming");
			MobCounterConfig.get().range = 16;
			MobCounterConfig.get().compact = true;
			MobCounterConfig.save();
		});
		check(context.computeOnClient(mc -> {
			MobCounterConfig.switchProfile(MobCounterConfig.DEFAULT_PROFILE);
			return MobCounterConfig.get().range == 64 && !MobCounterConfig.get().compact;
		}), "switching back to Default brings its settings back");
		check(context.computeOnClient(mc -> MobCounterConfig.nextProfile().equals("Farming")
				&& MobCounterConfig.get().range == 16 && MobCounterConfig.get().compact), "next profile is Farming with its own settings");
		check(context.computeOnClient(mc -> {
			MobCounterConfig.load();
			MobCounterConfig cfg = MobCounterConfig.get();
			return cfg.activeProfile.equals("Farming") && cfg.range == 16 && cfg.profileNames().size() == 2;
		}), "profiles are still there after loading the file again");
		check(context.computeOnClient(mc -> MobCounterConfig.deleteProfile("Farming")
				&& MobCounterConfig.get().activeProfile.equals(MobCounterConfig.DEFAULT_PROFILE)
				&& MobCounterConfig.get().range == 64), "deleting the active profile switches to the other one");
		check(context.computeOnClient(mc -> !MobCounterConfig.deleteProfile(MobCounterConfig.DEFAULT_PROFILE)),
				"the last profile can't be deleted");
	}
}
