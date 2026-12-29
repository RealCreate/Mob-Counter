package net.realcreate.mobcounter;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;

import java.util.List;

/** Mob Counter next to the Living Seasons mod. Only runs with -PextraMods=path/to/living-seasons.jar. */
@SuppressWarnings("UnstableApiUsage")
public class LivingSeasonsGameTest implements FabricClientGameTest {
	private static final String[] MOBS = {"skyray", "void_stalker", "shardling", "endling", "guard", "dragon", "elder_dragon"};

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
		MobCounterClient.LOGGER.info("SEASONS: ok - {}", message);
	}

	private static List<String> panel(ClientGameTestContext context) {
		return context.computeOnClient(mc -> InfoPanel.describeText(mc, InfoPanel.pick(mc, 1f)));
	}

	/** Shows the panel as it is drawn: its top edge, or -1. */
	private static int panelTop(ClientGameTestContext context) {
		return context.computeOnClient(mc -> InfoPanel.lastTop);
	}

	private static int dial(ClientGameTestContext context) {
		return context.computeOnClient(mc -> LivingSeasons.dialHeight());
	}

	private static void look(TestSingleplayerContext sp, ClientGameTestContext context, int yaw, int pitch) {
		sp.getServer().runCommand("execute as @p at @p run tp @s ~ ~ ~ " + yaw + " " + pitch);
		context.waitTicks(15);
	}

	private static void summon(TestSingleplayerContext sp, String what, String at, String more) {
		sp.getServer().runCommand("execute as @p at @p run summon " + what + " " + at + " {NoAI:1b,PersistenceRequired:1b,Rotation:[180f,0f]" + more + "}");
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!LivingSeasons.LOADED || !TestFilter.runs("seasons")) return;
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(mc -> {
			mc.options.guiScale().set(2);
			MobCounterConfig.get().enabled = true;
			MobCounterConfig.get().infoPanel = true;
		});
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			var server = sp.getServer();
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamemode creative @p");
			server.runCommand("time set 6000");
			for (int i = 0; i < MOBS.length; i++) summon(sp, "livingseasons:" + MOBS[i], "~" + (-14 + i * 4) + " ~ ~14", "");
			summon(sp, "husk", "~ ~ ~4", "");
			look(sp, context, 0, 10);

			// The season dial comes down when a world is entered, and goes up again after a few seconds.
			context.takeScreenshot("seasons-1-dial-down");
			int down = dial(context);
			check(down > 0 && panelTop(context) >= down, "the panel is below the dial (" + panelTop(context) + " / " + down + ")");
			context.waitFor(mc -> LivingSeasons.dialHeight() < 50, 600);
			context.waitTicks(20);
			check(panelTop(context) >= dial(context) && panelTop(context) < 60, "the panel follows the dial up (" + panelTop(context) + ")");
			context.takeScreenshot("seasons-2-dial-up");
			// The colossus brings its own boss bar.
			summon(sp, "livingseasons:crystal_colossus", "~14 ~ ~14", "");
			server.runCommand("bossbar add mobcounter:test \"Test Boss\"");
			server.runCommand("bossbar set mobcounter:test players @a");
			context.waitTicks(20);
			int bars = context.computeOnClient(mc -> InfoPanel.bossBarsBottom(mc, mc.getWindow().getGuiScaledHeight()));
			check(bars == dial(context) + 36 && panelTop(context) >= bars, "the panel is below both boss bars (" + panelTop(context) + " / " + bars + ")");
			context.takeScreenshot("seasons-3-boss-bars");
			server.runCommand("bossbar remove mobcounter:test");

			check(context.computeOnClient(mc -> MobScanner.groups().stream().noneMatch(g -> LivingSeasons.isBoss(g.type()))),
					"the unseen elder dragon is not given away");
			server.runCommand("effect give @p livingseasons:elder_sight infinite 0 true");
			context.waitTicks(20);
			check(context.computeOnClient(mc -> MobScanner.groups().stream().anyMatch(g -> g.kind() == MobKind.HOSTILE
					&& LivingSeasons.isBoss(g.type()))), "with Elder Sight the elder dragon is counted, as hostile");
			List<String> husk = panel(context);
			check(husk != null && husk.stream().noneMatch(l -> l.startsWith("Danger")), "no danger near spawn " + husk);

			// A parchment at the left edge covers the counter, not the other way around.
			context.runOnClient(mc -> GameCompat.toasts().clear());
			context.runOnClient(mc -> showCaravan());
			context.waitTicks(20);
			context.takeScreenshot("seasons-4-parchment-over-counter");
			server.runCommand("kill @e[type=!player]");
			context.waitTicks(30);

			summon(sp, "livingseasons:dragon", "~ ~ ~5", ",kind:\"frost\",growth:0.5f");
			look(sp, context, 0, 8);
			List<String> dragon = panel(context);
			check(dragon != null && dragon.stream().anyMatch(l -> l.equals("Frost Dragon")) && dragon.stream().anyMatch(l -> l.equals("Growth: 50%")),
					"the panel shows a dragon's kind and growth " + dragon);
			context.takeScreenshot("seasons-5-dragon");
			server.runCommand("kill @e[type=!player]");
			context.waitTicks(30);

			// Most of them come only with an army or a flag, so no command can summon them.
			for (String type : new String[]{"marauder", "ally", "robber"}) {
				if (BuiltInRegistries.ENTITY_TYPE.getOptional(Identifier.fromNamespaceAndPath("livingseasons", type)).isEmpty()) continue; // an older version
				server.runOnServer(sv -> {
					var p = sv.getPlayerList().getPlayers().getFirst();
					var e = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("livingseasons", type)).create(p.level(), EntitySpawnReason.EVENT);
					e.setPos(p.getX(), p.getY(), p.getZ() + 4);
					e.setYRot(180);
					((Mob) e).setNoAi(true);
					p.level().addFreshEntity(e);
				});
				context.waitTicks(30);
				check(context.computeOnClient(mc -> MobScanner.groups().size() == 1 && MobListHud.hasHead(MobScanner.groups().getFirst().type())), type + " has a head");
				context.takeScreenshot("seasons-5-" + type);
				server.runCommand("kill @e[type=!player]");
				context.waitTicks(25);
			}
			server.runCommand("effect clear @p");
			server.runOnServer(sv -> {
				var p = sv.getPlayerList().getPlayers().getFirst();
				var e = (TamableAnimal) BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("livingseasons", "elder_dragon")).create(p.level(), EntitySpawnReason.EVENT);
				e.setPos(p.getX(), p.getY(), p.getZ() + 14);
				e.setNoAi(true);
				e.tame(p);
				p.level().addFreshEntity(e);
			});
			context.waitTicks(40);
			check(context.computeOnClient(mc -> MobScanner.groups().stream().anyMatch(g -> LivingSeasons.isBoss(g.type()) && g.kind() == MobKind.PASSIVE)), "a tame elder dragon is counted, as friendly");
			context.takeScreenshot("seasons-5-own-elder");
			server.runCommand("kill @e[type=!player]");
			context.waitTicks(25);

			// Heads of a hatchling, a grown dragon and an old one (the counter shows the nearest).
			String[] ages = {"0f", "1f", "3f"};
			for (String age : ages) {
				summon(sp, "livingseasons:dragon", "~ ~ ~14", ",kind:\"ember\",growth:" + age);
				context.waitTicks(20);
				context.takeScreenshot("seasons-5-dragon-" + age);
				server.runCommand("kill @e[type=!player]");
				context.waitTicks(25);
			}

			// Crops in winter.
			server.runCommand("season set winter 4");
			server.runCommand("execute as @p at @p run setblock ~ ~-1 ~2 farmland");
			server.runCommand("execute as @p at @p run setblock ~ ~ ~2 wheat[age=3]");
			look(sp, context, 0, 35);
			context.waitTicks(20);
			List<String> wheat = panel(context);
			check(wheat != null && wheat.contains("Too cold to grow"), "wheat in winter " + wheat);
			context.takeScreenshot("seasons-6-wheat-in-winter");

			// Which danger it is at 3000 blocks depends on the settings of Living Seasons.
			server.runCommand("execute as @p at @p run tp @s ~3000 ~ ~");
			server.runCommand("season set fall 5");
			context.waitTicks(60);
			summon(sp, "husk", "~ ~ ~4", "");
			look(sp, context, 0, 10);
			List<String> far = panel(context);
			check(far != null && far.stream().anyMatch(l -> l.startsWith("Danger ")), "danger far from spawn " + far);
			context.takeScreenshot("seasons-7-danger");

			// Both mods change how the world is drawn: X-ray over the leaves of the season.
			context.runOnClient(mc -> {
				MobCounterConfig.get().xray = true;
				Xray.changed();
			});
			context.waitTicks(40);
			context.takeScreenshot("seasons-8-xray");
			context.runOnClient(mc -> {
				MobCounterConfig.get().xray = false;
				Xray.changed();
			});
		}
	}

	private static void showCaravan() {
		try {
			Class<?> news = Class.forName("net.livingseasons.caravans.CaravanNews");
			Object[] arguments = new Object[news.getRecordComponents().length];
			for (int i = 0; i < arguments.length; i++) {
				Class<?> type = news.getRecordComponents()[i].getType();
				arguments[i] = type.isEnum() ? type.getEnumConstants()[0] : type == String.class ? "Testing" : null;
			}
			Object card = news.getDeclaredConstructors()[0].newInstance(arguments);
			Class.forName("net.livingseasons.client.villagers.VillageCard").getMethod("show", news).invoke(null, card);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}
}
