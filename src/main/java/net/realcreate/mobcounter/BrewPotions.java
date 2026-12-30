package net.realcreate.mobcounter;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The potions {@link BrewRun} can make: the game's own ones, and the ones you put together yourself, step by step
 * ({@link MobCounterConfig#brewPotions}, for servers with their own potions, such as with mcMMO). Each is a list of
 * ingredients that go in one after the other, starting from the bottles your machine puts in the stands.
 */
final class BrewPotions {
	/** Most ingredients one after the other in one potion. */
	static final int MAX_STEPS = 12;
	/** In front of the name of one of your own potions, in {@link MobCounterConfig#brewSelected}. */
	static final String OWN = "own:";

	/** One of the game's potions; {@code longer} / {@code stronger}: redstone / glowstone works on it. */
	private record BuiltIn(String id, boolean longer, boolean stronger, List<Item> steps) {}

	/** A potion as shown in the list: its key (for the config), name and ingredients in order. */
	record Potion(String key, Component name, List<Item> steps, MobCounterConfig.@Nullable BrewPotion own) {}

	private static final List<BuiltIn> BUILT_IN = List.of(
			wart("swiftness", true, true, Items.SUGAR),
			wart("strength", true, true, Items.BLAZE_POWDER),
			wart("healing", false, true, Items.GLISTERING_MELON_SLICE),
			wart("regeneration", true, true, Items.GHAST_TEAR),
			wart("fire_resistance", true, false, Items.MAGMA_CREAM),
			wart("night_vision", true, false, Items.GOLDEN_CARROT),
			wart("invisibility", true, false, Items.GOLDEN_CARROT, Items.FERMENTED_SPIDER_EYE),
			wart("water_breathing", true, false, Items.PUFFERFISH),
			wart("leaping", true, true, Items.RABBIT_FOOT),
			wart("slow_falling", true, false, Items.PHANTOM_MEMBRANE),
			wart("turtle_master", true, true, Items.TURTLE_HELMET),
			wart("poison", true, true, Items.SPIDER_EYE),
			wart("harming", false, true, Items.SPIDER_EYE, Items.FERMENTED_SPIDER_EYE),
			wart("slowness", true, true, Items.SUGAR, Items.FERMENTED_SPIDER_EYE),
			new BuiltIn("weakness", true, false, List.of(Items.FERMENTED_SPIDER_EYE)),
			wart("wind_charged", false, false, Items.BREEZE_ROD),
			wart("weaving", false, false, Items.COBWEB),
			wart("oozing", false, false, Items.SLIME_BLOCK),
			wart("infested", false, false, Items.STONE));

	private BrewPotions() {}

	private static BuiltIn wart(String id, boolean longer, boolean stronger, Item... then) {
		List<Item> steps = new ArrayList<>();
		steps.add(Items.NETHER_WART);
		steps.addAll(List.of(then));
		return new BuiltIn(id, longer, stronger, steps);
	}

	/** The game's potions; Freezing only where it exists (since Minecraft 26.4). */
	private static List<BuiltIn> builtIn() {
		Item iceBall = item("minecraft:ice_ball");
		if (iceBall == null) return BUILT_IN;
		List<BuiltIn> out = new ArrayList<>(BUILT_IN);
		out.add(wart("freezing", true, false, iceBall));
		return out;
	}

	/** Your own potions first, then the game's, with the chosen extras (longer, splash...) added to those. */
	static List<Potion> all() {
		MobCounterConfig cfg = MobCounterConfig.get();
		List<Potion> out = new ArrayList<>();
		for (MobCounterConfig.BrewPotion p : cfg.brewPotions) out.add(own(p));
		for (BuiltIn b : builtIn()) {
			List<Item> steps = new ArrayList<>(b.steps);
			if (cfg.brewExtra == 1 && b.longer) steps.add(Items.REDSTONE);
			if (cfg.brewExtra == 2 && b.stronger) steps.add(Items.GLOWSTONE_DUST);
			if (cfg.brewThrown >= 1) steps.add(Items.GUNPOWDER);
			if (cfg.brewThrown == 2) steps.add(Items.DRAGON_BREATH);
			out.add(new Potion(b.id, Component.translatable("item.minecraft.potion.effect." + b.id), steps, null));
		}
		return out;
	}

	private static Potion own(MobCounterConfig.BrewPotion p) {
		List<Item> steps = new ArrayList<>();
		for (String id : p.steps) {
			Item item = item(id);
			if (item != null) steps.add(item);
		}
		// A step this version of the game doesn't know: better no potion than a wrong one.
		if (steps.size() != p.steps.size()) steps.clear();
		return new Potion(OWN + p.name, Component.literal(p.name), steps, p);
	}

	/** The chosen potion, or null if it's gone. */
	static @Nullable Potion selected() {
		String key = MobCounterConfig.get().brewSelected;
		for (Potion p : all()) if (p.key.equals(key)) return p;
		return null;
	}

	static @Nullable Item item(String id) {
		Identifier key = Identifier.tryParse(id);
		return key == null ? null : BuiltInRegistries.ITEM.getOptional(key).filter(i -> i != Items.AIR).orElse(null);
	}

	static String id(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).toString();
	}

	/** What you'd most likely want to put in a potion of your own: the game's ingredients, then mcMMO's. */
	static List<Item> usualIngredients() {
		List<Item> out = new ArrayList<>(List.of(Items.NETHER_WART, Items.REDSTONE, Items.GLOWSTONE_DUST, Items.GUNPOWDER, Items.DRAGON_BREATH));
		for (BuiltIn b : builtIn()) for (Item i : b.steps) if (!out.contains(i)) out.add(i);
		AutoBrew.mcmmoIngredients().stream().sorted(java.util.Comparator.comparing(BrewPotions::id)).filter(i -> !out.contains(i)).forEach(out::add);
		return out;
	}
}
