package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Auto brew, checked on the server's side: what arrives in the stand and what is left in the hand. Results are logged
 * as "BREW:". Run alone with -Ptests=brew.
 */
@SuppressWarnings("UnstableApiUsage")
public class AutoBrewGameTest implements FabricClientGameTest {
	private static final String WATER = "minecraft:potion[potion_contents={potion:\"minecraft:water\"}]";

	private ClientGameTestContext context;
	private TestSingleplayerContext sp;
	private BlockPos pos;

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
		MobCounterClient.LOGGER.info("BREW: ok - {}", message);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!TestFilter.runs("brew")) return;
		this.context = context;
		context.runOnClient(mc -> {
			try {
				Files.deleteIfExists(MobCounterConfig.file());
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			MobCounterConfig.load();
			check(!MobCounterConfig.get().autoBrew, "off by default");
		});
		try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
			sp = world;
			TestWorld.waitForChunks(sp);
			sp.getServer().runCommand("gamerule spawn_mobs false");
			sp.getServer().runCommand("gamemode survival @p");
			context.waitTicks(10);
			pos = context.computeOnClient(mc -> mc.player.blockPosition()).offset(0, 0, 2);

			// Off: the stand opens as always.
			newStand();
			hold("minecraft:nether_wart 5");
			use();
			check(open() && hand() == 5, "off: the stand stays open and nothing moves");
			closeScreen();

			context.runOnClient(mc -> MobCounterConfig.get().autoBrew = true);
			use();
			check(!open(), "nether wart: the stand closed");
			check(in(3, Items.NETHER_WART, 1) && hand() == 4, "nether wart: exactly one went in as the ingredient");

			// No room: opens normally, and stays quiet even when room appears later.
			use();
			check(open() && hand() == 4 && in(3, Items.NETHER_WART, 1), "ingredient slot taken: the stand stays open");
			sp.getServer().runOnServer(s -> stand(s).setItem(3, ItemStack.EMPTY));
			context.waitTicks(10);
			check(open() && hand() == 4, "room appears later: nothing is put in behind the player's back");
			closeScreen();

			// Bottles go in the three bottle slots, one each time.
			for (int i = 0; i < 3; i++) {
				hold(WATER);
				use();
				check(!open() && in(i, Items.POTION, 1) && hand() == 0, "water bottle " + (i + 1) + " went in");
			}
			hold(WATER);
			use();
			check(open() && hand() == 1, "a fourth bottle doesn't fit: the stand stays open");
			closeScreen();

			// Blaze powder: fuel when there is none, then ingredient.
			newStand();
			hold("minecraft:blaze_powder 5");
			use();
			check(!open() && hand() == 4 && in(3, Items.AIR, 0), "blaze powder goes in as fuel when the stand has none");
			use();
			check(!open() && hand() == 3 && in(3, Items.BLAZE_POWDER, 1), "with fuel, blaze powder goes in as the ingredient");

			// Things that never fit, and an empty hand.
			newStand();
			hold("minecraft:stone_sword");
			use();
			check(open() && hand() == 1, "sword: the stand stays open");
			closeScreen();
			hold("minecraft:air");
			use();
			check(open(), "empty hand: the stand stays open");
			closeScreen();

			// An mcMMO ingredient on a server without mcMMO.
			hold("minecraft:carrot 5");
			use();
			check(open() && hand() == 5 && clientHand() == 5 && in(3, Items.AIR, 0), "carrot without mcMMO: the stand stays open");
			context.waitTicks(45);
			check(open(), "carrot without mcMMO: still open after waiting for an answer");
			closeScreen();

			// The same on a server that takes it.
			Container mcmmo = openMcmmoStand();
			check(!open(), "carrot with mcMMO: the stand closed");
			check(sp.getServer().computeOnServer(s -> mcmmo.getItem(3).is(Items.CARROT) && mcmmo.getItem(3).getCount() == 1),
					"carrot with mcMMO: exactly one went in");
			check(hand() == 4 && clientHand() == 4, "carrot with mcMMO: 4 left, on the server and on screen");

			context.runOnClient(mc -> MobCounterConfig.get().autoBrewMcmmo = false);
			openMcmmoStand();
			check(open() && hand() == 4, "mcMMO ingredients switched off: the stand stays open");
			closeScreen();
			context.runOnClient(mc -> MobCounterConfig.load());

			context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.UTILITIES, "auto brew"));
			context.waitTicks(3);
			context.takeScreenshot("brew-01-settings");
			context.setScreen(() -> null);
			TestWorld.beforeClosing(context);
		}
	}

	private void newStand() {
		String at = pos.getX() + " " + pos.getY() + " " + pos.getZ();
		sp.getServer().runCommand("setblock " + at + " air");
		sp.getServer().runCommand("setblock " + at + " brewing_stand");
		context.waitTicks(5);
	}

	private void hold(String item) {
		sp.getServer().runCommand("item replace entity @p weapon.mainhand with " + item);
		context.waitTicks(5);
	}

	/** Right-clicks the stand and gives everything time to happen. */
	private void use() {
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
		context.waitTicks(15);
	}

	/**
	 * Opens a stand whose ingredient slot takes anything, but only on the server: with mcMMO it is the same, the
	 * client doesn't know that the slot takes a carrot.
	 */
	private Container openMcmmoStand() {
		AtomicReference<Container> items = new AtomicReference<>();
		sp.getServer().runOnServer(s -> s.getPlayerList().getPlayers().getFirst().openMenu(new SimpleMenuProvider((id, inv, player) -> {
			// With its own empty container, and as many data values as this game version wants.
			BrewingStandMenu menu = new BrewingStandMenu(id, inv);
			items.set(menu.getSlot(3).container);
			// A hopper's slots take everything.
			Slot any = new HopperMenu(id, inv, items.get()).slots.get(3);
			any.index = 3;
			menu.slots.set(3, any);
			return menu;
		}, Component.literal("Brewing Stand"))));
		context.waitTicks(15);
		return items.get();
	}

	private void closeScreen() {
		context.getInput().pressKey(InputConstants.getKey("key.keyboard.escape"));
		context.waitFor(mc -> GameCompat.screen() == null, 100);
		context.waitTicks(5);
	}

	private boolean open() {
		return context.computeOnClient(mc -> GameCompat.screen() instanceof BrewingStandScreen);
	}

	private BrewingStandBlockEntity stand(net.minecraft.server.MinecraftServer server) {
		return (BrewingStandBlockEntity) server.overworld().getBlockEntity(pos);
	}

	private boolean in(int slot, Item item, int count) {
		return sp.getServer().computeOnServer(s -> {
			ItemStack stack = stand(s).getItem(slot);
			return stack.getCount() == count && (count == 0 || stack.is(item));
		});
	}

	/** How many items are in the hand: what the server says, and what the client shows. */
	private int hand() {
		return sp.getServer().computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getMainHandItem().getCount());
	}

	private int clientHand() {
		return context.computeOnClient(mc -> mc.player.getMainHandItem().getCount());
	}
}
