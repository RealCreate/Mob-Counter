package net.realcreate.mobcounter;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.util.List;

/**
 * Sorting in rows and columns, move and throw, Item Scroller moves, locked slots, gear sets, auto refill, crafting
 * help and quick trading. After each step the server must agree with what the client shows. Screenshots are named
 * "move-*"; results are logged as "MOVE:". Run alone with -Ptests=move.
 */
@SuppressWarnings("UnstableApiUsage")
public class ItemMovingGameTest implements FabricClientGameTest {
	private static void log(String s) {
		MobCounterClient.LOGGER.info("MOVE: {}", s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
		log("ok - " + message);
	}

	private ClientGameTestContext context;
	private TestSingleplayerContext sp;

	private void command(String... commands) {
		for (String c : commands) sp.getServer().runCommand(c);
		context.waitTicks(5);
	}

	private static AbstractContainerScreen<?> screen() {
		return (AbstractContainerScreen<?>) GameCompat.screen();
	}

	private static List<Slot> chest() {
		return InventoryTools.containerSlots(screen().getMenu());
	}

	private static Slot mine(int inventorySlot) {
		for (Slot s : screen().getMenu().slots) {
			if (s.container instanceof Inventory && s.getContainerSlot() == inventorySlot) return s;
		}
		throw new IllegalStateException("no slot " + inventorySlot);
	}

	private static double[] at(Slot slot) {
		return MouseTweaks.slotCenter(screen(), slot);
	}

	private static int count(List<Slot> slots, Item item) {
		int n = 0;
		for (Slot s : slots) if (s.getItem().is(item)) n += s.getItem().getCount();
		return n;
	}

	private static String describe(List<ItemStack> stacks) {
		StringBuilder b = new StringBuilder();
		for (ItemStack s : stacks) b.append(s.isEmpty() ? "-" : s.getItem() + "x" + s.getCount()).append(' ');
		return b.toString();
	}

	/** Waits, then checks that the server has the same items in every slot as the client shows. */
	private void inSync(String after) {
		context.waitTicks(10);
		String client = context.computeOnClient(mc -> describe(mc.player.containerMenu.slots.stream().map(Slot::getItem).toList()));
		String server = sp.getServer().computeOnServer(s -> describe(
				s.getPlayerList().getPlayers().getFirst().containerMenu.slots.stream().map(Slot::getItem).toList()));
		check(client.equals(server), "client and server agree after " + after + (client.equals(server) ? "" : "\n" + client + "\n" + server));
	}

	private void open(BlockPos pos) {
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
		context.waitFor(mc -> GameCompat.screen() instanceof AbstractContainerScreen<?>, 100);
		context.waitTicks(5);
	}

	private void close() {
		context.runOnClient(mc -> mc.player.closeContainer());
		context.waitFor(mc -> GameCompat.screen() == null, 100);
		context.waitTicks(3);
	}

	private void openChest(BlockPos pos, String items) {
		command("setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " air",
				"setblock " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + " chest[facing=north]{Items:[" + items + "]}");
		open(pos);
	}

	private static String item(int slot, String id, int count) {
		return "{Slot:" + slot + "b,id:\"minecraft:" + id + "\",count:" + count + "}";
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!TestFilter.runs("move")) return;
		this.context = context;
		context.runOnClient(mc -> {
			try {
				Files.deleteIfExists(MobCounterConfig.file());
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			MobCounterConfig.load();
		});
		try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
			sp = world;
			TestWorld.waitForChunks(sp);
			command("gamerule spawn_mobs false", "time set 6000", "gamemode survival @p", "execute as @p at @p run tp @s ~ ~ ~ 0 30");
			BlockPos me = context.computeOnClient(mc -> mc.player.blockPosition());
			BlockPos block = me.offset(0, 0, 2);
			sorting(block);
			moving(block);
			scroller(block);
			gearSets();
			refill(me);
			crafting(block);
			trading();
			context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.INVENTORY));
			context.waitTicks(3);
			context.takeScreenshot("move-10-settings");
			context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.INVENTORY, "scroller"));
			context.waitTicks(3);
			context.takeScreenshot("move-11-settings-scroller");
			context.setScreen(() -> null);
			TestWorld.beforeClosing(context);
		}
	}

	private void sorting(BlockPos block) {
		String mixed = String.join(",", item(0, "dirt", 64), item(4, "stone", 64), item(7, "dirt", 64), item(11, "oak_log", 5),
				item(13, "stone", 20), item(22, "dirt", 10));
		openChest(block, mixed);
		context.runOnClient(mc -> InventoryTools.sort(mc, screen().getMenu(), chest(), InventoryTools.Shape.ROWS));
		inSync("sorting in rows");
		context.runOnClient(mc -> {
			List<Slot> c = chest();
			check(c.get(0).getItem().is(Items.STONE) && c.get(1).getItem().is(Items.STONE) && !c.get(2).hasItem(), "row 1 is stone");
			check(c.get(9).getItem().is(Items.DIRT) && c.get(10).getItem().is(Items.DIRT) && c.get(11).getItem().is(Items.DIRT)
					&& !c.get(12).hasItem(), "row 2 is dirt");
			check(c.get(11).getItem().getCount() == 10, "the part stack of dirt is last");
			check(c.get(18).getItem().is(Items.OAK_LOG), "row 3 is logs");
		});
		context.takeScreenshot("move-01-rows");
		context.runOnClient(mc -> InventoryTools.sort(mc, screen().getMenu(), chest(), InventoryTools.Shape.COLUMNS));
		inSync("sorting in columns");
		context.runOnClient(mc -> {
			List<Slot> c = chest();
			check(c.get(0).getItem().is(Items.STONE) && c.get(9).getItem().is(Items.STONE) && !c.get(18).hasItem(), "column 1 is stone");
			check(c.get(1).getItem().is(Items.DIRT) && c.get(10).getItem().is(Items.DIRT) && c.get(19).getItem().is(Items.DIRT), "column 2 is dirt");
			check(c.get(2).getItem().is(Items.OAK_LOG), "column 3 is logs");
		});
		context.takeScreenshot("move-02-columns");
		close();

		// A bundle must not swallow the item it trades places with.
		openChest(block, String.join(",", item(0, "bundle", 1), item(1, "stone", 5), item(2, "dirt", 5)));
		context.runOnClient(mc -> InventoryTools.sort(mc, screen().getMenu(), chest()));
		inSync("sorting with a bundle");
		context.runOnClient(mc -> check(count(chest(), Items.STONE) == 5 && count(chest(), Items.DIRT) == 5 && count(chest(), Items.BUNDLE) == 1,
				"sorting puts nothing in a bundle"));
		close();
	}

	private void moving(BlockPos block) {
		command("clear @p", "item replace entity @p hotbar.0 with stone 7", "item replace entity @p inventory.0 with stone 30",
				"item replace entity @p inventory.1 with dirt 12", "item replace entity @p inventory.2 with stone 9");
		openChest(block, item(5, "stone", 1));
		context.runOnClient(mc -> {
			check(SlotLocks.toggle(mine(11)), "slot 11 can be locked"); // the 9 stone
			check(!SlotLocks.toggle(chest().getFirst()), "chest slots can't be locked");
			InventoryTools.moveAll(screen(), false, false);
		});
		inSync("moving matching items in");
		context.runOnClient(mc -> {
			check(count(chest(), Items.STONE) == 31 && count(chest(), Items.DIRT) == 0, "only the matching stone went in");
			check(mine(11).getItem().getCount() == 9, "the locked stack stayed");
			check(mine(0).getItem().getCount() == 7, "the hotbar stayed");
			InventoryTools.click(mc, screen().getMenu(), mine(11), 0, ContainerInput.QUICK_MOVE);
			check(mine(11).getItem().getCount() == 9, "shift-click does nothing on a locked slot");
		});
		context.takeScreenshot("move-03-chest-buttons-and-lock");
		context.runOnClient(mc -> InventoryTools.moveAll(screen(), false, true));
		inSync("moving everything in");
		context.runOnClient(mc -> {
			check(count(chest(), Items.DIRT) == 12, "everything went in");
			InventoryTools.moveAll(screen(), true, true);
		});
		inSync("moving everything out");
		context.runOnClient(mc -> {
			check(chest().stream().noneMatch(Slot::hasItem), "the chest is empty");
			check(mc.player.getInventory().countItem(Items.STONE) == 47, "all the stone is back");
			InventoryTools.throwMatching(screen(), mine(0));
		});
		inSync("throwing all stone");
		context.runOnClient(mc -> {
			check(mc.player.getInventory().countItem(Items.STONE) == 9, "all stone was thrown except the locked stack");
			InventoryTools.sort(mc, screen().getMenu(), InventoryTools.playerSlots(screen().getMenu(), false));
			check(mine(11).getItem().is(Items.STONE), "sorting leaves the locked slot alone");
			SlotLocks.toggle(mine(11));
			check(!SlotLocks.anyLocked(), "unlocked again");
		});
		close();
		command("kill @e[type=item]");
	}

	private void scroller(BlockPos block) {
		command("clear @p", "item replace entity @p inventory.0 with stone 10", "item replace entity @p inventory.1 with stone 20",
				"item replace entity @p inventory.2 with dirt 8");
		openChest(block, "");
		context.runOnClient(mc -> {
			double[] p = at(mine(9));
			check(ItemMover.scroll(screen(), p[0], p[1], -1, true, false), "Shift + wheel is handled");
			check(count(chest(), Items.STONE) == 20 && mine(9).getItem().getCount() == 10, "Shift + wheel moved one stack, the one under the mouse last");
			ItemMover.scroll(screen(), p[0], p[1], 1, false, true);
			check(count(chest(), Items.STONE) == 0, "Ctrl + wheel up brought all stone back");
			ItemMover.scroll(screen(), p[0], p[1], -1, false, true);
			check(count(chest(), Items.STONE) == 30 && count(chest(), Items.DIRT) == 0, "Ctrl + wheel down moved all stone");
			double[] c = at(chest().getFirst());
			for (Slot s : chest()) if (s.getItem().is(Items.STONE)) c = at(s);
			check(ItemMover.click(screen(), c[0], c[1], 0, false, false, true) && ItemMover.onRelease(), "Alt + click is handled, with its release");
			check(count(chest(), Items.STONE) == 0, "Alt + click moved all stone back");
			for (int i = 9; i < 12; i++) if (mine(i).getItem().is(Items.DIRT)) p = at(mine(i));
			ItemMover.click(screen(), p[0], p[1], 0, true, false, true);
			ItemMover.onRelease();
			check(count(chest(), Items.STONE) == 30 && count(chest(), Items.DIRT) == 8, "Alt + Shift + click moved everything");
		});
		inSync("moving with wheel and clicks");
		context.runOnClient(mc -> {
			// Shift + right-drag over every stack in the chest: one item stays in each.
			List<Slot> full = chest().stream().filter(Slot::hasItem).toList();
			int stacks = full.size(), items = count(chest(), Items.STONE) + count(chest(), Items.DIRT);
			double[] p = at(full.getFirst());
			ItemMover.click(screen(), p[0], p[1], 1, true, false, false);
			for (Slot s : full) ItemMover.onDrag(screen(), at(s)[0], at(s)[1]);
			ItemMover.onRelease();
			check(items == 38 && full.stream().allMatch(s -> s.getItem().getCount() == 1), "Shift + right-drag left one item in each of " + stacks + " slots");
			// Ctrl + drag: that one item goes too.
			ItemMover.click(screen(), p[0], p[1], 0, false, true, false);
			for (Slot s : full) ItemMover.onDrag(screen(), at(s)[0], at(s)[1]);
			ItemMover.onRelease();
			check(chest().stream().noneMatch(Slot::hasItem), "Ctrl + drag moved one item from each slot");
			// Holding stone, Shift + click on an empty chest slot brings all stone.
			Slot stone = screen().getMenu().slots.stream().filter(s -> s.getItem().is(Items.STONE)).findFirst().orElseThrow();
			ContainerCompat.click(screen(), stone, 0, ContainerInput.PICKUP);
			p = at(chest().get(4));
			ItemMover.click(screen(), p[0], p[1], 0, true, false, false);
			ItemMover.onRelease();
			check(count(chest(), Items.STONE) == 30, "Shift + click on an empty slot brought all stone there");
			check(screen().getMenu().getCarried().isEmpty(), "nothing left on the mouse");
			// Holding stone, Shift + click outside throws all of it from the inventory, the chest keeps its own.
			Slot dirt = screen().getMenu().slots.stream().filter(s -> s.getItem().is(Items.DIRT)).findFirst().orElseThrow();
			ContainerCompat.click(screen(), dirt, 0, ContainerInput.PICKUP);
			ItemMover.click(screen(), 1, 1, 0, true, false, false);
			ItemMover.onRelease();
			check(mc.player.getInventory().countItem(Items.DIRT) == 0 && screen().getMenu().getCarried().isEmpty(), "Shift + click outside threw all dirt");
		});
		inSync("dragging");
		close();
		command("kill @e[type=item]");
	}

	private void gearSets() {
		command("clear @p", "item replace entity @p hotbar.0 with diamond_sword");
		context.runOnClient(InventoryTools::saveLayout);
		command("clear @p", "item replace entity @p hotbar.0 with diamond_pickaxe", "item replace entity @p inventory.5 with diamond_sword");
		context.runOnClient(mc -> {
			InventoryTools.selectGearSet(2);
			check(!InventoryTools.hasLayout(), "gear set 2 starts empty");
			InventoryTools.saveLayout(mc);
			InventoryTools.nextGearSet(mc);
			check(MobCounterConfig.get().gearSet == 1 && mc.player.getInventory().getItem(0).is(Items.DIAMOND_SWORD), "next gear set: the sword");
			InventoryTools.nextGearSet(mc);
			check(MobCounterConfig.get().gearSet == 2 && mc.player.getInventory().getItem(0).is(Items.DIAMOND_PICKAXE), "and the pickaxe again");
			InventoryTools.selectGearSet(1);
		});
		inSync("switching gear sets");
		context.runOnClient(mc -> GameCompat.setScreen(new InventoryScreen(mc.player)));
		context.waitTicks(3);
		context.takeScreenshot("move-04-inventory-buttons");
		context.runOnClient(mc -> SlotLocks.togglePicking());
		context.waitTicks(2);
		context.takeScreenshot("move-05-locking");
		close();
		check(context.computeOnClient(mc -> !SlotLocks.picking()), "closing the inventory ends locking");
	}

	private void refill(BlockPos me) {
		context.runOnClient(mc -> {
			MobCounterConfig.get().autoRefill = true;
			mc.player.getInventory().setSelectedSlot(0);
		});
		command("clear @p", "item replace entity @p hotbar.0 with stone 1", "item replace entity @p inventory.3 with stone 40",
				"item replace entity @p inventory.4 with dirt 5");
		BlockPos ground = me.offset(2, -1, 0);
		command("setblock " + ground.getX() + " " + ground.getY() + " " + ground.getZ() + " dirt",
				"setblock " + ground.getX() + " " + (ground.getY() + 1) + " " + ground.getZ() + " air");
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false)));
		context.waitTicks(5);
		context.runOnClient(mc -> check(mc.player.getInventory().getItem(0).is(Items.STONE)
				&& mc.player.getInventory().getItem(0).getCount() == 40, "the last stone was placed and the next stack is in your hand"));
		inSync("auto refill");
		// A worn tool is swapped for a similar one before it breaks.
		context.runOnClient(mc -> MobCounterConfig.get().refillToolUses = 10);
		command("clear @p", "item replace entity @p inventory.3 with iron_pickaxe", "item replace entity @p hotbar.0 with diamond_pickaxe[damage=1555]");
		context.runOnClient(mc -> {
			check(mc.player.getInventory().getItem(0).is(Items.IRON_PICKAXE), "the worn pickaxe was swapped");
			check(mc.player.getInventory().countItem(Items.DIAMOND_PICKAXE) == 1, "and kept");
			MobCounterConfig.get().autoRefill = false;
		});
		// The drop key does nothing in a locked slot, and drops as usual in any other.
		command("clear @p", "item replace entity @p hotbar.0 with stone 5");
		context.runOnClient(mc -> MobCounterConfig.get().lockedSlots.add(0));
		context.getInput().pressKey(o -> o.keyDrop);
		context.waitTicks(3);
		context.runOnClient(mc -> {
			check(mc.player.getInventory().getItem(0).getCount() == 5, "the drop key does nothing in a locked slot");
			MobCounterConfig.get().lockedSlots.clear();
		});
		context.getInput().pressKey(o -> o.keyDrop);
		context.waitTicks(3);
		context.runOnClient(mc -> check(mc.player.getInventory().getItem(0).getCount() == 4, "and drops one when it isn't locked"));
		command("kill @e[type=item]");
		// "Keep locked slots empty": a pickup into a slot locked while empty moves on.
		command("clear @p");
		context.runOnClient(mc -> {
			MobCounterConfig.get().lockKeepEmpty = true;
			MobCounterConfig.get().lockedSlots.add(0);
		});
		context.waitTicks(3);
		command("give @p stone 3");
		context.waitTicks(5);
		context.runOnClient(mc -> {
			Inventory inv = mc.player.getInventory();
			check(inv.getItem(0).isEmpty() && inv.countItem(Items.STONE) == 3, "the empty locked slot stayed empty");
			MobCounterConfig.get().lockKeepEmpty = false;
			MobCounterConfig.get().lockedSlots.clear();
		});
	}

	private void crafting(BlockPos block) {
		command("clear @p", "item replace entity @p inventory.0 with oak_planks 64", "item replace entity @p inventory.1 with oak_planks 16",
				"setblock " + block.getX() + " " + block.getY() + " " + block.getZ() + " crafting_table");
		open(block);
		// Two planks by hand: sticks.
		context.runOnClient(mc -> {
			var menu = screen().getMenu();
			check(menu instanceof CraftingMenu, "crafting table open");
			InventoryTools.click(mc, menu, mine(10), 0, ContainerInput.PICKUP);
			InventoryTools.click(mc, menu, menu.getSlot(1), 1, ContainerInput.PICKUP);
			InventoryTools.click(mc, menu, menu.getSlot(4), 1, ContainerInput.PICKUP);
			InventoryTools.click(mc, menu, mine(10), 0, ContainerInput.PICKUP);
		});
		context.waitTicks(10);
		context.runOnClient(mc -> {
			check(screen().getMenu().getSlot(0).getItem().is(Items.STICK), "the grid makes sticks");
			CraftHelper.click(mc, screen().getMenu(), 0, 0, false, false, false);
			check(MobCounterConfig.get().craftRecipes.getFirst().getFirst().equals("minecraft:stick"), "recipe saved");
			MobCounterConfig.get().craftContinuous = true;
			InventoryTools.click(mc, screen().getMenu(), screen().getMenu().getSlot(0), 0, ContainerInput.QUICK_MOVE);
		});
		context.waitTicks(20);
		context.takeScreenshot("move-06-crafting");
		context.runOnClient(mc -> {
			check(mc.player.getInventory().countItem(Items.STICK) == 4, "4 sticks crafted");
			check(screen().getMenu().getSlot(1).getItem().is(Items.OAK_PLANKS) && screen().getMenu().getSlot(4).getItem().is(Items.OAK_PLANKS),
					"continuous crafting filled the grid again");
			MobCounterConfig.get().craftContinuous = false;
		});
		inSync("continuous crafting");
		// Craft as many as possible from the saved recipe: 80 planks make 160 sticks in all.
		context.runOnClient(mc -> CraftHelper.click(mc, screen().getMenu(), 0, 0, false, true, false));
		context.waitFor(mc -> !CraftHelper.working(), 600);
		inSync("crafting everything");
		context.runOnClient(mc -> {
			int sticks = mc.player.getInventory().countItem(Items.STICK);
			check(sticks == 160, "all planks became sticks (" + sticks + ")");
			CraftHelper.click(mc, screen().getMenu(), 0, 1, false, false, false);
			check(MobCounterConfig.get().craftRecipes.getFirst().isEmpty(), "right-click removes a recipe");
		});
		close();
	}

	private void trading() {
		command("clear @p", "item replace entity @p inventory.0 with wheat 64", "item replace entity @p inventory.1 with wheat 64",
				"execute as @p at @p run tp @s ~ ~ ~ 180 0",
				"execute as @p at @p run summon villager ^ ^ ^2 {NoAI:1b,Silent:1b,VillagerData:{profession:\"minecraft:farmer\",level:1,type:\"minecraft:plains\"},"
						+ "Offers:{Recipes:[{buy:{id:\"minecraft:wheat\",count:20},sell:{id:\"minecraft:emerald\",count:1},maxUses:16,uses:0,rewardExp:0b}]}}");
		command("execute as @p at @p run tp @s ~ ~ ~ facing entity @e[type=villager,limit=1,sort=nearest] feet");
		context.waitTicks(5);
		context.getInput().holdKeyFor(o -> o.keyUse, 2);
		context.waitFor(mc -> mc.player.containerMenu instanceof MerchantMenu m && !m.getOffers().isEmpty(), 100);
		context.waitTicks(5);
		context.runOnClient(mc -> {
			MerchantMenu menu = (MerchantMenu) mc.player.containerMenu;
			menu.setSelectionHint(0); // what a click on the first trade does first
			check(TradeHelper.selected() != null, "the clicked trade is noticed");
			TradeHelper.toggleFavourite();
			check(TradeHelper.selectedIsFavourite() && TradeHelper.hasFavourites(), "marked as a favourite");
		});
		context.waitTicks(2);
		context.takeScreenshot("move-07-trading");
		context.runOnClient(mc -> TradeHelper.tradeFavourites());
		context.waitTicks(40);
		inSync("trading");
		int emeralds = context.computeOnClient(mc -> mc.player.getInventory().countItem(Items.EMERALD));
		check(emeralds == 6, "128 wheat became 6 emeralds (" + emeralds + ")");
		close();
		command("kill @e[type=villager]", "clear @p");
	}
}
