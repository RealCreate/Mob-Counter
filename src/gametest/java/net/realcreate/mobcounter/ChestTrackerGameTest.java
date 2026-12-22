package net.realcreate.mobcounter;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.List;

/**
 * Chest tracker: open real chests (single, double, one holding a shulker box), search, highlight, open a
 * found chest, break one, and save/load. With Xaero's Minimap installed (-Pxaero) also checks the waypoints.
 * Screenshots are named "chest-*"; results are logged as "CHEST:".
 */
@SuppressWarnings("UnstableApiUsage")
public class ChestTrackerGameTest implements FabricClientGameTest {
	private static void log(String s) {
		MobCounterClient.LOGGER.info("CHEST: {}", s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
		log("ok - " + message);
	}

	/** Right-clicks a block like the player would, then waits for the container screen. */
	private static void open(ClientGameTestContext context, BlockPos pos) {
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
		context.waitFor(mc -> GameCompat.screen() instanceof AbstractContainerScreen<?>, 100);
		context.waitTicks(5);
	}

	private static void close(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.getKey("key.keyboard.escape"));
		context.waitFor(mc -> GameCompat.screen() == null, 100);
		context.waitTicks(2);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!net.realcreate.mobcounter.TestFilter.runs("chest")) return;
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestWorld.waitForChunks(sp);
			sp.getServer().runCommand("gamerule spawn_mobs false");
			sp.getServer().runCommand("time set 6000");
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ 0 30");
			context.waitTicks(10);
			BlockPos me = context.computeOnClient(mc -> mc.player.blockPosition());
			BlockPos single = me.offset(-2, 0, 3);
			BlockPos left = me.offset(1, 0, 3), right = me.offset(2, 0, 3);
			String shulker = "{Slot:2b,id:\"minecraft:shulker_box\",count:1,components:{\"minecraft:container\":[{slot:0,item:{id:\"minecraft:diamond\",count:7}}]}}";
			sp.getServer().runCommand("setblock " + xyz(single) + " chest[facing=north]{Items:[{Slot:0b,id:\"minecraft:iron_ingot\",count:32},{Slot:1b,id:\"minecraft:bread\",count:5}," + shulker + "]}");
			sp.getServer().runCommand("setblock " + xyz(left) + " chest[facing=north,type=left]{Items:[{Slot:0b,id:\"minecraft:gold_ingot\",count:20}]}");
			sp.getServer().runCommand("setblock " + xyz(right) + " chest[facing=north,type=right]{Items:[{Slot:0b,id:\"minecraft:iron_ingot\",count:10}]}");
			context.waitTicks(10);

			// --- Open the single chest and the double chest ---
			open(context, single);
			context.takeScreenshot("chest-01-open-single");
			close(context);
			ChestTracker.Record r1 = context.computeOnClient(mc -> ChestTracker.find(mc.level, single));
			check(r1 != null && r1.merged().getFirst().getCount() == 32 && r1.other() == null, "single chest remembered with 32 iron");

			open(context, right);
			close(context);
			ChestTracker.Record r2 = context.computeOnClient(mc -> ChestTracker.find(mc.level, left));
			check(r2 != null && r2.other() != null && r2.items().size() == 2, "double chest remembered as one, with both halves' items");
			check(context.computeOnClient(mc -> ChestTracker.find(mc.level, right)) == r2, "either half finds the double chest");

			// --- Search: iron is in both chests, diamonds inside the shulker box ---
			List<ChestTracker.ItemHit> iron = context.computeOnClient(mc -> ChestTracker.search(mc, "iron"));
			check(iron.size() == 1 && iron.getFirst().total() == 42 && iron.getFirst().chests().size() == 2, "search 'iron': 42 in 2 chests");
			List<ChestTracker.ItemHit> diamonds = context.computeOnClient(mc -> ChestTracker.search(mc, "diamond"));
			check(diamonds.size() == 1 && diamonds.getFirst().total() == 7 && diamonds.getFirst().insideShulker(), "search finds diamonds inside a shulker box");

