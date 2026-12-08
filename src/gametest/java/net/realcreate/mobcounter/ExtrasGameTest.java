package net.realcreate.mobcounter;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Blocks;

import java.nio.file.Files;
import java.util.List;

/**
 * Visuals, X-ray, freecam, quickcraft, shulker box preview, macros and autofish.
 * Screenshots are named "extra-*"; results are logged as "EXTRA:". Run alone with -Ptests=extras.
 */
@SuppressWarnings("UnstableApiUsage")
public class ExtrasGameTest implements FabricClientGameTest {
	private static void log(String s) {
		MobCounterClient.LOGGER.info("EXTRA: {}", s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
		log("ok - " + message);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!TestFilter.runs("extras")) return;
		context.runOnClient(mc -> {
			try {
				Files.deleteIfExists(MobCounterConfig.file());
			} catch (java.io.IOException e) {
				throw new RuntimeException(e);
			}
			MobCounterConfig.load();
		});

		try (TestSingleplayerContext sp = context.worldBuilder().adjustSettings(s -> s.setAllowCommands(true)).create()) {
			sp.getConnection().waitForChunksRender();
			sp.getServer().runCommand("gamerule spawn_mobs false");
			sp.getServer().runCommand("gamerule advance_time false");
			sp.getServer().runCommand("time set 18000");
			sp.getServer().runCommand("gamemode survival @p");
			sp.getServer().runCommand("effect give @p resistance infinite 4 true");
			sp.getServer().runCommand("effect give @p saturation infinite 4 true");
			BlockPos p = context.computeOnClient(mc -> mc.player.blockPosition());

			// --- X-ray: a block of stone in front of the player with ores inside ---
			int bx = p.getX() + 3, by = p.getY(), bz = p.getZ() + 3;
			sp.getServer().runCommand("fill " + (bx - 3) + " " + by + " " + (bz) + " " + (bx + 3) + " " + (by + 4) + " " + (bz + 6) + " stone");
			sp.getServer().runCommand("setblock " + bx + " " + (by + 2) + " " + (bz + 3) + " diamond_ore");
			sp.getServer().runCommand("setblock " + (bx - 2) + " " + (by + 1) + " " + (bz + 4) + " gold_ore");
			sp.getServer().runCommand("setblock " + (bx + 2) + " " + (by + 3) + " " + (bz + 2) + " spawner");
			sp.getServer().runCommand("tp @p " + (bx + 0.5) + " " + (by + 2) + " " + (bz - 4.5) + " 0 10");
			context.waitTicks(20);
			sp.getConnection().waitForChunksRender();
			context.takeScreenshot("extra-01-stone-wall-before-xray");

			context.runOnClient(mc -> {
				MobCounterConfig.get().xray = true;
				Xray.changed();
			});
			context.waitTicks(5);
			sp.getConnection().waitForChunksRender();
			context.waitTicks(5);
			check(context.computeOnClient(mc -> Xray.active()), "X-ray is on");
			check(context.computeOnClient(mc -> Visuals.fullbright()), "fullbright is on while X-ray is on");
			context.takeScreenshot("extra-02-xray-on");

			context.runOnClient(mc -> {
				MobCounterConfig.get().xray = false;
				Xray.changed();
				MobCounterConfig.get().xrayBoxes = true;
				MobCounterConfig.get().xrayBoxRange = 16;
			});
			context.waitTicks(25);
			sp.getConnection().waitForChunksRender();
			BlockPos diamond = new BlockPos(bx, by + 2, bz + 3);
			check(context.computeOnClient(mc -> Xray.found().stream().anyMatch(f -> f.x() == diamond.getX() && f.y() == diamond.getY() && f.z() == diamond.getZ())),
					"boxes found the diamond ore inside the stone");
			check(context.computeOnClient(mc -> Xray.found().stream().noneMatch(f -> mc.level.getBlockState(new BlockPos(f.x(), f.y(), f.z())).is(Blocks.STONE))),
					"no boxes around plain stone");
			// Lava is in the Ores list, but gets no boxes (a lava lake would use them all up).
			sp.getServer().runCommand("setblock " + (bx + 1) + " " + (by + 1) + " " + (bz + 1) + " lava");
			context.runOnClient(mc -> Xray.clear());
			context.waitTicks(25);
			check(context.computeOnClient(mc -> Xray.found().stream().noneMatch(f -> mc.level.getBlockState(new BlockPos(f.x(), f.y(), f.z())).is(Blocks.LAVA))),
					"no boxes around lava");
			sp.getServer().runCommand("setblock " + (bx + 1) + " " + (by + 1) + " " + (bz + 1) + " stone");
			context.takeScreenshot("extra-03-xray-off-boxes-through-walls");
			context.runOnClient(mc -> MobCounterConfig.get().xrayBoxes = false);

			// --- Fullbright at night, in the dark under a roof ---
			sp.getServer().runCommand("fill " + (p.getX() - 20) + " " + (p.getY() + 8) + " " + (p.getZ() - 20) + " " + (p.getX() + 20) + " " + (p.getY() + 8) + " " + (p.getZ() + 20) + " stone");
			sp.getServer().runCommand("tp @p " + (p.getX() - 10.5) + " " + p.getY() + " " + (p.getZ() - 10.5) + " -45 20");
			context.waitTicks(20);
			sp.getConnection().waitForChunksRender();
			context.takeScreenshot("extra-04-dark-under-roof");
			context.runOnClient(mc -> MobCounterConfig.get().fullbright = true);
			context.waitTicks(5);
			context.takeScreenshot("extra-05-fullbright");
			context.runOnClient(mc -> MobCounterConfig.get().fullbright = false);

			// --- Clear water ---
			sp.getServer().runCommand("fill " + (p.getX() - 30) + " " + p.getY() + " " + (p.getZ() + 10) + " " + (p.getX() - 10) + " " + (p.getY() + 6) + " " + (p.getZ() + 30) + " water");
			sp.getServer().runCommand("setblock " + (p.getX() - 20) + " " + (p.getY() + 1) + " " + (p.getZ() + 28) + " gold_block");
			sp.getServer().runCommand("tp @p " + (p.getX() - 19.5) + " " + (p.getY() + 1) + " " + (p.getZ() + 11.5) + " 0 0");
			sp.getServer().runCommand("effect give @p water_breathing infinite 0 true");
			context.waitTicks(20);
			sp.getConnection().waitForChunksRender();
			context.runOnClient(mc -> MobCounterConfig.get().fullbright = true);
			context.waitTicks(3);
			context.takeScreenshot("extra-06-under-water-normal");
			context.runOnClient(mc -> {
				MobCounterConfig.get().clearWater = true;
				MobCounterConfig.get().hideOverlays = true;
			});
			context.waitTicks(3);
			context.takeScreenshot("extra-07-under-water-clear");
			context.runOnClient(mc -> {
				MobCounterConfig.get().clearWater = false;
				MobCounterConfig.get().hideOverlays = false;
				MobCounterConfig.get().fullbright = false;
			});

			// --- Freecam: fly forward, the player stays put ---
			sp.getServer().runCommand("tp @p " + (p.getX() + 0.5) + " " + p.getY() + " " + (p.getZ() - 10.5) + " 0 20");
			context.waitTicks(10);
			double[] before = context.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getZ()});
			context.runOnClient(Freecam::toggle);
			check(context.computeOnClient(mc -> Freecam.active()), "freecam is on");
			context.getInput().holdKeyFor(o -> o.keyUp, 20);
			context.waitTicks(2);
			double camZ = context.computeOnClient(mc -> Freecam.z(1));
			double[] after = context.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getZ()});
			check(camZ - before[1] > 5, "freecam flew forward (" + Math.round(camZ - before[1]) + " blocks)");
			check(Math.abs(after[0] - before[0]) + Math.abs(after[1] - before[1]) < 0.3, "the player did not move");
			context.takeScreenshot("extra-08-freecam");
			// Clicking in freecam must not break the block the player (back at its place) is looking at.
			sp.getServer().runCommand("gamemode creative @p");
			BlockPos target = context.computeOnClient(mc -> mc.player.blockPosition().relative(mc.player.getDirection(), 2));
			sp.getServer().runCommand("setblock " + target.getX() + " " + target.getY() + " " + target.getZ() + " oak_planks");
			sp.getServer().runCommand("setblock " + target.getX() + " " + (target.getY() + 1) + " " + target.getZ() + " oak_planks");
			context.waitTicks(5);
			context.getInput().holdKeyFor(o -> o.keyAttack, 10);
			context.waitTicks(5);
			check(sp.getServer().computeOnServer(srv -> srv.overworld().getBlockState(target).is(Blocks.OAK_PLANKS)
							&& srv.overworld().getBlockState(target.above()).is(Blocks.OAK_PLANKS)),
					"clicking in freecam breaks nothing");
			sp.getServer().runCommand("setblock " + target.getX() + " " + target.getY() + " " + target.getZ() + " air");
			sp.getServer().runCommand("setblock " + target.getX() + " " + (target.getY() + 1) + " " + target.getZ() + " air");
			sp.getServer().runCommand("gamemode survival @p");
			context.runOnClient(Freecam::toggle);
			check(context.computeOnClient(mc -> !Freecam.active() && mc.player.input instanceof KeyboardInput), "freecam off gives the player its keys back");
			context.getInput().holdKeyFor(o -> o.keyUp, 10);
			double[] walked = context.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getZ()});
			check(walked[1] - after[1] > 0.5, "the player walks again after freecam");

			// --- Quickcraft: holding Ctrl while putting logs in the grid by hand crafts nothing ---
			sp.getServer().runCommand("clear @p");
			sp.getServer().runCommand("give @p oak_log 1");
			context.waitTicks(5);
			context.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
			context.waitTicks(5);
			context.getInput().holdControl();
			context.runOnClient(ExtrasGameTest::logIntoGrid);
			context.waitTicks(10);
			context.getInput().releaseControl();
			check(context.computeOnClient(mc -> mc.player.getInventory().countItem(Items.OAK_PLANKS)) == 0,
					"Ctrl without a recipe click crafts nothing");
			context.setScreen(() -> null);
			context.waitTicks(5);

			// --- Quickcraft: Ctrl + a recipe click, then the logs land in the grid -> planks in the inventory ---
			sp.getServer().runCommand("clear @p");
			sp.getServer().runCommand("give @p oak_log 1");
			context.waitTicks(5);
			context.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
			context.waitTicks(5);
			context.getInput().holdControl();
			context.runOnClient(mc -> {
				// What a click in the recipe book does (the grid is then filled by the server).
				QuickCraft.onRecipeClicked();
				logIntoGrid(mc);
			});
			context.waitTicks(10);
			context.getInput().releaseControl();
			int planks = context.computeOnClient(mc -> mc.player.getInventory().countItem(Items.OAK_PLANKS));
			check(planks == 4, "quickcraft crafted 4 planks into the inventory (got " + planks + ")");
			context.setScreen(() -> null);

			// --- Shulker box preview ---
			sp.getServer().runCommand("clear @p");
			sp.getServer().runCommand("give @p shulker_box[container=[{slot:0,item:{id:\"diamond\",count:5}},{slot:10,item:{id:\"oak_planks\",count:64}}]]");
			sp.getServer().runCommand("give @p blue_shulker_box[container=[{slot:4,item:{id:\"emerald\",count:3}}]]");
			context.waitTicks(5);
			check(context.computeOnClient(mc -> {
				ItemStack box = mc.player.getInventory().getItem(0);
				return box.getTooltipImage().filter(t -> t instanceof ShulkerPreview.Data).isPresent();
			}), "shulker box tooltip has the item grid");
			check(context.computeOnClient(mc -> {
				ItemStack box = mc.player.getInventory().getItem(0);
				List<Component> lines = box.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL);
				return lines.stream().noneMatch(l -> l.getString().contains("Diamond"));
			}), "the list of names is left out of the tooltip");
			context.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
			context.waitTicks(5);
			double[] cursor = context.computeOnClient(mc -> {
				double scale = mc.getWindow().getGuiScale();
				int left = (mc.gui.screen().width - 176) / 2, top = (mc.gui.screen().height - 166) / 2;
				// Hotbar slot 0 of the inventory screen.
				return new double[]{(left + 16) * scale, (top + 150) * scale};
			});
			context.getInput().setCursorPos(cursor[0], cursor[1]);
			context.waitTicks(3);
			context.takeScreenshot("extra-09-shulker-preview");
			context.setScreen(() -> null);

			// --- Macros: a command macro ---
			sp.getServer().runCommand("clear @p");
			context.runOnClient(mc -> {
				Macros.setText(0, "/setblock ~ ~3 ~ gold_block;;hello from a macro");
				Macros.run(mc, 0);
			});
			context.waitTicks(10);
			BlockPos above = context.computeOnClient(mc -> mc.player.blockPosition().above(3));
			check(sp.getServer().computeOnServer(s -> s.overworld().getBlockState(above).is(Blocks.GOLD_BLOCK)), "macro ran the command");
			// A chat message over 256 characters is cut instead of getting you disconnected.
			context.runOnClient(mc -> {
				Macros.setText(1, "x".repeat(300));
				Macros.run(mc, 1);
			});
			context.waitTicks(10);
			check(context.computeOnClient(mc -> mc.getConnection() != null && mc.player != null), "a very long macro message doesn't disconnect");
			context.takeScreenshot("extra-10-macro-chat");
			// Per-world macros: this world's text wins; empty falls back to the all-worlds text.
			context.runOnClient(mc -> {
				String world = Macros.worldKey(mc);
				check(world != null, "in a world there is a world key for macros");
				Macros.setText(2, "/setblock ~ ~3 ~ stone");
				Macros.setWorldText(world, Macros.worldName(mc), 2, "/setblock ~ ~3 ~ diamond_block");
				check(Macros.effectiveText(mc, 2).contains("diamond_block"), "this world's macro wins");
				check(Macros.effectiveText(mc, 3).isEmpty(), "an empty macro stays empty");
				Macros.run(mc, 2);
			});
			context.waitTicks(10);
			check(sp.getServer().computeOnServer(s -> s.overworld().getBlockState(above).is(Blocks.DIAMOND_BLOCK)), "per-world macro ran");
			context.runOnClient(mc -> {
				String world = Macros.worldKey(mc);
				Macros.setWorldText(world, "x", 2, "");
				check(Macros.effectiveText(mc, 2).contains("stone"), "an emptied world macro falls back to all worlds");
				check(!MobCounterConfig.get().worldMacros.containsKey(world), "a world with no macros left is removed");
				Macros.setText(2, "");
			});
			context.setScreen(() -> new MacrosScreen(null));
			context.waitTicks(3);
			context.takeScreenshot("extra-10b-macros-screen");
			context.setScreen(() -> null);

			// --- Autoclicker ---
			context.runOnClient(mc -> {
				MobCounterConfig cfg = MobCounterConfig.get();
				cfg.autoclickAttack = true;
				cfg.autoclickJump = true;
				cfg.autoclickJumpHold = true;
				AutoClicker.toggle(mc);
				check(AutoClicker.running(), "autoclicker starts");
			});
			context.waitTicks(5);
			check(context.computeOnClient(mc -> mc.options.keyJump.isDown()), "autoclicker holds jump");
			context.setScreen(() -> new net.minecraft.client.gui.screens.ChatScreen("", false));
			context.waitTicks(3);
			check(context.computeOnClient(mc -> mc.options.keyJump.isDown()), "autoclicker keeps going while chat is open");
			context.runOnClient(mc -> MobCounterConfig.get().autoclickBackground = false);
			context.waitTicks(3);
			check(context.computeOnClient(mc -> !mc.options.keyJump.isDown()), "with 'Keep going in menus' off it lets go in chat");
			context.runOnClient(mc -> MobCounterConfig.get().autoclickBackground = true);
			context.setScreen(() -> null);
			context.waitTicks(3);
			context.takeScreenshot("extra-11-autoclicker-hud");
			context.runOnClient(mc -> {
				AutoClicker.toggle(mc);
				check(!AutoClicker.running(), "autoclicker stops");
				check(!mc.options.keyJump.isDown(), "autoclicker lets go of jump when stopped");
				MobCounterConfig.get().autoclickJump = false;
				var villager = net.minecraft.world.entity.EntityTypes.VILLAGER.create(mc.level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				var zombie = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(mc.level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				check(AutoClicker.isProtected(villager), "autoclicker never hits villagers");
				check(!AutoClicker.isProtected(zombie), "autoclicker hits zombies");
				var stand = net.minecraft.world.entity.EntityTypes.ARMOR_STAND.create(mc.level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				check(!AutoClicker.isProtected(stand), "autoclicker hits armour stands");
				stand.setCustomName(net.minecraft.network.chat.Component.literal("Dummy"));
				check(AutoClicker.isProtected(stand), "autoclicker never hits named armour stands");
				zombie.setCustomName(net.minecraft.network.chat.Component.literal("Bob"));
				check(AutoClicker.isProtected(zombie), "autoclicker never hits named mobs");
			});
			// It keeps attacking while a menu is open (vanilla blocks attacks while any screen is open).
			sp.getServer().runCommand("execute as @p at @p run summon pig ^ ^ ^2 {NoAI:1b,Silent:1b,Health:10f}");
			context.waitTicks(3);
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ facing entity @e[type=pig,limit=1,sort=nearest] feet");
			context.waitTicks(5);
			context.runOnClient(mc -> {
				MobCounterConfig cfg = MobCounterConfig.get();
				cfg.autoclickAttack = true;
				cfg.autoclickAttackMode = AutoClicker.SPAM;
				cfg.autoclickAttackDelay = 10;
				mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
				AutoClicker.toggle(mc);
			});
			context.waitTicks(30);
			context.runOnClient(mc -> AutoClicker.stop(mc));
			context.setScreen(() -> null);
			float pigHealth = sp.getServer().computeOnServer(s -> {
				var pigs = s.overworld().getEntities(net.minecraft.world.entity.EntityTypes.PIG, e -> true);
				return pigs.isEmpty() ? 0f : pigs.get(0).getHealth();
			});
			check(pigHealth < 10f, "autoclicker hits while the inventory is open (pig health " + pigHealth + ")");
			// And in freecam: it hits what the player was looking at, while the camera is elsewhere.
			sp.getServer().runCommand("kill @e[type=pig]");
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ ~ 0"); // look straight ahead again
			context.waitTicks(3);
			sp.getServer().runCommand("execute as @p at @p run summon pig ^ ^ ^2 {NoAI:1b,Silent:1b,Health:10f,Tags:[\"freecam_pig\"]}");
			context.waitTicks(3);
			sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ ~ 35"); // look down at the pig in front
			context.waitTicks(5);
			context.runOnClient(mc -> {
				Freecam.toggle(mc);
				AutoClicker.toggle(mc);
			});
			context.waitTicks(30);
			context.runOnClient(mc -> {
				AutoClicker.stop(mc);
				Freecam.toggle(mc);
			});
			float freecamPig = sp.getServer().computeOnServer(s -> {
				var pigs = s.overworld().getEntities(net.minecraft.world.entity.EntityTypes.PIG, e -> e.entityTags().contains("freecam_pig"));
				return pigs.isEmpty() ? 0f : pigs.get(0).getHealth();
			});
			check(freecamPig < 10f, "autoclicker hits in freecam (pig health " + freecamPig + ")");
			check(!context.computeOnClient(mc -> Freecam.active()), "freecam off again");
			sp.getServer().runCommand("kill @e[type=pig]");
			context.setScreen(() -> new AutoClickerScreen(null));
			context.waitTicks(3);
			context.takeScreenshot("extra-12-autoclicker-settings");
			context.setScreen(() -> null);

			// --- Mouse Tweaks, in your own inventory (wheel: hotbar <-> the rest) ---
			sp.getServer().runCommand("clear @p");
			sp.getServer().runCommand("give @p minecraft:dirt 10");
			context.waitTicks(5);
			context.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
			context.waitTicks(3);
			context.runOnClient(mc -> {
				var screen = (net.minecraft.client.gui.screens.inventory.InventoryScreen) mc.gui.screen();
				var menu = screen.getMenu();
				var inv = mc.player.getInventory();
				java.util.function.IntFunction<net.minecraft.world.inventory.Slot> slotOf = i -> {
					for (var s : menu.slots) if (s.container == inv && s.getContainerSlot() == i) return s;
					throw new IllegalStateException("no slot " + i);
				};
				var hot = slotOf.apply(0);
				double[] c = MouseTweaks.slotCenter(screen, hot);
				// Wheel down over the hotbar stack: one dirt goes to the main inventory (last slot first).
				check(MouseTweaks.onScroll(screen, c[0], c[1], -1), "wheel tweak handles the scroll");
				check(inv.getItem(0).getCount() == 9 && inv.getItem(35).getCount() == 1, "wheel down pushed one item (" + inv.getItem(0).getCount() + ", " + inv.getItem(35).getCount() + ")");
				// Wheel up: it comes back.
				MouseTweaks.onScroll(screen, c[0], c[1], 1);
				check(inv.getItem(0).getCount() == 10 && inv.getItem(35).isEmpty(), "wheel up pulled it back");
				// RMB tweak: pick the stack up, right-drag over two empty slots: one in each.
				var a = slotOf.apply(9);
				var b = slotOf.apply(10);
				var d = slotOf.apply(11);
				((net.realcreate.mobcounter.mixin.ContainerScreenAccessor) screen).mobcounter$click(hot, hot.index, 0, net.minecraft.world.inventory.ContainerInput.PICKUP);
				check(menu.getCarried().getCount() == 10, "holding the stack");
				double[] ca = MouseTweaks.slotCenter(screen, a), cb = MouseTweaks.slotCenter(screen, b), cd = MouseTweaks.slotCenter(screen, d);
				check(MouseTweaks.onClick(screen, ca[0], ca[1], 1), "RMB tweak handles the right-click");
				MouseTweaks.onDrag(screen, cb[0], cb[1]);
				MouseTweaks.onRelease(screen, 1);
				check(a.getItem().getCount() == 1 && b.getItem().getCount() == 1 && menu.getCarried().getCount() == 8, "RMB drag put one item in each slot");
				// LMB tweak with item: left-drag from an empty slot over the two single dirts: collected again.
				MouseTweaks.onClick(screen, cd[0], cd[1], 0);
				MouseTweaks.onDrag(screen, ca[0], ca[1]);
				MouseTweaks.onDrag(screen, cb[0], cb[1]);
				MouseTweaks.onRelease(screen, 0);
				check(!a.hasItem() && !b.hasItem() && menu.getCarried().getCount() == 10, "LMB drag picked the items up (" + menu.getCarried().getCount() + ")");
			});
			context.waitTicks(5);
			context.takeScreenshot("extra-13-mouse-tweaks-inventory");
			context.setScreen(() -> new MouseTweaksScreen(null));
			context.waitTicks(3);
			context.takeScreenshot("extra-14-mouse-tweaks-settings");
			context.setScreen(() -> null);
			sp.getServer().runCommand("clear @p");

			// --- The new screens inside a world (with item icons), at the common 1080p GUI size ---
			context.getInput().resizeWindow(1440, 810);
			context.runOnClient(mc -> {
				mc.options.guiScale().set(3);
				net.minecraft.client.Minecraft.getInstance().resizeGui();
			});
			context.waitTicks(3);
			context.setScreen(() -> new MainMenuScreen(null));
			context.waitTicks(3);
			context.takeScreenshot("extra-11-main-menu-in-world");
			context.runOnClient(mc -> MobCounterConfig.get().autofish = false);
			context.setScreen(() -> new UtilitiesScreen(null));
			context.waitTicks(3);
			context.takeScreenshot("extra-12-utilities-autofish-off");
			context.setScreen(() -> new XrayBlocksScreen(null));
			context.waitTicks(3);
			context.takeScreenshot("extra-13-xray-blocks-in-world");
			context.setScreen(() -> null);
			context.runOnClient(mc -> mc.options.guiScale().set(0));
			context.getInput().resizeWindow(854, 480);
			context.runOnClient(mc -> net.minecraft.client.Minecraft.getInstance().resizeGui());
			context.waitTicks(3);

			// --- Autofish: casting works with it on (a bite can't be faked in a test) ---
			sp.getServer().runCommand("give @p fishing_rod");
			context.waitTicks(5);
			context.runOnClient(mc -> {
				MobCounterConfig.get().autofish = true;
				mc.player.getInventory().setSelectedSlot(0);
				mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND);
			});
			context.waitTicks(10);
			check(context.computeOnClient(mc -> mc.player.fishing != null), "rod is cast with autofish on");
			context.runOnClient(mc -> MobCounterConfig.get().autofish = false);
		}
	}

	/** Puts the oak log from the inventory into the first crafting grid slot. */
	private static void logIntoGrid(net.minecraft.client.Minecraft mc) {
		var menu = mc.player.containerMenu;
		int logSlot = -1;
		for (int i = 9; i < menu.slots.size(); i++) if (menu.slots.get(i).getItem().is(Items.OAK_LOG)) logSlot = i;
		mc.gameMode.handleContainerInput(menu.containerId, logSlot, 0, ContainerInput.PICKUP, mc.player);
		mc.gameMode.handleContainerInput(menu.containerId, 1, 0, ContainerInput.PICKUP, mc.player);
	}
}
