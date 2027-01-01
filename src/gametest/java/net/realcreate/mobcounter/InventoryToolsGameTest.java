package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.util.List;

/**
 * Sorting (a chest and your own inventory) and the saved inventory layout. Screenshots are named "inv-*";
 * results are logged as "INV:". Run alone with -Ptests=inv.
 */
@SuppressWarnings("UnstableApiUsage")
public class InventoryToolsGameTest implements FabricClientGameTest {
	private static void log(String s) {
		MobCounterClient.LOGGER.info("INV: {}", s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
		log("ok - " + message);
	}

	private static String xyz(BlockPos p) {
		return p.getX() + " " + p.getY() + " " + p.getZ();
	}

	private static String describe(List<ItemStack> stacks) {
		StringBuilder b = new StringBuilder();
		for (ItemStack s : stacks) b.append(s.isEmpty() ? "-" : s.getItem() + "x" + s.getCount()).append(' ');
		return b.toString();
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!TestFilter.runs("inv")) return;
		context.runOnClient(mc -> {
			try {
				Files.deleteIfExists(MobCounterConfig.file());
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			MobCounterConfig.load();
		});
		try (TestSingleplayerContext sp = context.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
			TestWorld.waitForChunks(sp);
			sp.getServer().runCommand("gamerule spawn_mobs false");
			sp.getServer().runCommand("time set 6000");
			sp.getServer().runCommand("gamemode survival @p");
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ 0 30");
			context.waitTicks(10);
			BlockPos me = context.computeOnClient(mc -> mc.player.blockPosition());

			// --- Sort a chest: mixed stacks, part stacks of the same item, gaps ---
			BlockPos chest = me.offset(0, 0, 3);
			sp.getServer().runCommand("setblock " + xyz(chest) + " chest[facing=north]{Items:["
					+ "{Slot:0b,id:\"minecraft:stone\",count:10},{Slot:3b,id:\"minecraft:dirt\",count:40},"
					+ "{Slot:5b,id:\"minecraft:stone\",count:60},{Slot:9b,id:\"minecraft:dirt\",count:40},"
					+ "{Slot:12b,id:\"minecraft:oak_log\",count:3},{Slot:20b,id:\"minecraft:dirt\",count:1},"
					+ "{Slot:26b,id:\"minecraft:diamond_sword\",count:1}]}");
			context.waitTicks(10);
			context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
					new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false)));
			context.waitFor(mc -> GameCompat.screen() instanceof AbstractContainerScreen<?>, 100);
			context.waitTicks(5);
			context.takeScreenshot("inv-01-chest-before");
			// A real left click on the sort button: button numbers differ between versions, so this also checks those.
			double[] button = context.computeOnClient(mc -> {
				var screen = (AbstractContainerScreen<?>) GameCompat.screen();
				check(InventoryTools.containerSlots(screen.getMenu()).size() == 27, "chest has 27 sortable slots");
				double[] c = InventoryTools.sortButtonCenter(screen);
				double scale = mc.getWindow().getGuiScale();
				return new double[]{c[0] * scale, c[1] * scale};
			});
			context.getInput().setCursorPos(button[0], button[1]);
			context.waitTicks(2);
			context.getInput().pressMouse(InputConstants.getKey("key.mouse.left").getValue());
			context.waitTicks(10); // let the server answer: if it disagreed, the slots would change back
			context.takeScreenshot("inv-02-chest-sorted");
			context.runOnClient(mc -> {
				var screen = (AbstractContainerScreen<?>) GameCompat.screen();
				List<ItemStack> got = InventoryTools.containerSlots(screen.getMenu()).stream().map(Slot::getItem).toList();
				log("chest after sort: " + describe(got));
				// Game order: stone (1) before dirt before oak log before the sword; full stacks first, then the part stack.
				check(got.get(0).is(Items.STONE) && got.get(0).getCount() == 64, "1st: 64 stone");
				check(got.get(1).is(Items.STONE) && got.get(1).getCount() == 6, "2nd: 6 stone");
				check(got.get(2).is(Items.DIRT) && got.get(2).getCount() == 64, "3rd: 64 dirt");
				check(got.get(3).is(Items.DIRT) && got.get(3).getCount() == 17, "4th: 17 dirt");
				check(got.get(4).is(Items.OAK_LOG) && got.get(4).getCount() == 3, "5th: 3 oak logs");
				check(got.get(5).is(Items.DIAMOND_SWORD), "6th: the sword");
				for (int i = 6; i < got.size(); i++) check(got.get(i).isEmpty(), "slot " + i + " empty");
				check(screen.getMenu().getCarried().isEmpty(), "nothing left on the mouse");
			});
			context.getInput().pressKey(InputConstants.getKey("key.keyboard.escape"));
			context.waitFor(mc -> GameCompat.screen() == null, 100);
			context.waitTicks(2);

			// --- Sort your own inventory with no screen open; the hotbar stays as it is ---
			sp.getServer().runCommand("clear @p");
			sp.getServer().runCommand("item replace entity @p hotbar.0 with minecraft:cobblestone 5");
			sp.getServer().runCommand("item replace entity @p inventory.4 with minecraft:bread 7");
			sp.getServer().runCommand("item replace entity @p inventory.10 with minecraft:cobblestone 30");
			sp.getServer().runCommand("item replace entity @p inventory.20 with minecraft:apple 2");
			sp.getServer().runCommand("item replace entity @p inventory.26 with minecraft:cobblestone 50");
			context.waitTicks(5);
			context.runOnClient(InventoryTools::sortOwnInventory);
			context.waitTicks(10);
			context.runOnClient(mc -> {
				Inventory inv = mc.player.getInventory();
				log("inventory after sort: " + describe(List.of(inv.getItem(9), inv.getItem(10), inv.getItem(11), inv.getItem(12), inv.getItem(13))));
				check(inv.getItem(0).is(Items.COBBLESTONE) && inv.getItem(0).getCount() == 5, "hotbar left alone");
				check(inv.getItem(9).is(Items.COBBLESTONE) && inv.getItem(9).getCount() == 64, "cobblestone merged to 64");
				check(inv.getItem(10).is(Items.COBBLESTONE) && inv.getItem(10).getCount() == 16, "then 16 cobblestone");
				check(inv.getItem(11).is(Items.APPLE) && inv.getItem(12).is(Items.BREAD), "then apple, bread (game order)");
				check(inv.getItem(13).isEmpty() && inv.getItem(35).isEmpty(), "the rest is empty");
			});

