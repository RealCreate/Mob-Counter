package net.realcreate.mobcounter;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Remembers what is in the chests, barrels, shulker boxes and other containers you open, per world/server
 * and dimension, so you can search for an item later and be shown where it is.
 *
 * <p>Contents are saved when you close the container. Every second, containers in the chunks your game has
 * loaded are checked: if one isn't there any more (broken, replaced), it is forgotten. Changes made by
 * hoppers or other players can only be seen when you open the container again, so each one shows how long
 * ago it was checked.
 */
public final class ChestTracker {
	/**
	 * One remembered container. {@code pos} is its block (for a double chest: the half with the lowest
	 * position), {@code other} the second half of a double chest or null.
	 */
	public static final class Record {
		final BlockPos pos;
		@Nullable BlockPos other;
		String blockId;
		String title;
		long updated;
		List<ItemStack> items;

		Record(BlockPos pos, @Nullable BlockPos other, String blockId, String title, long updated, List<ItemStack> items) {
			this.pos = pos;
			this.other = other;
			this.blockId = blockId;
			this.title = title;
			this.updated = updated;
			this.items = items;
		}

		public BlockPos pos() {
			return pos;
		}

		public @Nullable BlockPos other() {
			return other;
		}

		public String title() {
			return title;
		}

		/** The title, or "Container" (translated) for a container without a name. */
		public String displayTitle() {
			return title.isEmpty() ? I18n.get("mobcounter.chests.container") : title;
		}

		public long updated() {
			return updated;
		}

		public List<ItemStack> items() {
			return items;
		}

		/** The block(s) as a box, for highlighting. */
		public AABB box() {
			AABB box = new AABB(pos);
			return other != null ? box.minmax(new AABB(other)) : box;
		}

		public Vec3 center() {
			return box().getCenter();
		}

		public ItemStack icon() {
			var block = BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.parse(blockId));
			return new ItemStack(block.asItem());
		}

		/** How many of this kind of item (same item, same name/enchantments) the container holds. */
		int count(ItemStack like) {
			int n = 0;
			for (ItemStack s : items) if (ItemStack.isSameItemSameComponents(s, like)) n += s.getCount();
			return n;
		}

