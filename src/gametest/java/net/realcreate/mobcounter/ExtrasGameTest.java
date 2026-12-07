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
			context.runOnClient(Freecam::toggle);
			check(context.computeOnClient(mc -> !Freecam.active() && mc.player.input instanceof KeyboardInput), "freecam off gives the player its keys back");
			context.getInput().holdKeyFor(o -> o.keyUp, 10);
			double[] walked = context.computeOnClient(mc -> new double[]{mc.player.getX(), mc.player.getZ()});
			check(walked[1] - after[1] > 0.5, "the player walks again after freecam");

			// --- Quickcraft: logs into the grid while Ctrl is held -> planks land in the inventory ---
			sp.getServer().runCommand("clear @p");
			sp.getServer().runCommand("give @p oak_log 1");
			context.waitTicks(5);
			context.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
			context.waitTicks(5);
			context.getInput().holdControl();
			context.runOnClient(mc -> {
				var menu = mc.player.containerMenu;
				int logSlot = -1;
				for (int i = 9; i < menu.slots.size(); i++) if (menu.slots.get(i).getItem().is(Items.OAK_LOG)) logSlot = i;
				mc.gameMode.handleContainerInput(menu.containerId, logSlot, 0, ContainerInput.PICKUP, mc.player);
				mc.gameMode.handleContainerInput(menu.containerId, 1, 0, ContainerInput.PICKUP, mc.player);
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
			context.takeScreenshot("extra-10-macro-chat");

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
}