			// --- Saved layout ---
			sp.getServer().runCommand("clear @p");
			sp.getServer().runCommand("item replace entity @p hotbar.0 with minecraft:diamond_sword");
			sp.getServer().runCommand("item replace entity @p hotbar.1 with minecraft:diamond_pickaxe");
			sp.getServer().runCommand("item replace entity @p hotbar.8 with minecraft:cooked_beef 20");
			sp.getServer().runCommand("item replace entity @p armor.head with minecraft:iron_helmet");
			sp.getServer().runCommand("item replace entity @p weapon.offhand with minecraft:shield");
			context.waitTicks(5);
			context.runOnClient(InventoryTools::saveLayout);
			check(context.computeOnClient(mc -> MobCounterConfig.get().inventoryLayout.size()) == 5, "layout saved 5 slots");

			// Everything moved around: back to its slots.
			sp.getServer().runCommand("clear @p");
			sp.getServer().runCommand("item replace entity @p hotbar.0 with minecraft:cooked_beef 20");
			sp.getServer().runCommand("item replace entity @p hotbar.3 with minecraft:dirt 5");
			sp.getServer().runCommand("item replace entity @p inventory.0 with minecraft:shield");
			sp.getServer().runCommand("item replace entity @p inventory.5 with minecraft:diamond_pickaxe");
			sp.getServer().runCommand("item replace entity @p inventory.12 with minecraft:iron_helmet");
			sp.getServer().runCommand("item replace entity @p inventory.20 with minecraft:diamond_sword");
			context.waitTicks(5);
			int moved = context.computeOnClient(InventoryTools::arrange);
			context.waitTicks(10);
			context.runOnClient(mc -> {
				Inventory inv = mc.player.getInventory();
				check(inv.getItem(0).is(Items.DIAMOND_SWORD), "sword back in slot 1");
				check(inv.getItem(1).is(Items.DIAMOND_PICKAXE), "pickaxe back in slot 2");
				check(inv.getItem(8).is(Items.COOKED_BEEF) && inv.getItem(8).getCount() == 20, "food back in slot 9");
				check(inv.getItem(39).is(Items.IRON_HELMET), "helmet put on");
				check(inv.getItem(Inventory.SLOT_OFFHAND).is(Items.SHIELD), "shield in the offhand");
				check(count(inv, Items.DIRT) == 5, "the dirt is still there");
			});
			check(moved == 5, "5 slots put back (" + moved + ")");

			// Saved items gone: similar ones stand in (iron pickaxe, bread, stone sword).
			sp.getServer().runCommand("clear @p");
			sp.getServer().runCommand("item replace entity @p inventory.1 with minecraft:iron_pickaxe");
			sp.getServer().runCommand("item replace entity @p inventory.2 with minecraft:bread 9");
			sp.getServer().runCommand("item replace entity @p inventory.3 with minecraft:stone_sword");
			sp.getServer().runCommand("item replace entity @p inventory.4 with minecraft:diamond_sword");
			sp.getServer().runCommand("item replace entity @p inventory.6 with minecraft:golden_helmet");
			context.waitTicks(5);
			context.runOnClient(InventoryTools::arrange);
			context.waitTicks(10);
			context.runOnClient(mc -> {
				Inventory inv = mc.player.getInventory();
				check(inv.getItem(0).is(Items.DIAMOND_SWORD), "the exact sword wins over the stone sword");
				check(inv.getItem(1).is(Items.IRON_PICKAXE), "iron pickaxe stands in for the diamond one");
				check(inv.getItem(8).is(Items.BREAD), "bread stands in for the beef");
				check(inv.getItem(39).is(Items.GOLDEN_HELMET), "golden helmet stands in for the iron one");
			});
			// With "Use similar items" off, nothing stands in.
			sp.getServer().runCommand("item replace entity @p hotbar.1 with minecraft:air");
			sp.getServer().runCommand("item replace entity @p inventory.9 with minecraft:stone_pickaxe");
			context.waitTicks(5);
			context.runOnClient(mc -> {
				MobCounterConfig.get().layoutSimilar = false;
				InventoryTools.arrange(mc);
			});
			context.waitTicks(5);
			check(context.computeOnClient(mc -> mc.player.getInventory().getItem(1).isEmpty()), "no stand-in with similar items off");
			context.runOnClient(mc -> MobCounterConfig.get().layoutSimilar = true);

			// The buttons in your inventory and above a chest.
			context.runOnClient(mc -> GameCompat.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
			context.waitTicks(5);
			context.runOnClient(mc -> GameCompat.toasts().clear());
			context.waitTicks(2);
			context.takeScreenshot("inv-03-inventory-buttons");
			context.setScreen(() -> null);
			context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.INVENTORY));
			context.waitTicks(3);
			context.takeScreenshot("inv-04-settings");
			context.setScreen(() -> null);
			TestWorld.beforeClosing(context);
		}
	}

	private static int count(Inventory inv, Item item) {
		int n = 0;
		for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) n += inv.getItem(i).getCount();
		return n;
	}
}
