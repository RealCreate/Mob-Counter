package net.realcreate.mobcounter;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** Adds the settings button to Mod Menu. Only loaded when Mod Menu is installed. */
public class MobCounterModMenu implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return MainMenuScreen::new;
	}
}