			context.setScreen(() -> new ChestSearchScreen(null));
			context.waitTicks(3);
			context.takeScreenshot("chest-02-search-empty-nearest");
			context.getInput().typeChars("iron");
			context.waitTicks(3);
			context.takeScreenshot("chest-03-search-iron");
			context.runOnClient(mc -> ((ChestSearchScreen) GameCompat.screen()).searchAndPick("iron"));
			context.waitTicks(5);
			check(context.computeOnClient(mc -> ChestHighlights.entries().size() == 2 && Marker.get() != null), "picking a result highlights both chests and points at the nearest");
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~-4 0 20");
			context.waitTicks(10);
			context.takeScreenshot("chest-04-highlighted-chests");
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~4 0 30");
			context.waitTicks(5);

			if (XaeroBridge.PRESENT) {
				int[] counts = context.computeOnClient(mc -> XaeroBridge.counts());
				log("xaero waypoints: found " + counts[0] + ", all " + counts[1]);
				check(counts[0] == 2, "Xaero's Minimap has 2 found-chest waypoints");
			}

			// --- Info panel shows what a remembered chest holds ---
			List<String> info = context.computeOnClient(mc -> InfoPanel.describeText(mc,
					new BlockHitResult(Vec3.atCenterOf(single), Direction.UP, single, false)));
			log("info panel: " + info);
			check(info != null && info.stream().anyMatch(l -> l.startsWith("Has: 32× Iron Ingot")), "info panel shows the chest's contents");

			// --- Inside a found chest, the slots with the searched item are marked ---
			open(context, single);
			int marked = context.computeOnClient(mc -> countMarkedSlots(mc));
			context.takeScreenshot("chest-04b-searched-item-marked-in-chest");
			check(marked == 1, "inside the chest, the iron slot is marked (" + marked + " marked)");
			close(context);

			// --- Opening a found chest stops highlighting it ---
			check(context.computeOnClient(mc -> ChestHighlights.entries().size() == 1), "opening a found chest un-highlights it");

			// --- Save and load ---
			check(context.computeOnClient(mc -> {
				ChestTracker.saveNow();
				ChestTracker.load(mc, ChestTracker.worldKey(mc));
				ChestTracker.Record back = ChestTracker.find(mc.level, single);
				return back != null && back.items().size() == 3 && ChestTracker.records(mc.level).size() == 2;
			}), "remembered chests come back after saving and loading (with the shulker box contents)");
			check(context.computeOnClient(mc -> ChestTracker.search(mc, "diamond").size() == 1), "shulker box contents survive saving");

			// --- Searching for something inside a shulker box marks the shulker box ---
			context.setScreen(() -> new ChestSearchScreen(null));
			context.waitTicks(3);
			context.runOnClient(mc -> ((ChestSearchScreen) GameCompat.screen()).searchAndPick("diamond"));
			context.waitTicks(3);
			open(context, single);
			int shulkerMarked = context.computeOnClient(mc -> countMarkedSlots(mc));
			context.takeScreenshot("chest-04c-shulker-with-diamonds-marked");
			check(shulkerMarked == 1, "the shulker box holding diamonds is marked (" + shulkerMarked + " marked)");
			close(context);
			check(context.computeOnClient(mc -> ChestHighlights.searched() == null), "the search mark ends once the last found chest was opened");

			// --- Copper chests stay remembered when they oxidise ---
			BlockPos copper = me.offset(-4, 0, 3);
			sp.getServer().runCommand("setblock " + xyz(copper) + " copper_chest[facing=north]{Items:[{Slot:0b,id:\"minecraft:emerald\",count:3}]}");
			context.waitTicks(5);
			open(context, copper);
			close(context);
			check(context.computeOnClient(mc -> ChestTracker.find(mc.level, copper) != null), "copper chest remembered");
			sp.getServer().runCommand("setblock " + xyz(copper) + " oxidized_copper_chest[facing=north]");
			context.waitTicks(30);
			ChestTracker.Record oxidised = context.computeOnClient(mc -> ChestTracker.find(mc.level, copper));
			check(oxidised != null && oxidised.blockId.equals("minecraft:oxidized_copper_chest"), "an oxidised copper chest is still remembered (with the new look)");
			sp.getServer().runCommand("setblock " + xyz(copper) + " air");
			context.waitTicks(30);