		/** Items with equal stacks added together, most first. */
		public List<ItemStack> merged() {
			List<ItemStack> out = new ArrayList<>();
			for (ItemStack s : items) {
				ItemStack found = null;
				for (ItemStack m : out) {
					if (ItemStack.isSameItemSameComponents(m, s)) {
						found = m;
						break;
					}
				}
				if (found != null) found.grow(s.getCount());
				else out.add(s.copyWithCount(s.getCount()));
			}
			out.sort(Comparator.comparingInt(ItemStack::getCount).reversed());
			return out;
		}
	}

	/** One search result: an item, how many in total, and the containers holding it (nearest first). */
	public record ItemHit(ItemStack item, int total, List<Record> chests, boolean insideShulker) {}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final int FILE_VERSION = 1;
	/** How long after right-clicking a block a container screen may open and still belong to it. */
	private static final int OPEN_WINDOW_TICKS = 40;
	private static final int CHECK_INTERVAL = 20;
	private static final int SAVE_DELAY_TICKS = 100;

	/** Dimension id -> (position -> record) for the current world. */
	private static final Map<String, Map<Long, Record>> worlds = new HashMap<>();
	private static @Nullable String loadedKey;
	private static boolean dirty;
	private static int saveCountdown;
	private static int checkCountdown;
	/** Bumped whenever the remembered containers change (the Xaero "all chests" layer watches it). */
	static int changes;

	private static @Nullable BlockPos lastUsed;
	private static long lastUsedTime = Long.MIN_VALUE;

	/** The container screen that is open right now, and where it belongs. */
	private static @Nullable AbstractContainerScreen<?> openScreen;
	private static @Nullable BlockPos openPos;
	private static @Nullable String openDim;
	private static List<ItemStack> openItems = List.of();

	private ChestTracker() {}

	// ---------------------------------------------------------------- events

	/** Right-click on a block (client side): remember it, the container screen may follow. */
	static void onUseBlock(BlockPos pos) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) return;
		lastUsed = pos.immutable();
		lastUsedTime = client.level.getGameTime();
	}

	/** A screen opened: if it is a container we just right-clicked, start watching its contents. */
	static void onScreenOpened(Minecraft client, AbstractContainerScreen<?> screen) {
		if (!MobCounterConfig.get().chestTracker || client.level == null || screen == openScreen) return;
		if (screen instanceof InventoryScreen || screen instanceof CreativeModeInventoryScreen) return;
		if (lastUsed == null || client.level.getGameTime() - lastUsedTime > OPEN_WINDOW_TICKS) return;
		if (!(client.level.getBlockEntity(lastUsed) instanceof Container)) return;
		openScreen = screen;
		openPos = lastUsed;
		openDim = dimId(client.level);
		openItems = List.of();
		lastUsed = null;
	}

	/** The container screen closed: save what was in it. */
	static void onScreenClosed(Minecraft client, AbstractContainerScreen<?> screen) {
		if (screen != openScreen || openPos == null || client.level == null) return;
		snapshot(screen);
		if (openDim != null && openDim.equals(dimId(client.level))) {
			store(client.level, openPos, screen.getTitle().getString(), openItems);
		}
		openScreen = null;
		openPos = null;
	}

	/** Reads the container's slots (not your own inventory). */
	private static void snapshot(AbstractContainerScreen<?> screen) {
		List<ItemStack> items = new ArrayList<>();
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container instanceof Inventory) continue;
			ItemStack s = slot.getItem();
			if (!s.isEmpty()) items.add(s.copy());
		}
		openItems = items;
	}

	static void tick(Minecraft client) {
		if (client.level == null || client.player == null) return;
		String key = worldKey(client);
		if (!key.equals(loadedKey)) {
			saveNow();
			load(client, key);
		}
		if (openScreen != null && client.gui.screen() == openScreen) snapshot(openScreen);

		if (--checkCountdown <= 0) {
			checkCountdown = CHECK_INTERVAL;
			forgetMissing(client.level);
		}
		if (dirty && --saveCountdown <= 0) saveNow();
	}

	static void onDisconnect() {
		saveNow();
		worlds.clear();
		loadedKey = null;
		openScreen = null;
		openPos = null;
		lastUsed = null;
		changes++;
	}

	// ---------------------------------------------------------------- the records

	/** Remembered containers in the dimension the player is in. */
	public static Collection<Record> records(ClientLevel level) {
		Map<Long, Record> map = worlds.get(dimId(level));
		return map == null ? List.of() : map.values();
	}

	/** The record for a block (either half of a double chest), or null. */
	public static @Nullable Record find(ClientLevel level, BlockPos pos) {
		Map<Long, Record> map = worlds.get(dimId(level));
		if (map == null) return null;
		Record r = map.get(pos.asLong());
		if (r != null) return r;
		for (Record rec : map.values()) if (pos.equals(rec.other)) return rec;
		return null;
	}

	static void store(ClientLevel level, BlockPos clicked, String title, List<ItemStack> items) {
		BlockState state = level.getBlockState(clicked);
		BlockPos pos = clicked;
		BlockPos other = otherHalf(state, clicked);
		if (other != null && other.asLong() < pos.asLong()) {
			BlockPos t = pos;
			pos = other;
			other = t;
		}
		Map<Long, Record> map = worlds.computeIfAbsent(dimId(level), d -> new LinkedHashMap<>());
		// A single chest that just became a double chest: drop the old single record of the other half.
		map.remove(clicked.asLong());
		if (other != null) map.remove(other.asLong());
		String blockId = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString();
		Record r = new Record(pos.immutable(), other == null ? null : other.immutable(), blockId, title,
				System.currentTimeMillis(), new ArrayList<>(items));
		map.put(pos.asLong(), r);
		ChestHighlights.onOpened(r);
		markDirty();
	}

	private static @Nullable BlockPos otherHalf(BlockState state, BlockPos pos) {
		if (!(state.getBlock() instanceof ChestBlock) || !state.hasProperty(ChestBlock.TYPE)) return null;
		if (state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
		Direction d = ChestBlock.getConnectedDirection(state);
		return pos.relative(d);
	}

	/** Forgets containers that are no longer there, in chunks the game has loaded right now. */
	static int forgetMissing(ClientLevel level) {
		Map<Long, Record> map = worlds.get(dimId(level));
		if (map == null || map.isEmpty()) return 0;
		int removed = 0;
		var it = map.values().iterator();
		while (it.hasNext()) {
			Record r = it.next();
			if (!level.hasChunk(r.pos.getX() >> 4, r.pos.getZ() >> 4)) continue;
			BlockEntity be = level.getBlockEntity(r.pos);
			String id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(r.pos).getBlock()).toString();
			if (!(be instanceof Container) || !sameKind(id, r.blockId)) {
				it.remove();
				ChestHighlights.onRemoved(r);
				removed++;
				continue;
			}
			if (!id.equals(r.blockId)) {
				// Same container in a new state (a copper chest that oxidised or was waxed): keep it, update the icon.
				r.blockId = id;
				removed++;
			}
			if (r.other != null && level.hasChunk(r.other.getX() >> 4, r.other.getZ() >> 4)
					&& !(level.getBlockEntity(r.other) instanceof Container)) {
				r.other = null; // the other half of a double chest was broken
				removed++;
			}
		}
		if (removed > 0) markDirty();
		return removed;
	}

	/** Copper chest stages ("exposed_", "waxed_weathered_"...) are the same container. */
	private static final java.util.regex.Pattern COPPER_STAGE = java.util.regex.Pattern.compile("(waxed_)?(exposed_|weathered_|oxidized_)?");

	static boolean sameKind(String a, String b) {
		return a.equals(b) || baseId(a).equals(baseId(b));
	}

	private static String baseId(String id) {
		int colon = id.indexOf(':');
		String ns = id.substring(0, colon + 1), path = id.substring(colon + 1);
		var m = COPPER_STAGE.matcher(path);
		if (m.lookingAt() && path.substring(m.end()).startsWith("copper")) path = path.substring(m.end());
		return ns + path;
	}

	/** Forgets every container in the current world (all dimensions). */
	static void forgetAll() {
		worlds.clear();
		ChestHighlights.clear();
		markDirty();
	}

	private static void markDirty() {
		dirty = true;
		saveCountdown = SAVE_DELAY_TICKS;
		changes++;
	}

	// ---------------------------------------------------------------- search

	/**
	 * Items matching the text (by name or id, also inside shulker boxes and bundles), in containers of the
	 * current dimension. Exact name matches first, then the most common. An empty text gives every remembered
	 * item (the overview grid).
	 */
	public static List<ItemHit> search(Minecraft client, String query) {
		String q = query.trim().toLowerCase(Locale.ROOT);
		if (client.level == null || client.player == null) return List.of();
		Vec3 me = client.player.position();
		// Grouped by item kind (same item and same name/enchantments), found quickly through a hash.
		Map<Integer, List<HitBuilder>> byHash = new HashMap<>();
		List<HitBuilder> found = new ArrayList<>();
		for (Record r : records(client.level)) {
			for (ItemStack s : r.items) {
				if (matches(s, q)) add(byHash, found, s, r, false);
				ItemContainerContents inner = s.get(DataComponents.CONTAINER);
				if (inner != null) {
					inner.nonEmptyItemCopyStream().forEach(i -> {
						if (matches(i, q)) add(byHash, found, i, r, true);
					});
				}
			}
		}
		List<ItemHit> sorted = new ArrayList<>();
		for (HitBuilder h : found) {
			List<Record> chests = new ArrayList<>(h.chests);
			chests.sort(Comparator.comparingDouble(r -> r.center().distanceToSqr(me)));
			sorted.add(new ItemHit(h.item, (int) Math.min(Integer.MAX_VALUE, h.total), chests, h.insideShulker));
		}
		sorted.sort(Comparator.<ItemHit>comparingInt(h -> !q.isEmpty() && h.item().getHoverName().getString().toLowerCase(Locale.ROOT).equals(q) ? 0 : 1)
				.thenComparing(Comparator.comparingInt(ItemHit::total).reversed())
				.thenComparing(h -> h.item().getHoverName().getString()));
		return sorted;
	}

	private static boolean matches(ItemStack s, String q) {
		return q.isEmpty() || s.getHoverName().getString().toLowerCase(Locale.ROOT).contains(q)
				|| BuiltInRegistries.ITEM.getKey(s.getItem()).getPath().contains(q.replace(' ', '_'));
	}

	private static final class HitBuilder {
		final ItemStack item;
		long total;
		final java.util.LinkedHashSet<Record> chests = new java.util.LinkedHashSet<>();
		boolean insideShulker;

		HitBuilder(ItemStack item) {
			this.item = item;
		}
	}

	private static void add(Map<Integer, List<HitBuilder>> byHash, List<HitBuilder> found, ItemStack s, Record r, boolean inner) {
		List<HitBuilder> same = byHash.computeIfAbsent(ItemStack.hashItemAndComponents(s), k -> new ArrayList<>(1));
		HitBuilder hit = null;
		for (HitBuilder h : same) {
			if (ItemStack.isSameItemSameComponents(h.item, s)) {
				hit = h;
				break;
			}
		}
		if (hit == null) {
			hit = new HitBuilder(s.copyWithCount(1));
			same.add(hit);
			found.add(hit);
		}
		hit.total += s.getCount();
		hit.chests.add(r);
		hit.insideShulker |= inner;
	}

	// ---------------------------------------------------------------- saving and loading

	/** Which world/server we are in: the saves folder name in singleplayer, the address on a server. */
	static String worldKey(Minecraft client) {
		String key;
		if (client.getSingleplayerServer() != null) {
			Path root = client.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
			key = "sp_" + root.getFileName();
		} else if (client.getCurrentServer() != null) {
			key = "mp_" + client.getCurrentServer().ip.toLowerCase(Locale.ROOT);
		} else {
			key = "unknown";
		}
		return key.replaceAll("[^A-Za-z0-9._-]", "_");
	}

	static String dimId(ClientLevel level) {
		return level.dimension().identifier().toString();
	}

	static Path file(String key) {
		return FabricLoader.getInstance().getConfigDir().resolve("mobcounter").resolve("chests").resolve(key + ".json");
	}

	static void saveNow() {
		if (!dirty || loadedKey == null) return;
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) return;
		RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, client.level.registryAccess());
		JsonObject root = new JsonObject();
		root.addProperty("version", FILE_VERSION);
		JsonObject dims = new JsonObject();
		worlds.forEach((dim, map) -> {
			JsonArray list = new JsonArray();
			for (Record r : map.values()) {
				JsonObject o = new JsonObject();
				o.add("pos", posJson(r.pos));
				if (r.other != null) o.add("other", posJson(r.other));
				o.addProperty("block", r.blockId);
				o.addProperty("title", r.title);
				o.addProperty("updated", r.updated);
				JsonArray items = new JsonArray();
				for (ItemStack s : r.items) {
					ItemStack.CODEC.encodeStart(ops, s).result().ifPresent(items::add);
				}
				o.add("items", items);
				list.add(o);
			}
			dims.add(dim, list);
		});
		root.add("dimensions", dims);
		Path file = file(loadedKey);
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(root));
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			dirty = false;
		} catch (IOException e) {
			MobCounterClient.LOGGER.warn("Could not save chest tracker data to {}", file, e);
			saveCountdown = SAVE_DELAY_TICKS * 6;
		}
	}

	static void load(Minecraft client, String key) {
		worlds.clear();
		loadedKey = key;
		dirty = false;
		changes++;
		Path file = file(key);
		if (!Files.exists(file) || client.level == null) return;
		RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, client.level.registryAccess());
		try {
			JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
			JsonObject dims = root.getAsJsonObject("dimensions");
			for (String dim : dims.keySet()) {
				Map<Long, Record> map = new LinkedHashMap<>();
				for (JsonElement e : dims.getAsJsonArray(dim)) {
					try {
						JsonObject o = e.getAsJsonObject();
						BlockPos pos = posFrom(o.get("pos"));
						BlockPos other = o.has("other") ? posFrom(o.get("other")) : null;
						List<ItemStack> items = new ArrayList<>();
						for (JsonElement i : o.getAsJsonArray("items")) {
							ItemStack.CODEC.parse(ops, i).result().ifPresent(items::add);
						}
						map.put(pos.asLong(), new Record(pos, other, o.get("block").getAsString(),
								o.has("title") ? o.get("title").getAsString() : "", o.get("updated").getAsLong(), items));
					} catch (RuntimeException bad) {
						MobCounterClient.LOGGER.warn("Skipping a broken chest tracker entry in {}", file);
					}
				}
				worlds.put(dim, map);
			}
		} catch (IOException | RuntimeException e) {
			MobCounterClient.LOGGER.warn("Could not read chest tracker data from {}", file, e);
		}
	}

	private static JsonArray posJson(BlockPos p) {
		JsonArray a = new JsonArray();
		a.add(p.getX());
		a.add(p.getY());
		a.add(p.getZ());
		return a;
	}

	private static BlockPos posFrom(JsonElement e) {
		JsonArray a = e.getAsJsonArray();
		return new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
	}

	/** "5 min ago", "2 h ago", "3 days ago". */
	static String ago(long millis) {
		long s = Math.max(0, (System.currentTimeMillis() - millis) / 1000);
		if (s < 60) return I18n.get("mobcounter.ago.now");
		if (s < 3600) return I18n.get("mobcounter.ago.min", s / 60);
		if (s < 86400) return I18n.get("mobcounter.ago.hours", s / 3600);
		return I18n.get(s / 86400 == 1 ? "mobcounter.ago.day" : "mobcounter.ago.days", s / 86400);
	}
}
