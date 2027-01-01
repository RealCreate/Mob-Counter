package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.RecipeBookType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Quickcraft with clicks on a recipe in the recipe book of a crafting table, in singleplayer and on a real server.
 * Results are logged as "QUICK:". Run alone with -Ptests=quick.
 * The expected results are what the original mod does: with -PextraMods=quickcraft.jar ours stays off and the same
 * checks are done on the original.
 */
@SuppressWarnings("UnstableApiUsage")
public class QuickCraftGameTest implements FabricClientGameTest {
	private static final List<String> failed = new ArrayList<>();
	private static String where = "";

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!TestFilter.runs("quick")) return;
		failed.clear();
		MobCounterClient.LOGGER.info("QUICK: original mod installed: {}", FabricLoader.getInstance().isModLoaded("quickcraft"));
		where = "singleplayer";
		try (var sp = context.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
			TestWorld.waitForChunks(sp);
			scenarios(context, sp.getServer());
		}
		where = "server";
		Properties properties = new Properties();
		try (ServerSocket free = new ServerSocket(0)) {
			Files.writeString(Path.of("eula.txt"), "eula=true"); // also agreed to in build.gradle
			properties.setProperty("server-port", String.valueOf(free.getLocalPort()));
		} catch (java.io.IOException e) {
			throw new RuntimeException(e);
		}
		try (var server = context.worldBuilder().createServer(properties)) {
			try (var connection = server.connect()) {
				context.waitFor(mc -> mc.player != null && mc.player.onGround(), 1200);
				scenarios(context, server);
			}
		}
		if (!failed.isEmpty()) throw new AssertionError("Quickcraft: " + failed);
	}

	private static void scenarios(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamerule spawn_mobs false");
		server.runCommand("gamemode survival @a");
		BlockPos table = context.computeOnClient(mc -> mc.player.blockPosition().relative(Direction.SOUTH, 2));
		// Look away from the table: what is thrown against it falls down at once and is picked up again after 2 seconds.
		server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 180 -20");
		server.runCommand("setblock " + table.getX() + " " + table.getY() + " " + table.getZ() + " crafting_table");
		context.waitTicks(5);

		open(context, server, table, 0, "oak_log 5");
		context.takeScreenshot("quick-01-recipe-book");
		click(context, 1, 0, false);
		result(context, server, "one click", "4 planks, 4 logs, 0 dirt, 0 in the grid; dropped 0 planks, 0 dirt");

		open(context, server, table, 0, "oak_log 30");
		click(context, 20, 1, false);
		result(context, server, "20 quick clicks", "80 planks, 10 logs, 0 dirt, 0 in the grid; dropped 0 planks, 0 dirt");

		open(context, server, table, 0, "oak_log 64");
		stack(context);
		result(context, server, "Ctrl + Shift", "256 planks, 0 logs, 0 dirt, 0 in the grid; dropped 0 planks, 0 dirt");

		open(context, server, table, 0, "dirt 2240", "oak_log 30");
		click(context, 1, 0, false);
		result(context, server, "full inventory", "4 planks made, 29 logs, 2176 dirt, 0 in the grid; dropped 64 dirt");

		open(context, server, table, 0, "dirt 2240", "oak_log 30");
		click(context, 20, 4, false);
		result(context, server, "full inventory, 20 clicks", "80 planks made, 10 logs, 2176 dirt, 0 in the grid; dropped 64 dirt");

		open(context, server, table, 0, "dirt 2176", "oak_log 128");
		stack(context);
		result(context, server, "full inventory, Ctrl + Shift", "256 planks made, 64 logs, 2112 dirt, 0 in the grid; dropped 64 dirt");

		open(context, server, table, 0, "dirt 64", "oak_log 5");
		click(context, 1, 0, true);
		result(context, server, "Alt", "4 planks, 4 logs, 0 dirt, 0 in the grid; dropped 0 planks, 64 dirt");

		open(context, server, table, 8, "oak_log 5");
		click(context, 1, 0, true);
		result(context, server, "Alt, planks land in the hand", "0 planks, 4 logs, 0 dirt, 0 in the grid; dropped 4 planks, 0 dirt");

		open(context, server, table, 0, "oak_log 5");
		context.getInput().holdControl();
		context.runOnClient(mc -> {
			var menu = mc.player.containerMenu;
			int logs = -1;
			for (int i = 10; i < menu.slots.size(); i++) if (menu.slots.get(i).getItem().is(Items.OAK_LOG)) logs = i;
			mc.gameMode.handleContainerInput(menu.containerId, logs, 0, ContainerInput.PICKUP, mc.player);
			mc.gameMode.handleContainerInput(menu.containerId, 1, 0, ContainerInput.PICKUP, mc.player);
		});
		context.waitTicks(15);
		context.getInput().releaseControl();
		result(context, server, "filled by hand with Ctrl", "20 planks, 0 logs, 0 dirt, 0 in the grid; dropped 0 planks, 0 dirt");

		if (FabricLoader.getInstance().isModLoaded("quickcraft")) return;

		// Together with what only Mob Counter has: a locked slot isn't dropped, continuous crafting doesn't join in.
		open(context, server, table, 0, "dirt 64", "oak_log 5");
		context.runOnClient(mc -> MobCounterConfig.get().lockedSlots.add(0));
		click(context, 1, 0, true);
		context.runOnClient(mc -> MobCounterConfig.get().lockedSlots.clear());
		result(context, server, "Alt with a locked slot", "4 planks, 4 logs, 64 dirt, 0 in the grid; dropped 0 planks, 0 dirt");

		context.runOnClient(mc -> MobCounterConfig.get().craftContinuous = true);
		open(context, server, table, 0, "oak_log 30");
		click(context, 2, 10, false);
		context.runOnClient(mc -> MobCounterConfig.get().craftContinuous = false);
		result(context, server, "2 clicks with continuous crafting", "8 planks, 28 logs, 0 dirt, 0 in the grid; dropped 0 planks, 0 dirt");
	}

	private static void open(ClientGameTestContext context, TestServerContext server, BlockPos table, int hand, String... items) {
		server.runCommand("clear @a");
		server.runCommand("kill @e[type=item]");
		for (String item : items) server.runCommand("give @a " + item);
		context.waitTicks(10);
		// Only one recipe in the book, so it is the first button.
		server.runCommand("recipe take @a *");
		server.runCommand("recipe give @a oak_planks");
		context.waitTicks(10);
		context.runOnClient(mc -> {
			mc.player.getInventory().setSelectedSlot(hand);
			mc.player.getRecipeBook().setOpen(RecipeBookType.CRAFTING, true);
			mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(table), Direction.UP, table, false));
		});
		context.waitForScreen(CraftingScreen.class);
		context.waitTicks(5);
	}

	/** Ctrl (+ Alt) and the mouse on the recipe. */
	private static void click(ClientGameTestContext context, int times, int ticksBetween, boolean alt) {
		double[] at = context.computeOnClient(mc -> {
			double scale = mc.getWindow().getGuiScale();
			int left = (mc.getWindow().getGuiScaledWidth() - 147) / 2 - 86, top = (mc.getWindow().getGuiScaledHeight() - 166) / 2;
			return new double[]{(left + 11 + 12) * scale, (top + 31 + 12) * scale};
		});
		var input = context.getInput();
		input.setCursorPos(at[0], at[1]);
		context.waitTick();
		input.holdControl();
		if (alt) input.holdAlt();
		for (int i = 0; i < times; i++) {
			input.pressMouse(InputConstants.getKey("key.mouse.left").getValue());
			if (ticksBetween > 0) context.waitTicks(ticksBetween);
		}
		context.waitTicks(20);
		if (alt) input.releaseAlt();
		input.releaseControl();
	}

	/** Ctrl + Shift + a click on the recipe. The test's mouse clicks have no Shift, so this does what the click does. */
	private static void stack(ClientGameTestContext context) {
		context.getInput().holdControl();
		context.runOnClient(mc -> mc.gameMode.handlePlaceRecipe(mc.player.containerMenu.containerId,
				mc.player.getRecipeBook().getCollections().stream().flatMap(c -> c.getRecipes().stream()).findFirst().orElseThrow().id(), true));
		context.waitTicks(40);
		context.getInput().releaseControl();
	}

	/**
	 * Compares what is in the inventory, the grid and on the ground, and closes the crafting table. Counted on the
	 * server, which knows best; the game must show the same inventory.
	 */
	private static void result(ClientGameTestContext context, TestServerContext server, String what, String want) {
		context.waitTicks(5);
		String got = server.computeOnServer(srv -> {
			ServerPlayer player = srv.getPlayerList().getPlayers().getFirst();
			int thrown = dropped(player, Items.OAK_PLANKS), planks = player.getInventory().countItem(Items.OAK_PLANKS);
			// Whether the last ones are thrown out too depends on how the ticks fall, also with the original.
			String made = want.contains("made") ? planks + thrown + " planks made" : planks + " planks";
			return made + ", " + contents(player) + "; dropped " + (want.contains("made") ? "" : thrown + " planks, ")
					+ dropped(player, Items.DIRT) + " dirt";
		});
		String[] inventory = {server.computeOnServer(srv -> all(srv.getPlayerList().getPlayers().getFirst())), context.computeOnClient(mc -> all(mc.player))};
		if (!inventory[0].equals(inventory[1])) got += "; the server has " + inventory[0] + " but the game shows " + inventory[1];
		boolean ok = got.equals(want);
		String line = where + ", " + what + ": " + got + (ok ? "" : " (expected " + want + ")");
		MobCounterClient.LOGGER.info("QUICK: {} - {}", ok ? "ok" : "FAILED", line);
		if (!ok) failed.add(line);
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitTicks(5);
	}

	private static String contents(Player player) {
		int inGrid = 0;
		for (int i = 1; i < 10; i++) inGrid += player.containerMenu.slots.get(i).getItem().getCount();
		return player.getInventory().countItem(Items.OAK_LOG) + " logs, " + player.getInventory().countItem(Items.DIRT) + " dirt, " + inGrid + " in the grid";
	}

	private static String all(Player player) {
		return player.getInventory().countItem(Items.OAK_PLANKS) + " planks, " + contents(player);
	}

	private static int dropped(Player player, Item item) {
		int n = 0;
		for (ItemEntity e : player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(16))) {
			if (e.getItem().is(item)) n += e.getItem().getCount();
		}
		return n;
	}
}