			// --- Xaero: all remembered chests on the world map ---
			if (XaeroBridge.PRESENT) {
				context.runOnClient(mc -> MobCounterConfig.get().chestXaero = MobCounterConfig.XAERO_ALL);
				context.waitTicks(45);
				int[] counts = context.computeOnClient(mc -> XaeroBridge.counts());
				check(counts[1] == 2, "Xaero world map layer has both remembered chests (" + counts[1] + ")");
				context.takeScreenshot("chest-05-with-xaero-minimap");
				context.getInput().pressKey(InputConstants.getKey("key.keyboard.m"));
				context.waitTicks(40);
				context.takeScreenshot("chest-06-xaero-world-map");
				context.getInput().pressKey(InputConstants.getKey("key.keyboard.escape"));
				context.waitTicks(10);
				context.runOnClient(mc -> MobCounterConfig.get().chestXaero = MobCounterConfig.XAERO_FOUND);
			}

			// --- Break the single chest: it is forgotten once the game notices it's gone ---
			sp.getServer().runCommand("setblock " + xyz(single) + " air");
			context.waitTicks(80);
			check(context.computeOnClient(mc -> ChestTracker.find(mc.level, single) == null), "a broken chest is forgotten");
			check(context.computeOnClient(mc -> ChestTracker.find(mc.level, left) != null), "the other chest is still remembered");

			// --- Break one half of the double chest: it becomes a single chest record ---
			sp.getServer().runCommand("setblock " + xyz(right) + " air");
			context.waitTicks(80);
			ChestTracker.Record half = context.computeOnClient(mc -> ChestTracker.find(mc.level, left));
			check(half != null && half.other() == null, "breaking one half leaves a single chest");

			// --- All dimensions: from the Nether, the Overworld's containers can still be searched ---
			sp.getServer().runCommand("execute in minecraft:the_nether run tp @p 0 120 0");
			context.waitTicks(60);
			check(context.computeOnClient(mc -> ChestTracker.search(mc, "gold", false).isEmpty()), "'Here' in the Nether finds no Overworld gold");
			List<ChestTracker.ItemHit> gold = context.computeOnClient(mc -> ChestTracker.search(mc, "gold", true));
			check(gold.size() == 1 && gold.getFirst().chests().getFirst().dim().equals("minecraft:overworld"),
					"'All' in the Nether finds the Overworld gold");
			context.setScreen(() -> new ChestSearchScreen(null));
			context.waitTicks(3);
			context.runOnClient(mc -> {
				ChestSearchScreen screen = (ChestSearchScreen) GameCompat.screen();
				screen.showAllDimensions(true);
			});
			context.waitTicks(2);
			context.runOnClient(mc -> ((ChestSearchScreen) GameCompat.screen()).searchFor(""));
			context.waitTicks(3);
			context.runOnClient(mc -> ((ChestSearchScreen) GameCompat.screen()).showTab(1));
			context.waitTicks(3);
			context.takeScreenshot("chest-07-containers-all-dimensions-from-nether");
			context.runOnClient(mc -> ((ChestSearchScreen) GameCompat.screen()).showTab(0));
			context.waitTicks(3);
			context.runOnClient(mc -> ((ChestSearchScreen) GameCompat.screen()).searchAndPick("gold"));
			context.waitTicks(3);
			context.takeScreenshot("chest-08-picked-item-in-other-dimension");
			check(context.computeOnClient(mc -> ChestHighlights.entries().isEmpty() && GameCompat.screen() == null),
					"picking an item that is only in another dimension highlights nothing here (and says where it is)");
			context.runOnClient(mc -> ChestSearchScreen.resetForTest());
			sp.getServer().runCommand("execute in minecraft:overworld run tp @p " + xyz(me) + " 0 30");
			context.waitTicks(60);

			// --- A container you are far away from is never forgotten; it is once you come back and it's gone ---
			sp.getServer().runCommand("execute as @p at @p run tp @s ~80 ~ ~");
			context.waitTicks(40);
			sp.getServer().runCommand("setblock " + xyz(left) + " air");
			context.waitTicks(80);
			check(context.computeOnClient(mc -> ChestTracker.find(mc.level, left) != null), "a far-away container stays remembered");
			sp.getServer().runCommand("execute as @p at @p run tp @s ~-80 ~ ~");
			context.waitTicks(100);
			check(context.computeOnClient(mc -> ChestTracker.find(mc.level, left) == null), "back near it, a container that is gone is forgotten");

