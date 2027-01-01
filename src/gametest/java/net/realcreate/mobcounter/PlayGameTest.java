package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCursorItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * Features used the way a player does: with the real keys and mouse, in survival, on a server that answers 100 ms later
 * and has a plugin that puts ingredients in brewing stands by itself (like mcMMO). Screenshots are named "play-*";
 * results are logged as "PLAY:". Run alone with -Ptests=play.
 */
@SuppressWarnings("UnstableApiUsage")
public class PlayGameTest implements FabricClientGameTest {
	private static final int LAG_MS = 100;
	private ClientGameTestContext context;
	private TestSingleplayerContext sp;
	private BlockPos me;
	private static volatile boolean mcmmo;

	private static final List<String> failed = new ArrayList<>();

	/** Goes on after a failure, so one run shows everything that is wrong. */
	private static void check(boolean ok, String message) {
		if (!ok) {
			failed.add(message);
			MobCounterClient.LOGGER.error("PLAY: FAILED - {}", message);
			return;
		}
		MobCounterClient.LOGGER.info("PLAY: ok - {}", message);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!TestFilter.runs("play")) return;
		this.context = context;
		context.runOnClient(mc -> {
			try {
				Files.deleteIfExists(MobCounterConfig.file());
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			MobCounterConfig.load();
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> openMcmmo(player, hit.getBlockPos()));
		try (TestSingleplayerContext world = context.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
			sp = world;
			TestWorld.waitForChunks(sp);
			command("gamerule spawn_mobs false", "gamerule send_command_feedback false", "time set 6000", "gamemode survival @p",
					"execute as @p at @p run tp @s ~ ~ ~ 0 30");
			me = context.computeOnClient(mc -> mc.player.blockPosition());
			addLag();
			toggleKeys();
			inventoryKeys();
			mouse();
			brewingStand();
			lockedSlots();
			refill();
			fishing();
			clicking();
			freecam();
			trading();
			looks();
			if (!failed.isEmpty()) throw new AssertionError(failed.size() + " failed: " + String.join("; ", failed));
		} finally {
			mcmmo = false;
			context.runOnClient(mc -> {
				for (KeyMapping k : MobCounterClient.allKeys()) k.setKey(InputConstants.UNKNOWN);
				KeyMapping.resetMapping();
				mc.options.save();
				MobCounterConfig.get().keyCombos.clear();
				MobCounterConfig.save();
			});
		}
	}

	// ------------------------------------------------------------------ helpers

	private void command(String... commands) {
		for (String c : commands) sp.getServer().runCommand(c);
		context.waitTicks(10);
	}

	/** Everything between the game and the server takes longer from here on, like on a real server. */
	private void addLag() {
		context.runOnClient(mc -> {
			try {
				for (var f : Connection.class.getDeclaredFields()) {
					if (f.getType() != Channel.class) continue;
					f.setAccessible(true);
					((Channel) f.get(mc.getConnection().getConnection())).pipeline().addFirst("lag", new ChannelDuplexHandler() {
						@Override
						public void channelRead(ChannelHandlerContext ctx, Object msg) {
							ctx.executor().schedule(() -> {
								ctx.fireChannelRead(msg);
								ctx.fireChannelReadComplete();
							}, LAG_MS, TimeUnit.MILLISECONDS);
						}

						@Override
						public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
							ctx.executor().schedule(() -> ctx.writeAndFlush(msg, promise), LAG_MS, TimeUnit.MILLISECONDS);
						}
					});
				}
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
		});
	}

	private static InputConstants.Key key(String name) {
		return InputConstants.getKey("key.keyboard." + name);
	}

	private static int button(String name) {
		return InputConstants.getKey("key.mouse." + name).getValue();
	}

	private void bind(KeyMapping mapping, String... keys) {
		context.runOnClient(mc -> {
			List<InputConstants.Key> k = java.util.Arrays.stream(keys).map(InputConstants::getKey).toList();
			if (k.size() == 1) KeyCombos.setSingle(mapping, k.getFirst());
			else KeyCombos.setCombo(mapping, k);
		});
		context.waitTicks(1);
	}

	private void unbind(KeyMapping mapping) {
		context.runOnClient(mc -> KeyCombos.setSingle(mapping, InputConstants.UNKNOWN));
	}

	private static AbstractContainerScreen<?> screen() {
		return (AbstractContainerScreen<?>) GameCompat.screen();
	}

	private static Slot mine(int inventorySlot) {
		for (Slot s : screen().getMenu().slots) {
			if (s.container instanceof Inventory && s.getContainerSlot() == inventorySlot) return s;
		}
		throw new IllegalStateException("no slot " + inventorySlot);
	}

	private static List<Slot> chest() {
		return InventoryTools.containerSlots(screen().getMenu());
	}

	private interface Place {
		double[] get();
	}

	/** Moves the mouse there (a place in GUI pixels). */
	private void point(Place place) {
		double[] at = context.computeOnClient(mc -> {
			double[] p = place.get();
			double scale = mc.getWindow().getGuiScale();
			return new double[]{p[0] * scale, p[1] * scale};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(1);
	}

	private void pointAt(java.util.function.Supplier<Slot> slot) {
		point(() -> MouseTweaks.slotCenter(screen(), slot.get()));
	}

	private int count(Item item) {
		return context.computeOnClient(mc -> mc.player.getInventory().countItem(item));
	}

	private int inChest(Item item) {
		return context.computeOnClient(mc -> chest().stream().map(Slot::getItem).filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum());
	}

	private static String describe(List<Slot> slots, ItemStack carried) {
		StringBuilder b = new StringBuilder();
		for (Slot slot : slots) {
			ItemStack s = slot.getItem();
			b.append(s.isEmpty() ? "-" : s.getItem() + "x" + s.getCount()).append(' ');
		}
		return b + "| mouse " + carried;
	}

	/** Waits for the server's answers, then checks that both show the same in every slot and on the mouse. */
	private void inSync(String after) {
		context.waitTicks(25);
		String client = context.computeOnClient(mc -> describe(mc.player.containerMenu.slots, mc.player.containerMenu.getCarried()));
		String server = sp.getServer().computeOnServer(s -> {
			var menu = player(s).containerMenu;
			return describe(menu.slots, menu.getCarried());
		});
		check(client.equals(server), "client and server agree after " + after + (client.equals(server) ? "" : "\n" + client + "\n" + server));
	}

	private static ServerPlayer player(net.minecraft.server.MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private void open(BlockPos pos) {
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
		context.waitFor(mc -> GameCompat.screen() instanceof AbstractContainerScreen<?>, 200);
		context.waitTicks(10);
	}

	private void close() {
		context.getInput().pressKey(key("escape"));
		context.waitFor(mc -> GameCompat.screen() == null, 100);
		context.waitTicks(10);
	}

	private String at(BlockPos p) {
		return p.getX() + " " + p.getY() + " " + p.getZ();
	}

	private BlockPos newChest(String items) {
		BlockPos pos = me.offset(0, 0, 2);
		command("setblock " + at(pos) + " air", "setblock " + at(pos) + " chest[facing=north]{Items:[" + items + "]}");
		return pos;
	}

	private static String item(int slot, String id, int count) {
		return "{Slot:" + slot + "b,id:\"minecraft:" + id + "\",count:" + count + "}";
	}

	// ------------------------------------------------------------------ keys

	private void toggle(KeyMapping mapping, String what, Predicate<MobCounterConfig> on) {
		bind(mapping, "key.keyboard.j");
		boolean before = context.computeOnClient(mc -> on.test(MobCounterConfig.get()));
		context.getInput().pressKey(key("j"));
		context.waitTicks(2);
		check(context.computeOnClient(mc -> on.test(MobCounterConfig.get())) != before, "key: " + what + " switched");
		context.getInput().pressKey(key("j"));
		context.waitTicks(2);
		check(context.computeOnClient(mc -> on.test(MobCounterConfig.get())) == before, "key: " + what + " switched back");
		unbind(mapping);
	}

	private void opens(KeyMapping mapping, Class<?> screen) {
		bind(mapping, "key.keyboard.j");
		context.getInput().pressKey(key("j"));
		context.waitTicks(2);
		check(context.computeOnClient(mc -> screen.isInstance(GameCompat.screen())), "key: opens " + screen.getSimpleName());
		context.getInput().pressKey(key("escape"));
		context.waitTicks(2);
		check(context.computeOnClient(mc -> GameCompat.screen() == null), "Esc closes it");
		unbind(mapping);
	}

	private void toggleKeys() {
		toggle(MobCounterClient.toggleKey, "mob counter", c -> c.enabled);
		toggle(MobCounterClient.espKey, "ESP", c -> c.espEnabled);
		toggle(MobCounterClient.entitiesKey, "entities", c -> c.renderEntities);
		toggle(MobCounterClient.infoKey, "info panel", c -> c.infoPanel);
		toggle(MobCounterClient.spawnKey, "spawn spots", c -> c.spawnSpots);
		toggle(MobCounterClient.fullbrightKey, "fullbright", c -> c.fullbright);
		toggle(MobCounterClient.xrayKey, "X-ray", c -> c.xray);
		toggle(MobCounterClient.freecamKey, "freecam", c -> Freecam.active());
		toggle(MobCounterClient.autofishKey, "autofish", c -> c.autofish);
		toggle(MobCounterClient.autoclickKey, "autoclicker", c -> AutoClicker.running());
		toggle(MobCounterClient.autobrewKey, "auto brew", c -> c.autoBrew);
		opens(MobCounterClient.settingsKey, ConfigScreen.class);
		opens(MobCounterClient.lagKey, LagFinderScreen.class);
		opens(MobCounterClient.chestKey, ChestSearchScreen.class);
		opens(MobCounterClient.brewScreenKey, BrewScreen.class);

		// Profiles: the key goes to the next one and back.
		context.runOnClient(mc -> {
			MobCounterConfig.saveAsProfile("Farm");
			MobCounterConfig.get().range = 64;
			MobCounterConfig.save();
		});
		bind(MobCounterClient.profileKey, "key.keyboard.j");
		context.getInput().pressKey(key("j"));
		context.waitTicks(2);
		check(context.computeOnClient(mc -> !MobCounterConfig.get().activeProfile.equals("Farm") && MobCounterConfig.get().range == 32), "key: next profile");
		context.getInput().pressKey(key("j"));
		context.waitTicks(2);
		check(context.computeOnClient(mc -> MobCounterConfig.get().activeProfile.equals("Farm") && MobCounterConfig.get().range == 64), "key: and back, with its own settings");
		unbind(MobCounterClient.profileKey);

		// Macros: a command and a chat message in one.
		context.runOnClient(mc -> Macros.setText(2, "/give @s diamond 3 ;; hello ;;/give @s apple 2"));
		bind(Macros.KEYS[2], "key.keyboard.j");
		context.getInput().pressKey(key("j"));
		context.waitTicks(30);
		check(count(Items.DIAMOND) == 3 && count(Items.APPLE) == 2, "key: a macro ran both commands");
		unbind(Macros.KEYS[2]);
		command("clear @p");

		// Typing in chat triggers nothing.
		bind(MobCounterClient.toggleKey, "key.keyboard.j");
		context.runOnClient(mc -> MobCounterConfig.get().enabled = false);
		context.getInput().pressKey(o -> o.keyChat);
		context.waitFor(mc -> GameCompat.screen() instanceof ChatScreen, 40);
		context.getInput().pressKey(key("j"));
		context.getInput().pressKey(key("escape"));
		context.waitTicks(3);
		check(context.computeOnClient(mc -> !MobCounterConfig.get().enabled && GameCompat.screen() == null), "typing in chat doesn't switch the counter");
		unbind(MobCounterClient.toggleKey);
	}

	private void inventoryKeys() {
		String mixed = String.join(",", item(3, "stone", 10), item(8, "dirt", 5), item(14, "stone", 20));
		Predicate<Object> sorted = o -> context.computeOnClient(mc -> chest().get(0).hasItem() && chest().get(1).hasItem() && !chest().get(3).hasItem());

		bind(MobCounterClient.sortKey, "key.keyboard.j");
		open(newChest(mixed));
		pointAt(() -> chest().get(5));
		context.getInput().pressKey(key("j"));
		check(sorted.test(null), "sort key: the chest under the mouse is sorted");
		inSync("the sort key");
		close();

		bind(MobCounterClient.sortKey, "key.keyboard.left.control", "key.keyboard.j");
		open(newChest(mixed));
		pointAt(() -> chest().get(5));
		context.getInput().pressKey(key("j"));
		check(!sorted.test(null), "only one key of the combination does nothing");
		context.getInput().holdKey(key("left.control"));
		context.getInput().pressKey(key("j"));
		context.getInput().releaseKey(key("left.control"));
		check(sorted.test(null), "sort key as Ctrl + J works in a chest");
		inSync("the sort combination");
		close();

		bind(MobCounterClient.sortKey, "key.mouse.middle");
		open(newChest(mixed));
		pointAt(() -> chest().get(5));
		context.getInput().pressMouse(button("middle"));
		check(sorted.test(null), "sort key on the middle mouse button works in a chest");
		inSync("the sort mouse button");
		unbind(MobCounterClient.sortKey);

		bind(MobCounterClient.lockKey, "key.keyboard.j");
		pointAt(() -> mine(20));
		context.getInput().pressKey(key("j"));
		check(context.computeOnClient(mc -> SlotLocks.isLocked(20)), "lock key: the slot under the mouse is locked");
		context.getInput().pressKey(key("j"));
		check(context.computeOnClient(mc -> !SlotLocks.isLocked(20)), "and unlocked again");
		unbind(MobCounterClient.lockKey);

		bind(MobCounterClient.moveAllKey, "key.keyboard.j");
		pointAt(() -> chest().get(5));
		context.getInput().pressKey(key("j"));
		check(count(Items.STONE) == 30 && count(Items.DIRT) == 5 && inChest(Items.STONE) == 0, "move all key: everything came out of the chest");
		inSync("the move all key");
		unbind(MobCounterClient.moveAllKey);
		bind(MobCounterClient.throwKey, "key.keyboard.j");
		pointAt(() -> screen().getMenu().slots.stream().filter(s -> s.getItem().is(Items.DIRT)).findFirst().orElseThrow());
		context.getInput().pressKey(key("j"));
		check(count(Items.DIRT) == 0 && count(Items.STONE) == 30, "throw key: only the item under the mouse");
		inSync("the throw key");
		unbind(MobCounterClient.throwKey);
		close();
		command("kill @e[type=item]");

		// Typing in the recipe book's search box must not sort.
		bind(MobCounterClient.sortKey, "key.keyboard.j");
		command("clear @p", "item replace entity @p inventory.8 with stone 4");
		context.getInput().pressKey(o -> o.keyInventory);
		context.waitFor(mc -> GameCompat.screen() instanceof InventoryScreen, 40);
		context.waitTicks(5);
		context.getInput().pressKey(key("j"));
		check(context.computeOnClient(mc -> mine(9).getItem().is(Items.STONE)), "sort key in your own inventory");
		inSync("sorting your own inventory");
		unbind(MobCounterClient.sortKey);
		close();
	}

	// ------------------------------------------------------------------ mouse

	private void mouse() {
		command("clear @p");
		open(newChest(String.join(",", item(3, "stone", 10), item(8, "dirt", 5), item(14, "stone", 20))));
		point(() -> InventoryTools.sortButtonCenter(screen()));
		context.getInput().pressMouse(button("left"));
		context.waitTicks(1);
		check(context.computeOnClient(mc -> chest().get(0).hasItem() && chest().get(1).hasItem() && !chest().get(3).hasItem()), "clicking the sort button sorts");
		check(context.computeOnClient(mc -> screen().getMenu().getCarried().isEmpty()), "the click doesn't pick anything up");
		inSync("the sort button");

		int stone = context.computeOnClient(mc -> chest().get(0).getItem().is(Items.STONE) ? 0 : 1);
		pointAt(() -> chest().get(stone));
		for (int i = 0; i < 5; i++) context.getInput().scroll(-1);
		context.waitTicks(1);
		check(count(Items.STONE) == 5 && inChest(Items.STONE) == 25, "5 notches of the wheel moved 5 stone");
		for (int i = 0; i < 2; i++) context.getInput().scroll(1);
		context.waitTicks(1);
		check(count(Items.STONE) == 3, "2 notches up brought 2 back");
		inSync("the wheel");

		context.getInput().holdShift();
		context.getInput().scroll(-1);
		context.getInput().releaseShift();
		context.waitTicks(1);
		check(count(Items.STONE) == 30, "Shift + wheel moved the stack");
		inSync("Shift + wheel");

		pointAt(() -> screen().getMenu().slots.stream().filter(s -> s.container instanceof Inventory && s.getItem().is(Items.STONE)).findFirst().orElseThrow());
		context.getInput().holdAlt();
		context.getInput().pressMouse(button("left"));
		context.getInput().releaseAlt();
		context.waitTicks(1);
		check(inChest(Items.STONE) == 30, "Alt + click moved all stone into the chest");
		inSync("Alt + click");

		// Right-drag with a stack: one in each slot.
		pointAt(() -> chest().stream().filter(s -> s.getItem().is(Items.DIRT)).findFirst().orElseThrow());
		context.getInput().pressMouse(button("left"));
		pointAt(() -> chest().get(18));
		context.getInput().holdMouse(button("right"));
		for (int i = 19; i < 22; i++) {
			int slot = i;
			pointAt(() -> chest().get(slot));
		}
		context.getInput().releaseMouse(button("right"));
		context.waitTicks(1);
		check(context.computeOnClient(mc -> chest().subList(18, 22).stream().allMatch(s -> s.getItem().is(Items.DIRT) && s.getItem().getCount() == 1)
				&& screen().getMenu().getCarried().getCount() == 1), "right-drag put one dirt in each of 4 slots");
		inSync("right-drag");
		// Left-drag over them with the last one on the mouse: collects them.
		pointAt(() -> chest().get(23));
		context.getInput().holdMouse(button("left"));
		for (int i = 21; i >= 18; i--) {
			int slot = i;
			pointAt(() -> chest().get(slot));
		}
		context.getInput().releaseMouse(button("left"));
		context.waitTicks(1);
		check(context.computeOnClient(mc -> screen().getMenu().getCarried().getCount() == 5), "left-drag collected them again, and they stay on the mouse");
		inSync("left-drag");
		// The usual way: press on a stack and drag.
		context.getInput().holdMouse(button("right"));
		for (int i = 19; i < 22; i++) {
			int slot = i;
			pointAt(() -> chest().get(slot));
		}
		context.getInput().releaseMouse(button("right"));
		pointAt(() -> chest().get(26));
		context.getInput().pressMouse(button("left"));
		context.waitTicks(10);
		pointAt(() -> chest().get(18));
		context.getInput().holdMouse(button("left"));
		for (int i = 19; i < 22; i++) {
			int slot = i;
			pointAt(() -> chest().get(slot));
		}
		context.getInput().releaseMouse(button("left"));
		context.waitTicks(1);
		check(context.computeOnClient(mc -> screen().getMenu().getCarried().getCount() == 4 && chest().subList(18, 22).stream().noneMatch(Slot::hasItem)),
				"left-drag from a stack collects the same items");
		inSync("left-drag from a stack");
		pointAt(() -> chest().get(26));
		context.getInput().pressMouse(button("left"));
		// Shift + left-drag without an item: moves every stack passed.
		command("item replace entity @p inventory.0 with oak_log 3", "item replace entity @p inventory.1 with oak_log 4", "item replace entity @p inventory.2 with apple 5");
		// From an empty slot: the test's own clicks don't tell Minecraft that Shift is held.
		pointAt(() -> mine(12));
		context.getInput().holdShift();
		context.getInput().holdMouse(button("left"));
		for (int i = 11; i >= 9; i--) {
			int slot = i;
			pointAt(() -> mine(slot));
		}
		context.getInput().releaseMouse(button("left"));
		context.getInput().releaseShift();
		context.waitTicks(2);
		check(inChest(Items.OAK_LOG) == 7 && inChest(Items.APPLE) == 5, "Shift + left-drag moved every stack: " + context.computeOnClient(mc -> describe(screen().getMenu().slots, screen().getMenu().getCarried())));
		inSync("Shift + left-drag");
		close();
	}

	// ------------------------------------------------------------------ a brewing stand with mcMMO

	/** The server puts the ingredient in by itself, and then sends what it thinks is on the mouse. */
	private InteractionResult openMcmmo(Player player, BlockPos pos) {
		if (!mcmmo || !(player instanceof ServerPlayer server)
				|| !(server.level().getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.BrewingStandBlockEntity stand)) return InteractionResult.PASS;
		player.openMenu(new SimpleMenuProvider((id, inv, p) -> new BrewingStandMenu(id, inv, stand, brewingData(inv, stand)) {
			@Override
			public void clicked(int slot, int button, ContainerInput input, Player who) {
				if (slot != 3 || button != 1 || input != ContainerInput.PICKUP || getCarried().isEmpty()) {
					super.clicked(slot, button, input, who);
					return;
				}
				getSlot(3).set(getCarried().copyWithCount(getSlot(3).getItem().getCount() + 1));
				getCarried().shrink(1);
				server.connection.send(new ClientboundSetCursorItemPacket(getCarried().copy()));
			}
		}, Component.literal("Brewing Stand")));
		return InteractionResult.SUCCESS;
	}

	/** A brewing stand has 2 numbers up to 26.3, and 4 since 26.4. */
	private static ContainerData brewingData(Inventory inv, Container stand) {
		try {
			new BrewingStandMenu(0, inv, stand, new SimpleContainerData(2));
			return new SimpleContainerData(2);
		} catch (IllegalArgumentException e) {
			return new SimpleContainerData(4);
		}
	}

	private void brewingStand() {
		BlockPos pos = me.offset(0, 0, 2);
		command("clear @p", "setblock " + at(pos) + " air", "setblock " + at(pos) + " brewing_stand", "item replace entity @p inventory.0 with nether_wart 20");
		mcmmo = true;
		open(pos);
		pointAt(() -> mine(9));
		context.getInput().scroll(-1);
		context.waitTicks(25);
		check(context.computeOnClient(mc -> screen().getMenu().getCarried().isEmpty()), "one nether wart put in: nothing stays on the mouse");
		context.getInput().scroll(-1);
		context.waitTicks(25);
		check(context.computeOnClient(mc -> screen().getMenu().getSlot(3).getItem().getCount() == 2), "the wheel puts a second one in");
		inSync("the wheel in a brewing stand");
		// A stack that is really on the mouse stays there.
		context.getInput().scroll(-1);
		context.waitTicks(1);
		context.getInput().pressMouse(button("left"));
		context.waitTicks(25);
		check(context.computeOnClient(mc -> screen().getMenu().getCarried().is(Items.NETHER_WART)), "a stack you picked up yourself stays on the mouse");
		context.getInput().pressMouse(button("left"));
		context.waitTicks(25);
		// Closed before the answer came.
		context.getInput().scroll(-1);
		close();
		context.waitTicks(20);
		check(context.computeOnClient(mc -> mc.player.inventoryMenu.getCarried().isEmpty()), "and nothing stays on the mouse after closing it right away");
		inSync("closing the stand");
		mcmmo = false;
		command("setblock " + at(pos) + " air", "clear @p");
	}

	// ------------------------------------------------------------------ locked slots, refill

	private void lockedSlots() {
		command("item replace entity @p hotbar.1 with diamond_sword", "item replace entity @p inventory.4 with golden_apple 7");
		context.runOnClient(mc -> {
			MobCounterConfig.get().lockKeepEmpty = true;
			MobCounterConfig.get().lockedSlots.addAll(List.of(1, 13));
		});
		context.waitTicks(5);
		sp.getServer().runCommand("execute in the_nether run tp @p 0 100 0");
		context.waitTicks(60);
		check(context.computeOnClient(mc -> ChestTracker.dimId(mc.level).contains("nether")), "in the Nether");
		check(context.computeOnClient(mc -> mc.player.getInventory().getItem(1).is(Items.DIAMOND_SWORD)
				&& mc.player.getInventory().getItem(13).is(Items.GOLDEN_APPLE)), "items in locked slots are still there after changing dimension");
		inSync("changing dimension");
		sp.getServer().runCommand("execute in overworld run tp @p " + (me.getX() + 0.5) + " " + me.getY() + " " + (me.getZ() + 0.5) + " 0 30");
		context.waitTicks(60);
		check(context.computeOnClient(mc -> mc.player.getInventory().getItem(1).is(Items.DIAMOND_SWORD)), "and after coming back");
		context.runOnClient(mc -> {
			MobCounterConfig.get().lockKeepEmpty = false;
			MobCounterConfig.get().lockedSlots.clear();
		});
		command("clear @p", "effect give @p instant_health 1 10", "kill @e[type=item]");
	}

	private void refill() {
		context.runOnClient(mc -> {
			MobCounterConfig.get().autoRefill = true;
			mc.player.getInventory().setSelectedSlot(0);
		});
		command("gamemode survival @p", "effect give @p hunger 3 255 true", "item replace entity @p hotbar.0 with cooked_beef 1", "item replace entity @p inventory.5 with cooked_beef 12");
		context.waitTicks(20);
		command("effect clear @p hunger", "execute as @p at @p run tp @s ~ ~ ~ 0 -60");
		context.getInput().holdKey(o -> o.keyUse);
		context.waitFor(mc -> mc.player.getInventory().countItem(Items.COOKED_BEEF) == 12, 200);
		context.getInput().releaseKey(o -> o.keyUse);
		context.waitTicks(15);
		check(context.computeOnClient(mc -> mc.player.getInventory().getItem(0).is(Items.COOKED_BEEF)), "the last steak was eaten: the next stack is in your hand");
		inSync("refilling food");

		// A tool that breaks, by really mining.
		BlockPos block = me.offset(0, 1, 2);
		command("clear @p", "setblock " + at(block) + " dirt", "item replace entity @p hotbar.0 with iron_shovel[damage=249]", "item replace entity @p inventory.7 with iron_shovel",
				"execute as @p at @p anchored eyes run tp @s ~ ~ ~ facing " + (block.getX() + 0.5) + " " + (block.getY() + 0.5) + " " + (block.getZ() + 0.5));
		context.getInput().holdKey(o -> o.keyAttack);
		context.waitFor(mc -> mc.level.getBlockState(block).isAir(), 200);
		context.getInput().releaseKey(o -> o.keyAttack);
		context.waitTicks(20);
		check(context.computeOnClient(mc -> mc.player.getInventory().getItem(0).is(Items.IRON_SHOVEL) && mc.player.getInventory().getItem(0).getDamageValue() == 0),
				"the shovel broke: the next one is in your hand");
		inSync("refilling a tool");
		context.runOnClient(mc -> MobCounterConfig.get().autoRefill = false);
		command("clear @p", "kill @e[type=item]");
	}

	// ------------------------------------------------------------------ fishing and clicking

	private void fishing() {
		BlockPos pool = me.offset(0, -1, 3);
		command("fill " + at(pool.offset(-3, -2, 0)) + " " + at(pool.offset(3, 0, 6)) + " water", "execute as @p at @p run tp @s ~ ~ ~ 0 20",
				"item replace entity @p hotbar.0 with fishing_rod[enchantments={\"minecraft:lure\":3},damage=61]", "item replace entity @p hotbar.4 with fishing_rod[enchantments={\"minecraft:lure\":3}]");
		context.runOnClient(mc -> {
			MobCounterConfig.get().autofish = true;
			mc.player.getInventory().setSelectedSlot(0);
		});
		context.waitTicks(5);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitFor(mc -> mc.player.fishing != null, 60);
		context.waitFor(mc -> mc.player.fishing == null, 2400);
		check(true, "a fish bit and the rod was reeled in");
		context.waitFor(mc -> mc.player.fishing != null, 100);
		check(context.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot() == 4), "the first rod was nearly broken, so the next one was thrown");
		context.waitFor(mc -> mc.player.fishing == null, 2400);
		context.waitFor(mc -> mc.player.fishing != null, 100);
		check(true, "a second fish, and thrown again");
		check(sp.getServer().computeOnServer(s -> player(s).fishing != null), "the line is out on the server too");
		context.runOnClient(mc -> MobCounterConfig.get().autofish = false);
		context.getInput().pressKey(o -> o.keyUse);
		context.waitTicks(20);
		command("clear @p", "fill " + at(pool.offset(-3, -2, 0)) + " " + at(pool.offset(3, 0, 6)) + " stone", "kill @e[type=item]");
	}

	private float pigHealth() {
		return sp.getServer().computeOnServer(s -> {
			float h = -1;
			for (var e : s.overworld().getAllEntities()) if (e instanceof net.minecraft.world.entity.LivingEntity l && !(e instanceof Player)) h = l.getHealth();
			return h;
		});
	}

	private void mob(String type, String extra) {
		command("kill @e[type=!player]", "execute as @p at @p run summon " + type + " ~ ~ ~1.5 {NoAI:1b,Silent:1b" + extra + "}",
				"execute as @p at @p anchored eyes run tp @s ~ ~ ~ facing entity @e[type=" + type + ",limit=1] eyes");
		context.waitTicks(10);
	}

	private void clicker(boolean on) {
		context.runOnClient(mc -> {
			if (AutoClicker.running() != on) AutoClicker.toggle(mc);
		});
	}

	private void clicking() {
		String tough = ",attributes:[{id:\"minecraft:max_health\",base:500}],Health:500f";
		mob("pig", tough);
		context.runOnClient(mc -> {
			MobCounterConfig cfg = MobCounterConfig.get();
			cfg.autoclickAttackMode = AutoClicker.CHARGED;
		});
		clicker(true);
		context.waitTicks(60);
		float charged = pigHealth();
		check(charged < 500, "attack when charged hits the pig (" + charged + ")");
		context.runOnClient(mc -> {
			MobCounterConfig.get().autoclickAttackMode = AutoClicker.SPAM;
			MobCounterConfig.get().autoclickAttackDelay = 12;
		});
		context.waitTicks(60);
		float spam = pigHealth();
		check(spam < charged, "attack every 12 ticks hits it too, changed while running (" + spam + ")");
		context.runOnClient(mc -> GameCompat.setScreen(new InventoryScreen(mc.player)));
		context.waitTicks(60);
		float menu = pigHealth();
		check(menu < spam, "it keeps going in a menu (" + menu + ")");
		context.runOnClient(mc -> MobCounterConfig.get().autoclickBackground = false);
		context.waitTicks(10);
		menu = pigHealth();
		context.waitTicks(40);
		check(pigHealth() == menu, "and waits there with that switched off");
		close();
		context.waitTicks(40);
		check(pigHealth() < menu, "until the menu closes");
		// Low health.
		context.runOnClient(mc -> MobCounterConfig.get().autoclickLowHealth = true);
		command("damage @p 16");
		context.waitTicks(10);
		check(context.computeOnClient(mc -> !AutoClicker.running()), "it stops at low health");
		context.runOnClient(mc -> MobCounterConfig.get().autoclickLowHealth = false);
		command("effect give @p instant_health 1 10");

		// Never villagers; never with a tool that is about to break.
		mob("villager", tough);
		clicker(true);
		context.waitTicks(60);
		check(pigHealth() == 500, "villagers aren't hit");
		mob("pig", tough);
		command("item replace entity @p hotbar.0 with iron_sword[damage=246]");
		context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
		context.waitTicks(20);
		float before = pigHealth();
		context.waitTicks(60);
		check(pigHealth() == before, "it doesn't hit with a sword that is about to break");
		command("clear @p", "kill @e[type=!player]");

		// Holding attack mines.
		BlockPos block = me.offset(0, 1, 2);
		command("setblock " + at(block) + " dirt",
				"execute as @p at @p anchored eyes run tp @s ~ ~ ~ facing " + (block.getX() + 0.5) + " " + (block.getY() + 0.5) + " " + (block.getZ() + 0.5));
		context.runOnClient(mc -> MobCounterConfig.get().autoclickAttackMode = AutoClicker.HOLD);
		context.waitFor(mc -> mc.level.getBlockState(block).isAir(), 200);
		check(true, "holding attack mines a block");
		clicker(false);

		// Use: eggs are thrown; holding it, then switching that off, lets go.
		context.runOnClient(mc -> {
			MobCounterConfig cfg = MobCounterConfig.get();
			cfg.autoclickAttack = false;
			cfg.autoclickUse = true;
			cfg.autoclickUseDelay = 10;
		});
		command("item replace entity @p hotbar.0 with snowball 16", "execute as @p at @p run tp @s ~ ~ ~ 0 -30");
		clicker(true);
		context.waitTicks(41);
		int left = count(Items.SNOWBALL);
		check(left >= 11 && left <= 13, "use every 10 ticks: about 4 snowballs in 40 ticks (" + (16 - left) + ")");
		context.runOnClient(mc -> MobCounterConfig.get().autoclickUseHold = true);
		context.waitTicks(5);
		check(context.computeOnClient(mc -> mc.options.keyUse.isDown()), "use is held down");
		context.runOnClient(mc -> {
			MobCounterConfig.get().autoclickUse = false;
			MobCounterConfig.get().autoclickJump = true;
			MobCounterConfig.get().autoclickJumpDelay = 20;
		});
		context.waitTicks(3);
		check(context.computeOnClient(mc -> !mc.options.keyUse.isDown()), "and let go when it is switched off while running");
		double ground = me.getY();
		boolean jumped = false;
		for (int i = 0; i < 40 && !jumped; i++) {
			context.waitTick();
			jumped = context.computeOnClient(mc -> mc.player.getY()) > ground + 0.5;
		}
		check(jumped, "it jumps");
		clicker(false);
		context.waitTicks(20);
		check(context.computeOnClient(mc -> !mc.options.keyJump.isDown() && mc.player.onGround()), "and stops jumping");
		command("clear @p");
	}

	private void freecam() {
		context.runOnClient(Freecam::toggle);
		context.getInput().holdKeyFor(o -> o.keyJump, 10);
		check(context.computeOnClient(mc -> Freecam.active() && Freecam.y(1) > mc.player.getEyeY() + 3), "freecam flies up");
		command("damage @p 1");
		context.waitTicks(10);
		check(context.computeOnClient(mc -> !Freecam.active()), "getting hurt ends freecam");
		double z = context.computeOnClient(mc -> mc.player.getZ());
		context.getInput().holdKeyFor(o -> o.keyDown, 10);
		check(context.computeOnClient(mc -> mc.player.getZ()) != z, "and you can walk again");
	}

	private void trading() {
		command("kill @e[type=!player]", "clear @p", "tp @p " + (me.getX() + 0.5) + " " + me.getY() + " " + (me.getZ() + 0.5) + " 0 0",
				"item replace entity @p inventory.0 with wheat 64", "item replace entity @p inventory.1 with wheat 64");
		mob("villager", ",VillagerData:{profession:\"minecraft:farmer\",level:1,type:\"minecraft:plains\"},"
				+ "Offers:{Recipes:[{buy:{id:\"minecraft:wheat\",count:20},sell:{id:\"minecraft:emerald\",count:1},maxUses:16,uses:0,rewardExp:0b}]}");
		context.getInput().pressKey(o -> o.keyUse);
		context.waitFor(mc -> mc.player.containerMenu instanceof MerchantMenu m && !m.getOffers().isEmpty(), 100);
		context.waitTicks(5);
		// The first trade in the list, 5 pixels in and 18 down.
		point(() -> {
			ContainerScreenAccess acc = ContainerScreenAccess.of(screen());
			return new double[]{acc.left() + 30, acc.top() + 27};
		});
		context.getInput().holdShift();
		context.getInput().pressMouse(button("left"));
		context.getInput().releaseShift();
		context.waitTicks(60);
		check(count(Items.EMERALD) == 6, "Shift + click on a trade: 128 wheat became 6 emeralds (" + count(Items.EMERALD) + ")");
		inSync("quick trading");
		close();
		command("kill @e[type=!player]", "clear @p");
	}

	/** The screen's corner. */
	private record ContainerScreenAccess(int left, int top) {
		static ContainerScreenAccess of(AbstractContainerScreen<?> screen) {
			var acc = (net.realcreate.mobcounter.mixin.ContainerScreenAccessor) screen;
			return new ContainerScreenAccess(acc.mobcounter$left(), acc.mobcounter$top());
		}
	}

	// ------------------------------------------------------------------ things to look at

	private void shot(String name, java.util.function.Consumer<MobCounterConfig> off, java.util.function.Consumer<MobCounterConfig> on) {
		context.runOnClient(mc -> off.accept(MobCounterConfig.get()));
		context.waitTicks(3);
		context.takeScreenshot("play-" + name + "-off");
		context.runOnClient(mc -> on.accept(MobCounterConfig.get()));
		context.waitTicks(3);
		context.takeScreenshot("play-" + name + "-on");
		context.runOnClient(mc -> off.accept(MobCounterConfig.get()));
	}

	private void looks() {
		command("effect give @p darkness 60 0 true", "effect give @p fire_resistance infinite 0 true", "effect give @p resistance infinite 4 true");
		context.waitTicks(40);
		shot("darkness", c -> c.noDarkness = false, c -> c.noDarkness = true);
		BlockPos far = me.offset(20, 0, 0);
		command("effect clear @p darkness", "fill " + at(far.offset(-3, 0, -3)) + " " + at(far.offset(3, 3, 8)) + " lava",
				"setblock " + at(far.offset(0, 1, 5)) + " diamond_block", "tp @p " + (far.getX() + 0.5) + " " + far.getY() + " " + (far.getZ() + 0.5) + " 0 0");
		context.waitTicks(20);
		shot("lava", c -> c.clearLava = c.hideOverlays = false, c -> c.clearLava = c.hideOverlays = true);
		// Out of the fire first: it melts powder snow.
		BlockPos snow = me.offset(-20, 0, 0);
		command("fill " + at(far.offset(-3, 0, -3)) + " " + at(far.offset(3, 3, 8)) + " air", "tp @p " + (snow.getX() + 0.5) + " " + snow.getY() + " " + (snow.getZ() + 0.5) + " 0 0",
				"fill " + at(snow) + " " + at(snow) + " water");
		command("fill " + at(snow) + " " + at(snow.above()) + " powder_snow", "setblock " + at(snow.offset(0, 1, 5)) + " diamond_block");
		context.waitTicks(160);
		shot("snow", c -> c.clearPowderSnow = c.hideOverlays = false, c -> c.clearPowderSnow = c.hideOverlays = true);
	}
}
