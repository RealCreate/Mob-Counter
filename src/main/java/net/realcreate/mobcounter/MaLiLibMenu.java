package net.realcreate.mobcounter;

import fi.dy.masa.malilib.gui.GuiBase;
import fi.dy.masa.malilib.registry.Registry;
import fi.dy.masa.malilib.util.data.ModInfo;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/**
 * Adds Mob Counter to the list of mods at the top right of the settings of MiniHUD, Tweakeroo, Litematica and other
 * mods that use MaLiLib. Only loaded when MaLiLib is installed.
 */
final class MaLiLibMenu {
	private MaLiLibMenu() {}

	static void register() {
		Registry.CONFIG_SCREEN.registerConfigScreenFactory(new ModInfo(MobCounterClient.MOD_ID, "Mob Counter", Doorway::new));
	}

	/**
	 * MaLiLib only takes screens of its own kind, so this empty one opens Mob Counter's settings in its place.
	 * MaLiLib also makes one each time any of its settings screens opens, just to look at its class, so making one
	 * must not do anything yet.
	 */
	private static final class Doorway extends GuiBase {
		/** The settings the player came from; Esc goes back there. */
		private final @Nullable Screen from = GameCompat.screen();

		@Override
		public void tick() {
			GameCompat.setScreen(new ConfigScreen(from));
		}
	}
}