			// --- Lists saved by address in older versions are copied into the right server world ---
			context.runOnClient(mc -> ChestTracker.forgetAll());
			BlockPos base = me.offset(3, 0, -3);
			sp.getServer().runCommand("setblock " + xyz(base) + " barrel");
			context.waitTicks(5);
			String world = ChestTracker.WORLD_PREFIX + "gametest";
			java.nio.file.Path folder = ChestTracker.folder();
			// This server's old list: the barrel here, a far-away chest, and an item from another server's mod.
			writeFile(folder.resolve("mp_my.server.net.json"), "{\"version\":1,\"dimensions\":{\"minecraft:overworld\":["
					+ "{\"pos\":[" + base.getX() + "," + base.getY() + "," + base.getZ() + "],\"block\":\"minecraft:barrel\",\"title\":\"\",\"updated\":1,"
					+ "\"items\":[{\"id\":\"minecraft:diamond\",\"count\":5},{\"id\":\"othermod:widget\",\"count\":1}]},"
					+ "{\"pos\":[9000,64,9000],\"block\":\"minecraft:chest\",\"title\":\"Far\",\"updated\":1,\"items\":[{\"id\":\"minecraft:emerald\",\"count\":9}]}]}}");
			// Another world's list (lobby): its container isn't here, so it must not be copied in.
			BlockPos empty = me.offset(-3, 0, -3);
			writeFile(folder.resolve("mp_lobby.json"), "{\"version\":1,\"dimensions\":{\"minecraft:overworld\":["
					+ "{\"pos\":[" + empty.getX() + "," + empty.getY() + "," + empty.getZ() + "],\"block\":\"minecraft:chest\",\"title\":\"\",\"updated\":1,"
					+ "\"items\":[{\"id\":\"minecraft:cake\",\"count\":1}]}]}}");
			context.runOnClient(mc -> ChestTracker.keyForTest = world);
			context.waitTicks(60);
			check(context.computeOnClient(mc -> ChestTracker.find(mc.level, base) != null
					&& ChestTracker.find(mc.level, new BlockPos(9000, 64, 9000)) != null), "the old list whose barrel is here is copied in, far containers too");
			check(context.computeOnClient(mc -> ChestTracker.search(mc, "cake", true).isEmpty()), "the lobby's old list is not copied in");
			check(context.computeOnClient(mc -> {
				ChestTracker.saveNow();
				ChestTracker.flush();
				return readSaved(world).contains("othermod:widget");
			}), "an item this game can't read is kept in the file, not thrown away");
			check(java.nio.file.Files.exists(folder.resolve("mp_my.server.net.json")), "the old list file is kept");
			context.runOnClient(mc -> {
				ChestTracker.keyForTest = null;
				try {
					java.nio.file.Files.deleteIfExists(folder.resolve("mp_my.server.net.json"));
					java.nio.file.Files.deleteIfExists(folder.resolve("mp_lobby.json"));
					java.nio.file.Files.deleteIfExists(folder.resolve("imported.json"));
					java.nio.file.Files.deleteIfExists(ChestTracker.file(world));
				} catch (java.io.IOException e) {
					throw new RuntimeException(e);
				}
			});
			context.waitTicks(5);

			savingInBackground(context);

