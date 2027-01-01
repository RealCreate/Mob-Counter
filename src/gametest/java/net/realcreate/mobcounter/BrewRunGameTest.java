package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCursorItemPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A whole brewing run in a small brewing room: walls and a step to walk around, and a machine that empties the stands
 * when the lever goes on and puts water bottles in when it goes off. Results are logged as "BREWRUN:". Run alone with
 * -Ptests=brewrun.
 */
@SuppressWarnings("UnstableApiUsage")
public class BrewRunGameTest implements FabricClientGameTest {
	private ClientGameTestContext context;
	private TestSingleplayerContext sp;
	private BlockPos origin, lever;
	private final List<BlockPos> stands = new ArrayList<>();
	/** What dropped out of the stands. Only used on the server thread, or while it waits. */
	private static final List<ItemStack> dropped = new ArrayList<>();
	private static volatile boolean machine;
	private static volatile boolean mcmmo;
	private final Map<BlockPos, Integer> brewTime = new HashMap<>();
	private boolean leverWas;
	private int machineTicks;

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
		MobCounterClient.LOGGER.info("BREWRUN: ok - {}", message);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!TestFilter.runs("brewrun")) return;
		this.context = context;
		context.runOnClient(mc -> {
			try {
				Files.deleteIfExists(MobCounterConfig.file());
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			MobCounterConfig.load();
		});
		ServerTickEvents.END_SERVER_TICK.register(this::machine);
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> openMcmmo(player, level, hit.getBlockPos()));
		try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
			sp = world;
			TestWorld.waitForChunks(sp);
			run("gamerule spawn_mobs false");
			run("gamemode survival @p");
			run("gamerule send_command_feedback false");
			context.waitTicks(10);
			origin = context.computeOnClient(mc -> mc.player.blockPosition());
			build();
			machine = true;

			// Nothing chosen yet.
			context.runOnClient(mc -> check(!BrewRun.start(mc) && !BrewRun.running(), "without a lever and stands it doesn't start"));
			choose();
			makeOwnPotion();
			wholeRun();
			stopping();
			mcmmo();
			missing();
		} finally {
			machine = false;
			context.runOnClient(mc -> {
				BrewRun.stop(mc);
				MobCounterConfig.get().brewSetups.clear();
				MobCounterConfig.get().brewPotions.clear();
				MobCounterConfig.save();
			});
		}
	}

	private void run(String command) {
		sp.getServer().runCommand(command);
	}

	private void set(BlockPos p, String block) {
		run("setblock " + p.getX() + " " + p.getY() + " " + p.getZ() + " " + block);
	}

	/** Two stands on one side of a wall, two behind it, one of them up a step; the lever at the far end. */
	private void build() {
		BlockPos o = origin;
		run("fill " + (o.getX() - 8) + " " + o.getY() + " " + (o.getZ() - 4) + " " + (o.getX() + 8) + " " + (o.getY() + 5) + " " + (o.getZ() + 16) + " air");
		run("fill " + (o.getX() - 8) + " " + (o.getY() - 1) + " " + (o.getZ() - 4) + " " + (o.getX() + 8) + " " + (o.getY() - 1) + " " + (o.getZ() + 16) + " stone_bricks");
		run("fill " + (o.getX() - 8) + " " + o.getY() + " " + (o.getZ() + 5) + " " + (o.getX() + 4) + " " + (o.getY() + 3) + " " + (o.getZ() + 5) + " bricks");
		run("fill " + (o.getX() - 6) + " " + o.getY() + " " + (o.getZ() + 9) + " " + (o.getX() - 2) + " " + o.getY() + " " + (o.getZ() + 14) + " stone");
		stands.add(o.offset(-5, 0, 3));
		stands.add(o.offset(3, 0, 3));
		stands.add(o.offset(2, 0, 8));
		stands.add(o.offset(-6, 1, 13));
		for (BlockPos s : stands) set(s, "brewing_stand");
		lever = o.offset(7, 1, 12);
		set(lever.east(), "stone");
		set(lever, "lever[face=wall,facing=west,powered=true]");
		leverWas = true;
		context.waitTicks(10);
	}

	/** Every second tick after the lever changed one stand is emptied or filled. */
	private void machine(MinecraftServer server) {
		if (!machine) return;
		if (mcmmo) brewMcmmo(server);
		var level = server.overworld();
		boolean on = level.getBlockState(lever).getValueOrElse(LeverBlock.POWERED, false);
		if (on != leverWas) {
			leverWas = on;
			machineTicks = 0;
		}
		machineTicks++;
		int i = machineTicks / 5 - 1;
		if (machineTicks % 5 != 0 || i >= stands.size() || !(level.getBlockEntity(stands.get(i)) instanceof BrewingStandBlockEntity stand)) return;
		if (!on && machineTicks == 5 && stand.getItem(0).isEmpty()) MobCounterClient.LOGGER.info("BREWRUN: new bottles");
		for (int b = 0; b < 3; b++) {
			if (on && !stand.getItem(b).isEmpty()) {
				dropped.add(stand.getItem(b));
				stand.setItem(b, ItemStack.EMPTY);
			} else if (!on && stand.getItem(b).isEmpty()) {
				stand.setItem(b, PotionContents.createItemStack(Items.POTION, Potions.WATER));
			}
		}
	}

	private void click(BlockPos pos) {
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
		context.waitTicks(10);
	}

	private void choose() {
		context.runOnClient(BrewRun::startPicking);
		for (BlockPos s : stands) click(s);
		click(stands.get(0));
		click(stands.get(0));
		click(lever);
		run("tp @p " + (origin.getX() + 7) + " " + (origin.getY() + 5) + " " + (origin.getZ() - 3) + " 35 28");
		run("effect give @p slow_falling 4 0 true");
		context.runOnClient(mc -> GameCompat.setScreen(null));
		context.waitTicks(3);
		context.takeScreenshot("brewrun-01-choosing");
		run("tp @p " + (origin.getX() + 0.5) + " " + origin.getY() + " " + (origin.getZ() + 0.5) + " 0 0");
		context.waitTicks(3);
		var chosen = context.computeOnClient(mc -> BrewRun.setup(mc));
		check(chosen.lever == lever.asLong() && chosen.stands.size() == 4, "the lever and 4 stands are chosen by right-clicking them");
		check(chosen.stands.getLast() == stands.get(0).asLong(), "a stand clicked again goes out of the list, and comes back at the end");
		check(context.computeOnClient(mc -> GameCompat.screen() == null) && leverWas, "choosing didn't open a stand or flick the lever");
		context.setScreen(() -> new BrewScreen(null));
		context.waitTicks(3);
		check(!context.computeOnClient(mc -> BrewRun.picking()), "opening a screen ends choosing");
		context.takeScreenshot("brewrun-02-screen");
		context.setScreen(() -> null);
	}

	private void makeOwnPotion() {
		run("clear @p");
		run("item replace entity @p container.20 with nether_wart 9");
		run("item replace entity @p container.3 with sugar 12");
		run("item replace entity @p container.30 with blaze_powder 6");
		context.waitTicks(5);
		context.setScreen(() -> new BrewPotionScreen(new BrewScreen(null), null, List.of()));
		context.waitTicks(3);
		context.getInput().typeChars("Speedy");
		for (Item item : List.of(Items.NETHER_WART, Items.SUGAR)) {
			double[] at = context.computeOnClient(mc -> {
				double[] c = ((BrewPotionScreen) GameCompat.screen()).centerOf(item);
				double scale = mc.getWindow().getGuiScale();
				return new double[]{c[0] * scale, c[1] * scale};
			});
			context.getInput().setCursorPos(at[0], at[1]);
			context.waitTicks(1);
			context.getInput().pressMouse(InputConstants.getKey("key.mouse.left").getValue());
			context.waitTicks(1);
		}
		context.takeScreenshot("brewrun-03-new-potion");
		context.clickScreenButton("mobcounter.brew.save");
		context.waitTicks(3);
		context.takeScreenshot("brewrun-04-own-potion");
		context.runOnClient(mc -> {
			var cfg = MobCounterConfig.get();
			check(cfg.brewPotions.size() == 1 && cfg.brewPotions.getFirst().steps.equals(List.of("minecraft:nether_wart", "minecraft:sugar")),
					"+ New potion: made step by step, in the order clicked");
			check(cfg.brewSelected.equals("own:Speedy"), "the new potion is chosen");
			MobCounterConfig.load();
			check(BrewPotions.selected() != null && BrewPotions.selected().steps().equals(List.of(Items.NETHER_WART, Items.SUGAR))
					&& BrewRun.setup(mc).stands.size() == 4, "the potion and the stands are still there after loading the config again");
			var keys = BrewPotions.all().stream().map(BrewPotions.Potion::key).toList();
			check(keys.size() >= 20 && keys.contains("invisibility"), "the game's own potions are in the list too");
		});
		context.setScreen(() -> null);
		context.waitTicks(5);
	}

	/** Lets it work until it stops, and returns the longest way moved in one tick. */
	private double work(int maxTicks) {
		double most = 0;
		Vec3 before = context.computeOnClient(mc -> mc.player.position());
		int shots = 0, tick = context.computeOnClient(mc -> mc.player.tickCount);
		for (int i = 0; i < maxTicks; i++) {
			if (!context.computeOnClient(mc -> BrewRun.running())) return most;
			context.waitTick();
			Vec3 now = context.computeOnClient(mc -> mc.player.position());
			int nowTick = context.computeOnClient(mc -> mc.player.tickCount);
			double moved = now.distanceTo(before) / Math.max(1, nowTick - tick); // the game can run a few ticks at once
			tick = nowTick;
			if (moved > 0.4 && moved > most) MobCounterClient.LOGGER.info("BREWRUN: moved {} at {} to {}", moved, before, where());
			most = Math.max(most, moved);
			before = now;
			if (moved > 0.15 && shots < 2 && i > 60) context.takeScreenshot("brewrun-05-walking-" + ++shots);
		}
		throw new AssertionError("still running after " + maxTicks + " ticks: " + where());
	}

	private String where() {
		return context.computeOnClient(mc -> mc.player.position() + " screen " + GameCompat.screen() + " " + BrewRun.debug());
	}

	private void start() {
		context.runOnClient(mc -> check(BrewRun.start(mc), "started"));
	}

	private void wholeRun() {
		// Empty stands and the lever the wrong way round for getting bottles... or not: it has to find out.
		context.runOnClient(mc -> MobCounterConfig.get().autoBrew = true); // must not put in a second one
		start();
		double most = work(6000);
		check(most < 0.8, "walked, didn't jump from place to place (most in one tick: " + most + ")");
		sp.getServer().runOnServer(s -> {
			// 9 nether wart is enough for 2 rounds of 4 stands.
			check(dropped.size() == 24, "2 rounds of 4 stands: 24 potions dropped (" + dropped.size() + ")");
			check(dropped.stream().allMatch(p -> p.get(DataComponents.POTION_CONTENTS).is(Potions.SWIFTNESS)), "all of them are Swiftness");
			Inventory inv = s.getPlayerList().getPlayers().getFirst().getInventory();
			check(inv.countItem(Items.NETHER_WART) == 1 && inv.countItem(Items.SUGAR) == 4, "exactly one ingredient per stand and step was used");
			check(inv.countItem(Items.BLAZE_POWDER) == 2, "each stand without fuel got one blaze powder");
			check(inv.countItem(Items.POTION) == 0, "no potions in the inventory");
			for (BlockPos p : stands) {
				check(((BrewingStandBlockEntity) s.overworld().getBlockEntity(p)).getItem(0).get(DataComponents.POTION_CONTENTS).is(Potions.WATER),
						"new water bottles are ready in the stands");
			}
			dropped.clear();
		});
		check(context.computeOnClient(mc -> GameCompat.screen() == null && !(mc.player.input.getClass().getName().contains("BrewRun"))),
				"the keyboard has the player back");
	}

	private void stopping() {
		run("clear @p nether_wart");
		run("give @p nether_wart 4");
		context.runOnClient(mc -> MobCounterConfig.get().brewRounds = 1);
		context.waitTicks(5);
		start();
		// On the way from the first stand to the second.
		context.waitFor(mc -> GameCompat.screen() instanceof BrewingStandScreen, 600);
		context.waitFor(mc -> GameCompat.screen() == null, 200);
		context.getInput().holdKey(InputConstants.getKey("key.keyboard.s"));
		context.waitTicks(3);
		context.getInput().releaseKey(InputConstants.getKey("key.keyboard.s"));
		check(!context.computeOnClient(mc -> BrewRun.running()), "a walk key stops it");

		start();
		// Close a stand with Esc while it waits for the brew before.
		context.waitFor(mc -> GameCompat.screen() instanceof BrewingStandScreen && BrewRun.debug().contains("step 1"), 1500);
		context.waitTicks(3);
		context.getInput().pressKey(InputConstants.getKey("key.keyboard.escape"));
		context.waitTicks(3);
		check(!context.computeOnClient(mc -> BrewRun.running()), "Esc at a stand stops it");

		// A menu in between: it waits, and goes on after.
		start();
		context.waitTicks(20);
		context.runOnClient(mc -> GameCompat.setScreen(new ConfigScreen(null)));
		context.waitTicks(40);
		check(context.computeOnClient(mc -> BrewRun.running()), "a menu in between only pauses it");
		context.setScreen(() -> null);
		work(4000);
		sp.getServer().runOnServer(s -> {
			check(dropped.size() == 12 && dropped.stream().allMatch(p -> p.get(DataComponents.POTION_CONTENTS).is(Potions.SWIFTNESS)),
					"stopped halfway and started again: the round was finished, all Swiftness (" + dropped.size() + ")");
			check(s.getPlayerList().getPlayers().getFirst().getInventory().countItem(Items.NETHER_WART) == 0, "nothing went in twice");
			dropped.clear();
		});
	}

	/** A potion of your own with ingredients that only the server knows, and one (gunpowder) the game knows too, as with mcMMO. */
	private void mcmmo() {
		run("clear @p");
		run("give @p carrot 9");
		run("give @p quartz 4");
		run("give @p gunpowder 9");
		context.runOnClient(mc -> {
			var p = new MobCounterConfig.BrewPotion();
			p.name = "Haste";
			p.steps = new ArrayList<>(List.of("minecraft:gunpowder", "minecraft:carrot", "minecraft:quartz"));
			MobCounterConfig.get().brewPotions.add(p);
			MobCounterConfig.get().brewSelected = "own:Haste";
		});
		context.waitTicks(5);
		mcmmo = true;
		start();
		work(3000);
		mcmmo = false;
		check(context.computeOnClient(mc -> mc.player.inventoryMenu.getCarried().isEmpty()), "mcMMO: no stack left on the cursor that isn't there");
		sp.getServer().runOnServer(s -> {
			check(dropped.size() == 12 && dropped.stream().allMatch(p -> p.getHoverName().getString().equals("mcMMO minecraft:gunpowder minecraft:carrot minecraft:quartz")),
					"mcMMO: 12 custom potions made, also with ingredients the game doesn't know, in the right order (" + dropped + ")");
			Inventory inv = s.getPlayerList().getPlayers().getFirst().getInventory();
			check(inv.countItem(Items.GUNPOWDER) == 5 && inv.countItem(Items.CARROT) == 5 && inv.countItem(Items.QUARTZ) == 0, "mcMMO: exactly one per stand and step was used");
			dropped.clear();
		});
		// The same without mcMMO: the server doesn't take the carrot.
		run("give @p quartz 4");
		context.runOnClient(mc -> MobCounterConfig.get().brewPotions.getLast().steps.removeFirst());
		context.waitTicks(5);
		start();
		work(400);
		check(sp.getServer().computeOnServer(s -> dropped.isEmpty() && s.getPlayerList().getPlayers().getFirst().getInventory().countItem(Items.CARROT) == 5),
				"an ingredient the server doesn't take: it stops, and nothing is lost");
		context.runOnClient(mc -> MobCounterConfig.get().brewSelected = "own:Speedy");
		run("clear @p");
		context.waitTicks(5);
	}

	/** With "mcMMO" on, stands open with an ingredient slot that takes everything, which the client doesn't know. */
	private InteractionResult openMcmmo(Player player, Level level, BlockPos pos) {
		if (!mcmmo || level.isClientSide() || !(level.getBlockEntity(pos) instanceof BrewingStandBlockEntity stand)) return InteractionResult.PASS;
		player.openMenu(new SimpleMenuProvider((id, inv, p) -> {
			BrewingStandMenu menu = new BrewingStandMenu(id, inv) {
				/** mcMMO puts the ingredient in itself, and then always sends what is left on the cursor, even after you put that back. */
				@Override
				public void clicked(int slot, int button, ContainerInput input, Player who) {
					ItemStack carried = getCarried();
					if (slot != 3 || button != 1 || input != ContainerInput.PICKUP || carried.isEmpty() || getSlot(3).hasItem()) {
						super.clicked(slot, button, input, who);
						return;
					}
					getSlot(3).set(carried.copyWithCount(1));
					setCarried(carried.copyWithCount(carried.getCount() - 1));
					((ServerPlayer) who).connection.send(new ClientboundSetCursorItemPacket(getCarried().copy()));
				}
			};
			var any = new HopperMenu(id, inv, stand).slots;
			for (int i = 0; i < 5; i++) {
				Slot slot = any.get(i);
				slot.index = i;
				menu.slots.set(i, slot);
			}
			menu.setData(1, 20); // fuel
			return menu;
		}, Component.literal("Brewing Stand")));
		return InteractionResult.SUCCESS;
	}

	/** Brews the way mcMMO does: 3 seconds, and the potions get a name of their own. */
	private void brewMcmmo(MinecraftServer server) {
		for (BlockPos p : stands) {
			if (!(server.overworld().getBlockEntity(p) instanceof BrewingStandBlockEntity stand)) continue;
			ItemStack in = stand.getItem(3);
			int time = in.isEmpty() ? 0 : brewTime.merge(p, 1, Integer::sum);
			if (time < 60) continue;
			brewTime.remove(p);
			for (int b = 0; b < 3; b++) {
				ItemStack potion = stand.getItem(b).copy();
				String before = potion.has(DataComponents.CUSTOM_NAME) ? potion.getHoverName().getString() : "mcMMO";
				potion.set(DataComponents.CUSTOM_NAME, Component.literal(before + " " + BrewPotions.id(in.getItem())));
				stand.setItem(b, potion);
			}
			stand.setItem(3, ItemStack.EMPTY);
		}
	}

	private void missing() {
		context.runOnClient(mc -> check(!BrewRun.start(mc) && !BrewRun.running(), "not enough ingredients: it doesn't start"));
		// Walled in: no way to the stands.
		run("give @p nether_wart 8");
		run("give @p sugar 8");
		run("fill " + (origin.getX() - 1) + " " + origin.getY() + " " + (origin.getZ() - 1) + " " + (origin.getX() + 1) + " " + (origin.getY() + 3) + " "
				+ (origin.getZ() + 1) + " glass outline");
		run("tp @p " + (origin.getX() + 0.5) + " " + origin.getY() + " " + (origin.getZ() + 0.5));
		context.waitTicks(20);
		start();
		work(200);
		check(dropped.isEmpty(), "no way to get there: it stops and says so");
	}
}
