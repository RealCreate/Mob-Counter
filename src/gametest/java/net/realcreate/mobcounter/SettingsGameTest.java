package net.realcreate.mobcounter;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Every setting can be changed, and changed again later: each row of the settings screen is used with the mouse and
 * keyboard like a player does, closing and opening the screen in between.
 * Results are logged as "SETTINGS:". Run alone with -Ptests=settings.
 */
@SuppressWarnings("UnstableApiUsage")
public class SettingsGameTest implements FabricClientGameTest {
	private static final String LEFT = "key.mouse.left", RIGHT = "key.mouse.right";

	private static void log(String s) {
		MobCounterClient.LOGGER.info("SETTINGS: {}", s);
	}

	private static void check(boolean ok, String message) {
		if (!ok) throw new AssertionError(message);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!TestFilter.runs("settings")) return;
		String before = context.computeOnClient(mc -> config());
		List<String> keysBefore = context.computeOnClient(mc -> Settings.all().stream().filter(s -> s.key() != null)
				.map(s -> s.key().saveString()).toList());
		context.runOnClient(mc -> {
			try {
				java.nio.file.Files.deleteIfExists(MobCounterConfig.file());
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
			MobCounterConfig.load();
		});
		try (TestSingleplayerContext sp = context.worldBuilder().create()) {
			TestWorld.waitForChunks(sp);
			context.runOnClient(mc -> {
				// Everything on, so nothing is greyed out because of another setting.
				for (Field f : MobCounterConfig.class.getDeclaredFields()) {
					if (f.getType() != boolean.class || Modifier.isStatic(f.getModifiers()) || f.getName().endsWith("Hold")) continue;
					try {
						f.setAccessible(true);
						f.set(MobCounterConfig.get(), true);
					} catch (IllegalAccessException e) {
						throw new IllegalStateException(e);
					}
				}
				MobCounterConfig.get().autoclickAttackMode = AutoClicker.SPAM;
			});
			List<Setting> all = context.computeOnClient(mc -> List.copyOf(Settings.all()));
			int values = 0, keys = 0;
			List<String> greyed = new ArrayList<>();
			for (Setting s : all) {
				if (s.key() != null) {
					rebind(context, s);
					keys++;
				}
				if (!hasValue(s)) continue;
				if (!context.computeOnClient(mc -> s.usable())) {
					greyed.add(s.id);
					continue;
				}
				changeTwice(context, s);
				values++;
			}
			log("ok - " + values + " values and " + keys + " keys can be changed again and again; greyed out: " + greyed);
			check(values > 100 && keys > 30, "the test found the settings (" + values + ", " + keys + ")");
			check(greyed.stream().allMatch(id -> id.startsWith("xray_seed") || id.equals("chest_xaero")),
					"only seed ores (26.3 and newer) and Xaero's waypoints (without that mod) may be greyed out with everything on: " + greyed);

			// The autoclicker's numbers also while it is running.
			context.setScreen(() -> null);
			context.runOnClient(mc -> AutoClicker.toggle(mc));
			for (Setting s : all) if (s.id.startsWith("autoclick_") && s.id.endsWith("_delay")) changeTwice(context, s);
			context.runOnClient(mc -> {
				check(AutoClicker.running(), "the autoclicker kept running");
				AutoClicker.stop(mc);
			});
			log("ok - the autoclicker's numbers can be changed while it runs");

			leavingTheBox(context, byId(all, "autoclick_use_delay"));
			colourPicker(context, byId(all, "chest_colour"));
			context.setScreen(() -> null);
			TestWorld.beforeClosing(context);
		}
		context.runOnClient(mc -> {
			int i = 0;
			for (Setting s : Settings.all()) if (s.key() != null) s.key().setKey(InputConstants.getKey(keysBefore.get(i++)));
			KeyMapping.resetMapping();
			mc.options.save();
			try {
				java.nio.file.Files.writeString(MobCounterConfig.file(), before);
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
			MobCounterConfig.load();
		});
	}

	/** Uses the control four times, opening the screen afresh each time; every time the value must change and be saved. */
	private static void changeTwice(ClientGameTestContext context, Setting s) {
		open(context, s);
		boolean number = context.computeOnClient(mc -> controls(s).getFirst() instanceof EditBox);
		boolean colour = context.computeOnClient(mc -> controls(s).getLast() instanceof EditBox) && !number;
		String[] typed = colour ? new String[]{"#112233", "#44556680", "#778899"} : numbers(s);
		for (int i = 0; i < (number || colour ? typed.length : 4); i++) {
			open(context, s);
			String was = context.computeOnClient(mc -> config());
			if (number || colour) {
				click(context, 0.5, w -> w instanceof EditBox && controls(s).contains(w), LEFT);
				context.getInput().typeChars(typed[i]);
				String shown = context.computeOnClient(mc -> box(s).getValue());
				check(shown.equals(typed[i]), s.id + ": typing " + typed[i] + " replaces the old value (got " + shown + ")");
			} else {
				// Two steps on, two steps back (right-click): ends where it began.
				boolean back = i >= 2 && context.computeOnClient(mc -> !isToggle(s));
				click(context, 0.5, w -> controls(s).getFirst() == w, back ? RIGHT : LEFT);
			}
			String now = context.computeOnClient(mc -> config());
			check(!now.equals(was), s.id + " changes the " + (i + 1) + ". time");
			context.runOnClient(mc -> {
				MobCounterConfig.load();
				check(config().equals(now), s.id + " is saved");
			});
			if (number || colour) {
				String want = typed[i];
				open(context, s);
				String shown = context.computeOnClient(mc -> box(s).getValue());
				check(shown.equals(want), s.id + " shows " + want + " when opened again (got " + shown + ")");
			}
		}
		if (number) {
			click(context, 0.5, w -> w.getMessage().getString().equals("↔") && controls(s).contains(w), LEFT);
			for (double at : new double[]{0.85, 0.15, 0.85}) {
				String was = context.computeOnClient(mc -> config());
				click(context, at, w -> w instanceof Setting.Slider && controls(s).contains(w), LEFT);
				check(!context.computeOnClient(mc -> config()).equals(was), s.id + ": the slider changes it again");
				open(context, s);
			}
			click(context, 0.5, w -> w.getMessage().getString().equals("#") && controls(s).contains(w), LEFT);
		}
	}

	private static String[] numbers(Setting s) {
		return switch (s.id) {
			case "esp_line_width" -> new String[]{"3", "1", "2"};
			case "info_size" -> new String[]{"85", "120", "50"};
			case "chest_highlight" -> new String[]{"120", "15", "600"};
			default -> new String[]{"12", "7", "40"};
		};
	}

	private static void rebind(ClientGameTestContext context, Setting s) {
		for (String key : new String[]{"key.keyboard.j", "key.keyboard.k", "key.keyboard.u"}) {
			open(context, s);
			String shown = context.computeOnClient(mc -> KeyCombos.describe(s.key()).getString());
			click(context, 0.5, w -> w instanceof Button && !controls(s).contains(w) && widgets(s).contains(w)
					&& w.getMessage().getString().equals(s.key().isUnbound() ? "NONE" : shown), LEFT);
			context.getInput().pressKey(InputConstants.getKey(key));
			String now = context.computeOnClient(mc -> s.key().saveString());
			check(now.equals(key), s.id + ": the key can be changed to " + key + " (got " + now + ")");
		}
	}

	/** Too high: the highest. Nothing or nonsense: the old number comes back. A second click puts the cursor somewhere. */
	private static void leavingTheBox(ClientGameTestContext context, Setting s) {
		open(context, s);
		for (String[] t : new String[][]{{"12", "12"}, {"100", "40"}, {"0", "1"}, {"9", "9"}, {"x", "9"}}) {
			click(context, 0.5, w -> w == box(s), LEFT);
			context.getInput().typeChars(t[0]);
			click(context, 0.5, w -> w instanceof EditBox && w != box(s), LEFT);
			String shown = context.computeOnClient(mc -> box(s).getValue() + "/" + MobCounterConfig.get().autoclickUseDelay);
			check(shown.equals(t[1] + "/" + t[1]), "typing " + t[0] + " and leaving the box gives " + t[1] + " (got " + shown + ")");
		}
		click(context, 0.5, w -> w == box(s), LEFT);
		context.waitTicks(10); // not a double click
		click(context, 0.5, w -> w == box(s), LEFT);
		check(context.computeOnClient(mc -> box(s).getHighlighted().isEmpty()), "a second click puts the cursor in the number");
		log("ok - leaving a number box shows the number in use");
	}

	private static void colourPicker(ClientGameTestContext context, Setting s) {
		for (String c : new String[]{"#123456", "#654321", "#ABCDEF"}) {
			open(context, s);
			click(context, 0.5, w -> controls(s).getFirst() == w, LEFT);
			click(context, 0.5, w -> w instanceof EditBox, LEFT);
			context.getInput().typeChars(c);
			context.clickScreenButton("gui.done");
			String now = context.computeOnClient(mc -> MobCounterConfig.get().chestHighlightColor);
			check(now.equals(c), "the colour picker changes the colour to " + c + " (got " + now + ")");
		}
		log("ok - colours can be changed again in the colour picker");
	}

	// ---------------------------------------------------------------- helpers

	/** Opens the settings with only the rows that match this setting's name, scrolled until its row is in view. */
	private static void open(ClientGameTestContext context, Setting s) {
		context.setScreen(() -> new ConfigScreen(null, s.tab, s.name().getString()));
		context.runOnClient(mc -> {
			for (int i = 0; i < 20 && row(s) == null; i++) GameCompat.screen().mouseScrolled(100, 200, 0, -1);
			check(row(s) != null, s.id + " is in the list");
		});
	}

	private static void click(ClientGameTestContext context, double across, Predicate<AbstractWidget> which, String button) {
		double[] at = context.computeOnClient(mc -> {
			for (GuiEventListener l : GameCompat.screen().children()) {
				if (!(l instanceof AbstractWidget w) || !which.test(w)) continue;
				double scale = mc.getWindow().getGuiScale();
				return new double[]{(w.getX() + w.getWidth() * across) * scale, (w.getY() + w.getHeight() / 2.0) * scale};
			}
			throw new AssertionError("nothing to click on in " + GameCompat.screen());
		});
		context.getInput().setCursorPos(at[0], at[1]);
		context.getInput().pressMouse(InputConstants.getKey(button).getValue()); // another number from 26.3
	}

	private static EditBox box(Setting s) {
		for (AbstractWidget w : controls(s)) if (w instanceof EditBox b) return b;
		throw new AssertionError(s.id + " has no text box");
	}

	private static boolean isToggle(Setting s) {
		String text = controls(s).getFirst().getMessage().getString();
		return text.equals("true") || text.equals("false");
	}

	private static List<AbstractWidget> controls(Setting s) {
		return get(row(s), "controls");
	}

	private static List<AbstractWidget> widgets(Setting s) {
		return get(row(s), "widgets");
	}

	private static Object row(Setting s) {
		List<Object> rows = get(GameCompat.screen(), "rows");
		for (Object r : rows) if (get(r, "setting") == s) return r;
		return null;
	}

	private static boolean hasValue(Setting s) {
		return get(s, "hasValue");
	}

	private static Setting byId(List<Setting> all, String id) {
		return all.stream().filter(s -> s.id.equals(id)).findFirst().orElseThrow();
	}

	@SuppressWarnings("unchecked")
	private static <T> T get(Object from, String field) {
		try {
			Field f = from.getClass().getDeclaredField(field);
			f.setAccessible(true);
			return (T) f.get(from);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/** All settings as JSON (the saved profiles hold them once more). */
	private static String config() {
		JsonObject json = new Gson().toJsonTree(MobCounterConfig.get()).getAsJsonObject();
		json.remove("profiles");
		return json.toString();
	}
}