			context.runOnClient(mc -> ChestHighlights.clear());
			context.runOnClient(mc -> ChestTracker.forgetAll());
			context.runOnClient(mc -> ChestTracker.saveNow());
		}
	}

	/** A big list from an older version: converted, and saved without the game waiting for it. */
	private static void savingInBackground(ClientGameTestContext context) {
		String world = ChestTracker.WORLD_PREFIX + "saving";
		java.nio.file.Path file = ChestTracker.file(world), old = ChestTracker.oldFile(world), backups = ChestTracker.backupFolder(world);
		int chests = 5000;
		BlockPos first = new BlockPos(100000, 64, 100000);
		String stack = "{\"id\":\"minecraft:diamond_sword\",\"count\":1,\"components\":{\"minecraft:enchantments\":{\"minecraft:sharpness\":5}}}";
		String items = String.join(",", java.util.Collections.nCopies(27, stack)) + ",{\"id\":\"othermod:widget\",\"count\":1}";
		StringBuilder json = new StringBuilder("{\"version\":1,\"dimensions\":{\"minecraft:overworld\":[");
		for (int i = 0; i < chests; i++) {
			if (i > 0) json.append(',');
			json.append("{\"pos\":[").append(first.getX() + 2 * i).append(",64,100000],\"block\":\"minecraft:chest\",\"title\":\"\",\"updated\":1,\"items\":[")
					.append(items).append("]}");
		}
		writeFile(old, json.append("]}}").toString());
		for (int day = 1; day <= 7; day++) writeFile(backups.resolve("2020-01-0" + day + ".json"), "{}");

		// The save thread is held up, like by a very slow disk: the game has to go on.
		var disk = holdSaver();
		context.runOnClient(mc -> ChestTracker.keyForTest = world);
		context.waitTicks(5);
		check(context.computeOnClient(mc -> ChestTracker.records(mc.level).size()) == chests, "a list from an older version is loaded");
		check(!java.nio.file.Files.exists(file) && java.nio.file.Files.exists(old), "the game goes on while the list isn't written yet");
		disk.countDown();
		context.runOnClient(mc -> ChestTracker.flush());
		String saved = readSaved(world);
		check(saved.contains("minecraft:sharpness") && saved.contains("othermod:widget"), "the list is converted to the compressed file");
		check(!java.nio.file.Files.exists(old), "the old file is moved away");
		try (var list = java.nio.file.Files.list(backups)) {
			List<String> names = list.map(f -> f.getFileName().toString()).sorted().toList();
			check(names.size() == 5 && names.getFirst().equals("2020-01-04.json"), "the old file is a backup now, and only the last 5 are kept " + names);
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}

		// What is being saved doesn't change with the records.
		var disk2 = holdSaver();
		long[] nanos = context.computeOnClient(mc -> {
			ChestTracker.markDirty();
			long t = System.nanoTime();
			ChestTracker.saveNow();
			long game = System.nanoTime() - t;
			ChestTracker.forgetAll();
			t = System.nanoTime();
			disk2.countDown();
			ChestTracker.flush();
			return new long[] {game, System.nanoTime() - t};
		});
		log("saving " + chests + " chests: " + nanos[0] / 1000 + " us on the game thread, " + nanos[1] / 1000 + " us in the background");
		check(nanos[0] < nanos[1], "the work is done in the background");
		check(context.computeOnClient(mc -> {
			ChestTracker.load(mc, world);
			ChestTracker.Record back = ChestTracker.find(mc.level, first);
			return ChestTracker.records(mc.level).size() == chests && back != null && back.items().size() == 27
					&& back.items().getFirst().isEnchanted();
		}), "a save keeps the list as it was when it started");

		// Nothing changed: nothing is written.
		check(context.computeOnClient(mc -> {
			ChestTracker.flush();
			deleteFile(file);
			ChestTracker.saveNow();
			ChestTracker.flush();
			return !java.nio.file.Files.exists(file);
		}), "without changes nothing is saved");

		context.runOnClient(mc -> {
			ChestTracker.keyForTest = null;
			for (java.io.File f : backups.toFile().listFiles()) deleteFile(f.toPath());
			deleteFile(backups);
		});
		context.waitTicks(5);
	}

	private static void deleteFile(java.nio.file.Path f) {
		try {
			java.nio.file.Files.delete(f);
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
	}

	/** Keeps the save thread busy until the latch is released. */
	private static java.util.concurrent.CountDownLatch holdSaver() {
		var latch = new java.util.concurrent.CountDownLatch(1);
		ChestTracker.SAVER.submit(() -> latch.await(50, java.util.concurrent.TimeUnit.SECONDS));
		return latch;
	}

	private static String readSaved(String world) {
		try (var in = new java.util.zip.GZIPInputStream(java.nio.file.Files.newInputStream(ChestTracker.file(world)))) {
			return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
	}

	/** How many slots of the open container screen are marked as holding the searched item. */
	private static int countMarkedSlots(Minecraft mc) {
		if (!(GameCompat.screen() instanceof AbstractContainerScreen<?> screen)) return -1;
		int n = 0;
		for (var slot : screen.getMenu().slots) if (ChestHighlights.slotMatches(slot)) n++;
		return n;
	}

	private static void writeFile(java.nio.file.Path f, String text) {
		try {
			java.nio.file.Files.createDirectories(f.getParent());
			java.nio.file.Files.writeString(f, text);
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
	}

	private static String xyz(BlockPos p) {
		return p.getX() + " " + p.getY() + " " + p.getZ();
	}
}
