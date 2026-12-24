package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Part of the client game test: screenshots of the info panel (hearts, horse stats, tool icon, chest contents,
 * fading out) and of the chest tracker's all-items screen with big counts. Results are logged as "PANEL:".
 */
@SuppressWarnings("UnstableApiUsage")
public final class PanelShots {
	private PanelShots() {}

	private static void log(String s) {
		MobCounterClient.LOGGER.info("PANEL: {}", s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
		log("ok - " + message);
	}

	private static List<String> panel(ClientGameTestContext context) {
		return context.computeOnClient(mc -> InfoPanel.describeText(mc, InfoPanel.pick(mc, 1f)));
	}

	public static void run(ClientGameTestContext context, TestSingleplayerContext sp) {
		sp.getServer().runCommand("time set 6000");
		sp.getServer().runCommand("gamerule spawn_mobs false");
		context.runOnClient(mc -> MobCounterConfig.get().infoPanel = true);

		// --- Mobs: hearts, a big mob with numbers, a horse with coloured stats ---
		sp.getServer().runCommand("execute as @p at @p run summon cow ~ ~ ~4 {NoAI:1b,PersistenceRequired:1b,Tags:[\"panel\"],Health:7f}");
		sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ 0 15");
		context.waitTicks(20);
		List<String> cow = panel(context);
		log("cow: " + cow);
		check(cow != null && cow.stream().anyMatch(l -> l.startsWith("❤ 7 / 10")), "cow shows its health");
		context.takeScreenshot("panel-1-cow-hearts");

		// Look away: still shown for a moment (150 ms), then fades out.
		sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ 0 -80");
		context.waitTick();
		context.takeScreenshot("panel-2-just-looked-away-still-shown");
		context.waitTicks(10);
		context.takeScreenshot("panel-3-faded-out");

		// --- Boss bars: the panel moves below them, hides, or draws on top; then size and position ---
		sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ 0 15");
		sp.getServer().runCommand("bossbar add mobcounter:test \"Test Boss\"");
		sp.getServer().runCommand("bossbar set mobcounter:test players @a");
		context.waitTicks(10);
		int bossBottom = context.computeOnClient(mc -> InfoPanel.bossBarsBottom(mc, mc.getWindow().getGuiScaledHeight()));
		check(bossBottom == 17, "one boss bar ends at y 17 (" + bossBottom + ")");
		context.takeScreenshot("panel-boss-1-moved-below");
		context.runOnClient(mc -> MobCounterConfig.get().infoBossBar = MobCounterConfig.BOSS_HIDE);
		context.waitTicks(10);
		context.takeScreenshot("panel-boss-2-hidden");
		context.runOnClient(mc -> MobCounterConfig.get().infoBossBar = MobCounterConfig.BOSS_OVER);
		context.waitTicks(10);
		context.takeScreenshot("panel-boss-3-on-top");
		sp.getServer().runCommand("bossbar add mobcounter:test2 \"Second Boss\"");
		sp.getServer().runCommand("bossbar set mobcounter:test2 players @a");
		context.runOnClient(mc -> MobCounterConfig.get().infoBossBar = MobCounterConfig.BOSS_BELOW);
		context.waitTicks(10);
		context.takeScreenshot("panel-boss-4-below-two-bars");
		sp.getServer().runCommand("bossbar remove mobcounter:test");
		sp.getServer().runCommand("bossbar remove mobcounter:test2");
		context.runOnClient(mc -> MobCounterConfig.get().infoScale = 1.5f);
		context.waitTicks(10);
		context.takeScreenshot("panel-size-150");
		context.runOnClient(mc -> MobCounterConfig.get().infoScale = 0.5f);
		context.waitTicks(10);
		context.takeScreenshot("panel-size-50");
		// In-between sizes are drawn smoothly (not jagged).
		context.runOnClient(mc -> MobCounterConfig.get().infoScale = 1.15f);
		context.waitTicks(10);
		context.takeScreenshot("panel-size-115");
		context.runOnClient(mc -> MobCounterConfig.get().infoScale = 0.85f);
		context.waitTicks(10);
		context.takeScreenshot("panel-size-85");
		context.runOnClient(mc -> {
			MobCounterConfig.get().infoScale = 1.0f;
			MobCounterConfig.get().infoX = 1.0f;
			MobCounterConfig.get().infoY = 1.0f;
		});
		context.waitTicks(10);
		context.takeScreenshot("panel-moved-bottom-right");
		context.runOnClient(mc -> {
			MobCounterConfig.get().infoX = 0.5f;
			MobCounterConfig.get().infoY = 0f;
		});
		context.setScreen(() -> new ConfigScreen(null, ConfigScreen.Tab.INFO));
		context.waitTicks(3);
		context.takeScreenshot("panel-settings-screen");
		context.setScreen(() -> new HudPositionScreen(null, true));
		context.waitTicks(3);
		context.takeScreenshot("panel-move-screen");
		context.setScreen(() -> null);
		context.waitTicks(3);
		sp.getServer().runCommand("kill @e[tag=panel]");

		sp.getServer().runCommand("execute as @p at @p run summon iron_golem ~ ~ ~4 {NoAI:1b,PersistenceRequired:1b,Tags:[\"panel\"]}");
		sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ 0 0");
		context.waitTicks(20);
		context.takeScreenshot("panel-4-iron-golem-compact-health");
		sp.getServer().runCommand("kill @e[tag=panel]");

		sp.getServer().runCommand("execute as @p at @p run summon horse ~ ~ ~4 {NoAI:1b,PersistenceRequired:1b,Tags:[\"panel\"],Tame:1b,"
				+ "attributes:[{id:\"minecraft:movement_speed\",base:0.33d},{id:\"minecraft:jump_strength\",base:0.55d}]}");
		sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ 0 10");
		context.waitTicks(20);
		List<String> horse = panel(context);
		log("horse: " + horse);
		check(horse != null && horse.contains("Speed 13.9 m/s · Jump 1.9 m"), "horse speed in m/s and jump in m");
		context.takeScreenshot("panel-5-horse-stats");
		sp.getServer().runCommand("kill @e[tag=panel]");

		// --- Blocks: tool icon with a cross (empty hand) and a tick (iron pickaxe) ---
		sp.getServer().runCommand("execute as @p at @p run setblock ~ ~ ~2 stone");
		sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ 0 30");
		context.waitTicks(10);
		context.takeScreenshot("panel-6-stone-needs-pickaxe");
		sp.getServer().runCommand("item replace entity @p weapon.mainhand with iron_pickaxe");
		sp.getServer().runCommand("execute as @p at @p run setblock ~ ~ ~2 diamond_ore");
		context.waitTicks(10);
		context.takeScreenshot("panel-7-diamond-ore-with-iron-pickaxe");
		sp.getServer().runCommand("item replace entity @p weapon.mainhand with air");
		sp.getServer().runCommand("execute as @p at @p run setblock ~ ~ ~2 air");

		// --- Chests: lots of cobblestone (7096 in all), and one chest with many kinds of items ---
		BlockPos me = context.computeOnClient(mc -> mc.player.blockPosition());
		String[] kinds = {"diamond", "iron_ingot", "gold_ingot", "emerald", "redstone", "lapis_lazuli", "coal", "copper_ingot",
				"oak_log", "birch_log", "spruce_log", "torch", "bread", "apple", "arrow", "bone", "string", "gunpowder",
				"ender_pearl", "glass", "sand", "gravel"};
		StringBuilder mixed = new StringBuilder();
		for (int i = 0; i < kinds.length; i++) {
			if (i > 0) mixed.append(',');
			int count = kinds[i].equals("ender_pearl") ? 12 : 1 + (i * 7) % 64;
			mixed.append("{Slot:").append(i).append("b,id:\"minecraft:").append(kinds[i]).append("\",count:").append(count).append('}');
		}
		BlockPos mixedChest = me.offset(0, 0, 2);
		List<BlockPos> cobble = List.of(me.offset(-2, 0, 2), me.offset(2, 0, 2), me.offset(-2, 0, -2), me.offset(2, 0, -2));
		sp.getServer().runCommand("setblock " + xyz(mixedChest) + " chest[facing=north]{Items:[" + mixed + "]}");
		int[] fill = {27, 27, 27, 27};
		for (int c = 0; c < cobble.size(); c++) {
			StringBuilder items = new StringBuilder();
			for (int i = 0; i < fill[c]; i++) {
				if (i > 0) items.append(',');
				items.append("{Slot:").append(i).append("b,id:\"minecraft:cobblestone\",count:64}");
			}
			// The last chest also has 184 more and some iron, for a total of 7096 cobblestone.
			if (c == cobble.size() - 1) items.setLength(0);
			if (c == cobble.size() - 1) {
				for (int i = 0; i < 26; i++) items.append(i > 0 ? "," : "").append("{Slot:").append(i).append("b,id:\"minecraft:cobblestone\",count:64}");
				items.append(",{Slot:26b,id:\"minecraft:iron_ingot\",count:40}");
			}
			sp.getServer().runCommand("setblock " + xyz(cobble.get(c)) + " chest{Items:[" + items + "]}");
		}
		sp.getServer().runCommand("setblock " + xyz(me.offset(0, 0, -2)) + " barrel{Items:[{Slot:0b,id:\"minecraft:cobblestone\",count:64},"
				+ "{Slot:1b,id:\"minecraft:cobblestone\",count:64},{Slot:2b,id:\"minecraft:cobblestone\",count:64},{Slot:3b,id:\"minecraft:cobblestone\",count:56},{Slot:4b,id:\"minecraft:iron_ingot\",count:64}]}");
		context.waitTicks(10);
		open(context, mixedChest);
		for (BlockPos p : cobble) open(context, p);
		open(context, me.offset(0, 0, -2));
		List<ChestTracker.ItemHit> all = context.computeOnClient(mc -> ChestTracker.search(mc, ""));
		log("overview: " + all.size() + " kinds, first " + (all.isEmpty() ? "-" : all.getFirst().item() + " " + all.getFirst().total()));
		check(!all.isEmpty() && all.getFirst().total() == 7096 && all.getFirst().item().getItem() == net.minecraft.world.item.Items.COBBLESTONE,
				"all-items overview: cobblestone first with 7096");

		sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ 0 35");
		context.waitTicks(10);
		// No "advancement made" pop-ups over the screenshots.
		context.runOnClient(mc -> GameCompat.toasts().clear());
		List<String> chestInfo = panel(context);
		log("mixed chest: " + chestInfo);
		context.takeScreenshot("panel-8-chest-contents-as-icons");
		// Item icons at an in-between size are drawn smoothly too.
		context.runOnClient(mc -> MobCounterConfig.get().infoScale = 1.15f);
		context.waitTicks(10);
		context.takeScreenshot("panel-8b-chest-contents-115");
		context.runOnClient(mc -> MobCounterConfig.get().infoScale = 1.0f);
		context.waitTicks(10);
		sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ 180 35");
		context.waitTicks(10);
		context.takeScreenshot("panel-9-barrel-contents");

		// --- The chest tracker screen: all items, search, containers, settings ---
		context.setScreen(() -> new ChestSearchScreen(null));
		context.runOnClient(mc -> {
			ChestSearchScreen s = (ChestSearchScreen) GameCompat.screen();
			s.showTab(0);
		});
		context.waitTicks(3);
		context.runOnClient(mc -> {
			ChestSearchScreen s = (ChestSearchScreen) GameCompat.screen();
			s.searchFor("");
		});
		context.waitTicks(3);
		// Hover over the first item for its tooltip.
		double[] at = context.computeOnClient(mc -> {
			ChestSearchScreen s = (ChestSearchScreen) GameCompat.screen();
			int[] p = s.firstCell();
			double scale = mc.getWindow().getGuiScale();
			return new double[]{(p[0] + 8) * scale, (p[1] + 8) * scale};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(3);
		context.takeScreenshot("chests-1-all-items");
		context.getInput().setCursorPos(2, 2);
		context.runOnClient(mc -> ((ChestSearchScreen) GameCompat.screen()).searchFor("ingot"));
		context.waitTicks(3);
		context.takeScreenshot("chests-2-search-ingot");
		context.runOnClient(mc -> ((ChestSearchScreen) GameCompat.screen()).showTab(1));
		context.waitTicks(3);
		context.takeScreenshot("chests-3-containers-tab");
		context.runOnClient(mc -> ((ChestSearchScreen) GameCompat.screen()).showTab(2));
		context.waitTicks(3);
		context.takeScreenshot("chests-4-settings-tab");
		check(context.computeOnClient(mc -> GameCompat.screen() instanceof ConfigScreen), "the chest tracker's settings tab opens the settings");
		context.runOnClient(mc -> GameCompat.screen().onClose());
		context.waitTicks(2);
		context.runOnClient(mc -> ((ChestSearchScreen) GameCompat.screen()).showTab(0));
		context.waitTicks(2);
		context.runOnClient(mc -> ((ChestSearchScreen) GameCompat.screen()).searchAndPick("cobble"));
		context.waitTicks(5);
		check(context.computeOnClient(mc -> ChestHighlights.entries().size() == 5), "clicking cobblestone highlights all 5 containers with it");
		sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~2 ~-6 0 20");
		context.waitTicks(10);
		context.takeScreenshot("chests-5-cobblestone-highlighted");

		// Clean up for the rest of the test.
		context.runOnClient(mc -> {
			ChestHighlights.clear();
			ChestTracker.forgetAll();
			ChestSearchScreen.resetForTest();
		});
		sp.getServer().runCommand("tp @p " + xyz(me));
		for (BlockPos p : cobble) sp.getServer().runCommand("setblock " + xyz(p) + " air");
		sp.getServer().runCommand("setblock " + xyz(mixedChest) + " air");
		sp.getServer().runCommand("setblock " + xyz(me.offset(0, 0, -2)) + " air");
		sp.getServer().runCommand("kill @e[type=item]");
		context.waitTicks(5);
	}

	/** Right-clicks a container like the player would, waits for its screen, then closes it (so it is remembered). */
	private static void open(ClientGameTestContext context, BlockPos pos) {
		context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
				new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
		try {
			context.waitFor(mc -> GameCompat.screen() instanceof AbstractContainerScreen<?>, 100);
		} catch (Throwable t) {
			log("could not open " + pos + ": screen " + context.computeOnClient(mc -> String.valueOf(GameCompat.screen()))
					+ ", block " + context.computeOnClient(mc -> mc.level.getBlockState(pos).toString()));
			context.takeScreenshot("debug-open-failed");
			throw t;
		}
		context.waitTicks(3);
		context.getInput().pressKey(InputConstants.getKey("key.keyboard.escape"));
		context.waitFor(mc -> GameCompat.screen() == null, 100);
		context.waitTicks(2);
	}

	private static String xyz(BlockPos p) {
		return p.getX() + " " + p.getY() + " " + p.getZ();
	}
}
