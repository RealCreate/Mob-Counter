package net.realcreate.mobcounter;

import com.mojang.blaze3d.platform.InputConstants;
import fi.dy.masa.malilib.registry.Registry;
import fi.dy.masa.malilib.util.data.ModInfo;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;

/** Mob Counter in the list of mods in MiniHUD's settings. Only runs with -Pminihud. */
@SuppressWarnings("UnstableApiUsage")
public class MaLiLibGameTest implements FabricClientGameTest {
	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
		MobCounterClient.LOGGER.info("MALILIB: ok - {}", message);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!FabricLoader.getInstance().isModLoaded("minihud") || !TestFilter.runs("malilib")) return;
		context.getInput().resizeWindow(1280, 720);
		context.runOnClient(mc -> mc.options.guiScale().set(2));
		context.waitTicks(5);

		context.runOnClient(mc -> GameCompat.setScreen(Mods.settingsOf("minihud")));
		context.waitTicks(5);
		Screen minihud = context.computeOnClient(mc -> GameCompat.screen());
		int row = context.computeOnClient(mc -> Mods.names().indexOf("Mob Counter"));
		check(row >= 0, "Mob Counter is in the list of mods");

		// The list is 130 wide, 155 from the right edge and 6 from the top; every row is 18 high.
		click(context, 15);
		context.takeScreenshot("malilib-1-list");
		click(context, 6 + 18 + row * 18 + 9);
		context.takeScreenshot("malilib-2-mob-counter");
		check(context.computeOnClient(mc -> GameCompat.screen() instanceof ConfigScreen), "picking it opens Mob Counter's settings");

		context.getInput().pressKey(InputConstants.getKey("key.keyboard.escape"));
		context.waitTicks(5);
		check(context.computeOnClient(mc -> GameCompat.screen() == minihud), "Esc goes back to MiniHUD's settings");
		context.takeScreenshot("malilib-3-back");
		context.setScreen(() -> null);
	}

	/** Clicks in the list of mods, this far from the top of the window. */
	private static void click(ClientGameTestContext context, int y) {
		double[] at = context.computeOnClient(mc -> {
			double scale = mc.getWindow().getGuiScale();
			return new double[]{(mc.getWindow().getGuiScaledWidth() - 100) * scale, y * scale};
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.getKey("key.mouse.left").getValue());
		context.waitTicks(5);
	}

	/** Everything that touches MaLiLib, apart so that the tests also load without it. */
	private static final class Mods {
		static List<String> names() {
			return Registry.CONFIG_SCREEN.getAllModsWithConfigScreens().stream().map(ModInfo::modName).toList();
		}

		static Screen settingsOf(String mod) {
			return Registry.CONFIG_SCREEN.getAllModsWithConfigScreens().stream().filter(m -> m.modId().equals(mod))
					.findFirst().orElseThrow().configScreenSupplier().get();
		}
	}
}
