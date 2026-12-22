package net.realcreate.mobcounter;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonWriter;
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
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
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

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Remembers what is in the chests, barrels, shulker boxes and other containers you open, per world/server
 * and dimension, so you can search for an item later and be shown where it is.
 *
 * <p>Contents are saved when you close the container. Every second, the containers near you are checked: one
 * that is surely gone (broken, replaced) is forgotten; everything else stays remembered. Changes made by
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
		/** Dimension id, e.g. "minecraft:the_nether". */
		final String dim;
		@Nullable BlockPos other;
		String blockId;
		String title;
		long updated;
		/** Never changed once the record exists (the list and its stacks): the save thread reads them too. */
		final List<ItemStack> items;
		/** The registries the items belong to, needed to write them (a proxy can send new ones on a server switch). */
		final RegistryAccess registries;
		/** Saved items this game can't read (kept unchanged in the file). */
		List<JsonElement> unreadable = List.of();
		/** How many checks in a row found the container missing (it is forgotten only after several). */
		int missing, otherMissing;

		Record(BlockPos pos, String dim, @Nullable BlockPos other, String blockId, String title, long updated, List<ItemStack> items, RegistryAccess registries) {
			this.pos = pos;
			this.dim = dim;
			this.other = other;
			this.blockId = blockId;
			this.title = title;
			this.updated = updated;
			this.items = items;
			this.registries = registries;
		}

		public BlockPos pos() {
			return pos;
		}

		public String dim() {
			return dim;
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

	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
	private static final int FILE_VERSION = 1;
	/** How long after right-clicking a block a container screen may open and still belong to it. */
	private static final int OPEN_WINDOW_TICKS = 40;
	private static final int CHECK_INTERVAL = 20;
	/** Changes are collected this long (30 s) before they are saved. */
	private static final int SAVE_INTERVAL_TICKS = 600;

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
		if (openScreen != null && GameCompat.screen() == openScreen) snapshot(openScreen);

		if (--checkCountdown <= 0) {
			checkCountdown = CHECK_INTERVAL;
			if (!legacyChecked || legacy == null || !legacy.isEmpty()) {
				legacyChecked = true;
				adoptLegacy(client.level, false);
			}
			forgetMissing(client.level);
		}
		if (dirty && --saveCountdown <= 0 && !saving(loadedKey)) saveNow();
	}

	static void onDisconnect() {
		Minecraft client = Minecraft.getInstance();
		if (!client.isSameThread()) {
			// A dropped connection can be reported on the network thread; the records belong to the game thread.
			client.execute(ChestTracker::onDisconnect);
			return;
		}
		saveNow();
		worlds.clear();
		loadedKey = null;
		legacy = null;
		openScreen = null;
		openPos = null;
		lastUsed = null;
		changes++;
	}

	/** The game is closing: save, and wait until everything is on disk (the save thread ends with the game). */
	static void onStopping() {
		stopping = true;
		saveNow();
		flush();
	}

	// ---------------------------------------------------------------- the records

	/** Remembered containers in the dimension the player is in. */
	public static Collection<Record> records(ClientLevel level) {
		Map<Long, Record> map = worlds.get(dimId(level));
		return map == null ? List.of() : map.values();
	}

	/** Remembered containers in every dimension of the current world. */
	public static List<Record> allRecords() {
		List<Record> all = new ArrayList<>();
		for (Map<Long, Record> map : worlds.values()) all.addAll(map.values());
		return all;
	}

	/** A dimension's name for the screen: "Overworld", "The Nether", "The End", or the id made readable. */
	static Component dimName(String dim) {
		return switch (dim) {
			case "minecraft:overworld" -> Component.translatable("mobcounter.dim.overworld");
			case "minecraft:the_nether" -> Component.translatable("mobcounter.dim.the_nether");
			case "minecraft:the_end" -> Component.translatable("mobcounter.dim.the_end");
			default -> {
				String path = dim.substring(dim.indexOf(':') + 1).replace('_', ' ');
				yield Component.literal(path.isEmpty() ? dim : Character.toUpperCase(path.charAt(0)) + path.substring(1));
			}
		};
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
		Record r = new Record(pos.immutable(), dimId(level), other == null ? null : other.immutable(), blockId, title,
				System.currentTimeMillis(), List.copyOf(items), level.registryAccess());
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

	/**
	 * A container is only forgotten when it is surely gone: you are near it (so its chunk and block data have
	 * fully arrived), the block there is no longer a container of the same kind, and that was seen on
	 * {@link #FORGET_CONFIRM} checks in a row (one second apart). Anything further away is left alone, so the
	 * remembered containers build up into a database of your whole world.
	 */
	static final int FORGET_DISTANCE = 32;
	static final int FORGET_CONFIRM = 3;

	/** Forgets containers that are no longer there (see above). Returns how many records changed. */
	static int forgetMissing(ClientLevel level) {
		Map<Long, Record> map = worlds.get(dimId(level));
		Minecraft client = Minecraft.getInstance();
		if (map == null || map.isEmpty() || client.player == null) return 0;
		Vec3 me = client.player.position();
		int changed = 0;
		var it = map.values().iterator();
		while (it.hasNext()) {
			Record r = it.next();
			if (!near(level, me, r.pos)) continue;
			String id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(r.pos).getBlock()).toString();
			if (stillThere(level, r.pos, id, r.blockId)) {
				r.missing = 0;
				if (!id.equals(r.blockId) && level.getBlockEntity(r.pos) instanceof Container) {
					// Same container in a new state (a copper chest that oxidised or was waxed): keep it, update the icon.
					r.blockId = id;
					changed++;
				}
			} else if (++r.missing >= FORGET_CONFIRM) {
				it.remove();
				ChestHighlights.onRemoved(r);
				changed++;
				continue;
			}
			if (r.other != null && near(level, me, r.other)) {
				String otherId = BuiltInRegistries.BLOCK.getKey(level.getBlockState(r.other).getBlock()).toString();
				if (stillThere(level, r.other, otherId, r.blockId)) {
					r.otherMissing = 0;
				} else if (++r.otherMissing >= FORGET_CONFIRM) {
					r.other = null; // the other half of a double chest was broken
					changed++;
				}
			}
		}
		if (changed > 0) markDirty();
		return changed;
	}

	/**
	 * True if the game really has this chunk. (Careful: {@code ClientLevel.hasChunk} is always true on the client,
	 * and an unloaded spot reads as empty. Older versions trusted it and forgot every container out of view.)
	 */
	static boolean isLoaded(ClientLevel level, BlockPos pos) {
		return level.getChunkSource().hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
	}

	private static boolean near(ClientLevel level, Vec3 me, BlockPos pos) {
		if (!isLoaded(level, pos)) return false;
		double dx = pos.getX() + 0.5 - me.x, dz = pos.getZ() + 0.5 - me.z;
		return dx * dx + dz * dz <= FORGET_DISTANCE * FORGET_DISTANCE;
	}

	/**
	 * True if the container still seems to be there: a container block entity of the same kind, or the same kind
	 * of block whose block entity hasn't arrived from the server yet.
	 */
	private static boolean stillThere(ClientLevel level, BlockPos pos, String id, String blockId) {
		if (!sameKind(id, blockId)) return false;
		return level.getBlockEntity(pos) instanceof Container || level.getBlockState(pos).hasBlockEntity();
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

	static void markDirty() {
		// The countdown isn't restarted by further changes, so a busy player's changes are saved too.
		if (!dirty) saveCountdown = SAVE_INTERVAL_TICKS;
		dirty = true;
		changes++;
		if (stopping) saveNow();
	}

	// ---------------------------------------------------------------- search

	/**
	 * Items matching the text (by name or id, also inside shulker boxes and bundles), in containers of the
	 * current dimension. Exact name matches first, then the most common. An empty text gives every remembered
	 * item (the overview grid).
	 */
	public static List<ItemHit> search(Minecraft client, String query) {
		return search(client, query, false);
	}

	/**
	 * Same, in every dimension when {@code allDimensions} is on. A hit's containers are then the ones in this
	 * dimension first (nearest first), then the other dimensions.
	 */
	public static List<ItemHit> search(Minecraft client, String query, boolean allDimensions) {
		String q = query.trim().toLowerCase(Locale.ROOT);
		if (client.level == null || client.player == null) return List.of();
		Vec3 me = client.player.position();
		String here = dimId(client.level);
		// Grouped by item kind (same item and same name/enchantments), found quickly through a hash.
		Map<Integer, List<HitBuilder>> byHash = new HashMap<>();
		List<HitBuilder> found = new ArrayList<>();
		for (Record r : allDimensions ? allRecords() : records(client.level)) {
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
			chests.sort(Comparator.<Record>comparingInt(r -> r.dim.equals(here) ? 0 : 1)
					.thenComparing(r -> r.dim)
					.thenComparingDouble(r -> r.center().distanceToSqr(me)));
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

	/**
	 * Which world we are in, i.e. which database file to use.
	 * <ul>
	 * <li>Singleplayer: the saves folder name.</li>
	 * <li>Server: the world's seed fingerprint (the hashed seed every server sends; it is the same each time
	 * you join and different for each world). So the servers behind one proxy address (lobby, survival,
	 * creative...) each get their own database, and joining the same server by different addresses (local
	 * IP, domain name) still finds the same one.</li>
	 * <li>Minecraft 26.4 and newer (servers no longer send the seed) and servers that hide it (send 0): the
	 * address, like older versions.</li>
	 * </ul>
	 */
	static String worldKey(Minecraft client) {
		if (keyForTest != null) return keyForTest;
		String key;
		if (client.getSingleplayerServer() != null) {
			Path root = client.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
			key = "sp_" + root.getFileName();
		} else {
			long seed = seedFingerprint(client);
			if (seed != 0) key = WORLD_PREFIX + Long.toHexString(seed);
			else if (client.getCurrentServer() != null) key = "mp_" + client.getCurrentServer().ip.toLowerCase(Locale.ROOT);
			else key = "unknown";
		}
		return key.replaceAll("[^A-Za-z0-9._-]", "_");
	}

	/** Set by the game test to act like a server world (singleplayer worlds never import old server lists). */
	static @Nullable String keyForTest;

	/** Files of servers identified by their seed fingerprint start with this. */
	static final String WORLD_PREFIX = "mp_world_";

	private static long seedFingerprint(Minecraft client) {
		if (client.level == null) return 0;
		try {
			return UiCompat.worldSeed(client);
		} catch (RuntimeException e) {
			return 0;
		}
	}

	static String dimId(ClientLevel level) {
		return level.dimension().identifier().toString();
	}

	static Path folder() {
		return FabricLoader.getInstance().getConfigDir().resolve("mobcounter").resolve("chests");
	}

	static Path file(String key) {
		return folder().resolve(key + ".json.gz");
	}

	/** Where versions up to 1.12.0 kept it (not compressed). Moved to the backups once saved in the new file. */
	static Path oldFile(String key) {
		return folder().resolve(key + ".json");
	}

	/** Daily copies of every database, the newest {@link #BACKUPS_KEPT} kept per world. */
	static Path backupFolder(String key) {
		return folder().resolve("backups").resolve(key);
	}

	private static final int BACKUPS_KEPT = 5;

	/**
	 * Does all the writing, one job at a time and in order, so the game never waits for the disk. It only gets
	 * {@link Saved} copies, never the records themselves.
	 */
	static final ExecutorService SAVER = Executors.newSingleThreadExecutor(job -> {
		Thread t = new Thread(job, "MobCounter chest saver");
		t.setDaemon(true);
		t.setPriority(Thread.NORM_PRIORITY - 1);
		return t;
	});
	/** The last save handed to {@link #SAVER} for each world. */
	private static final Map<String, Future<?>> saves = new HashMap<>();
	private static boolean stopping;
	/** The loaded world came from an old uncompressed file, which goes to the backups after the next save. */
	private static boolean migrating;

	/** What the save thread gets of a record: the parts that can change are copied, the item list never changes. */
	private record Saved(BlockPos pos, @Nullable BlockPos other, String blockId, String title, long updated,
			List<ItemStack> items, List<JsonElement> unreadable, RegistryAccess registries) {
		Saved(Record r) {
			this(r.pos, r.other, r.blockId, r.title, r.updated, r.items, r.unreadable, r.registries);
		}
	}

	/** Hands the current records to the save thread, if they changed. Doesn't wait for the file to be written. */
	static void saveNow() {
		if (!dirty || loadedKey == null) return;
		String key = loadedKey;
		boolean fromOldFile = migrating;
		Map<String, List<Saved>> data = new LinkedHashMap<>();
		worlds.forEach((dim, map) -> {
			List<Saved> list = new ArrayList<>(map.size());
			for (Record r : map.values()) list.add(new Saved(r));
			data.put(dim, list);
		});
		dirty = false;
		saves.put(key, SAVER.submit(() -> save(key, data, fromOldFile)));
		if (stopping) flush();
	}

	/** On the save thread. */
	private static void save(String key, Map<String, List<Saved>> data, boolean fromOldFile) {
		try {
			write(file(key), data);
		} catch (Throwable e) {
			MobCounterClient.LOGGER.warn("Could not save chest tracker data to {}", file(key), e);
			Minecraft.getInstance().execute(() -> {
				if (!key.equals(loadedKey)) return;
				dirty = true; // try again later
				saveCountdown = SAVE_INTERVAL_TICKS;
			});
			return;
		}
		if (fromOldFile) retireOldFile(key);
	}

	private static boolean saving(String key) {
		Future<?> save = saves.get(key);
		return save != null && !save.isDone();
	}

	/** Waits for a save of this world that is still being written, so its file can be read. */
	private static void waitForSave(String key) {
		Future<?> save = saves.remove(key);
		if (save != null) await(save);
	}

	/** Waits until everything handed to the save thread so far is done. */
	static void flush() {
		await(SAVER.submit(() -> {}));
	}

	private static void await(Future<?> job) {
		try {
			job.get(60, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		} catch (ExecutionException | TimeoutException e) {
			MobCounterClient.LOGGER.warn("Chest tracker data was not saved in time", e);
		}
	}

	/**
	 * Writes compact, compressed JSON, one container at a time (so the whole text is never in memory). The file is
	 * replaced only once the new one is completely on disk.
	 */
	private static void write(Path file, Map<String, List<Saved>> data) throws IOException {
		Files.createDirectories(file.getParent());
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		try (FileChannel channel = FileChannel.open(tmp, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
				GZIPOutputStream gzip = new GZIPOutputStream(Channels.newOutputStream(channel), 1 << 16);
				JsonWriter out = GSON.newJsonWriter(new BufferedWriter(new OutputStreamWriter(gzip, StandardCharsets.UTF_8), 1 << 16))) {
			RegistryAccess registries = null;
			RegistryOps<JsonElement> ops = null;
			out.beginObject();
			out.name("version").value(FILE_VERSION);
			out.name("dimensions").beginObject();
			for (var dim : data.entrySet()) {
				out.name(dim.getKey()).beginArray();
				for (Saved r : dim.getValue()) {
					if (ops == null || r.registries != registries) {
						registries = r.registries;
						ops = RegistryOps.create(JsonOps.INSTANCE, registries);
					}
					GSON.toJson(json(r, ops), out);
				}
				out.endArray();
			}
			out.endObject();
			out.endObject();
			out.flush();
			gzip.finish();
			channel.force(true);
		}
		Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
	}

	private static JsonObject json(Saved r, RegistryOps<JsonElement> ops) {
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
		// Items this game couldn't read (e.g. from a datapack or mod of another server) are kept as they were.
		for (JsonElement raw : r.unreadable) items.add(raw);
		o.add("items", items);
		return o;
	}

	static void load(Minecraft client, String key) {
		worlds.clear();
		loadedKey = key;
		dirty = false;
		migrating = false;
		changes++;
		legacy = null;
		legacyChecked = false;
		if (client.level == null) return;
		waitForSave(key);
		RegistryAccess registries = client.level.registryAccess();
		Path file = file(key), old = oldFile(key);
		if (Files.exists(file)) {
			SAVER.execute(() -> backup(key));
			Map<String, Map<Long, Record>> data = read(file, registries);
			if (data != null) worlds.putAll(data);
		}
		if (Files.exists(old)) {
			// Normally there is only one of the two files. With both (e.g. after going back to an older version of
			// the mod for a while), the most recently checked containers win.
			Map<String, Map<Long, Record>> data = read(old, registries);
			if (data != null) {
				merge(data);
				migrating = true;
				markDirty();
				saveNow();
			}
		}
	}

	/**
	 * Reads a database file, or returns null if it can't be read at all. A file that can't be read is kept
	 * as "*.broken" (the next save would otherwise replace it).
	 */
	static @Nullable Map<String, Map<Long, Record>> read(Path file, RegistryAccess registries) {
		RegistryOps<JsonElement> ops = RegistryOps.create(JsonOps.INSTANCE, registries);
		Map<String, Map<Long, Record>> data = new HashMap<>();
		try (InputStream in = Files.newInputStream(file);
				BufferedReader text = new BufferedReader(new InputStreamReader(
						file.toString().endsWith(".gz") ? new GZIPInputStream(in, 1 << 16) : in, StandardCharsets.UTF_8), 1 << 16)) {
			JsonObject root = JsonParser.parseReader(text).getAsJsonObject();
			JsonObject dims = root.getAsJsonObject("dimensions");
			for (String dim : dims.keySet()) {
				Map<Long, Record> map = new LinkedHashMap<>();
				for (JsonElement e : dims.getAsJsonArray(dim)) {
					try {
						JsonObject o = e.getAsJsonObject();
						BlockPos pos = posFrom(o.get("pos"));
						BlockPos other = o.has("other") ? posFrom(o.get("other")) : null;
						List<ItemStack> items = new ArrayList<>();
						List<JsonElement> unreadable = new ArrayList<>();
						for (JsonElement i : o.getAsJsonArray("items")) {
							var parsed = ItemStack.CODEC.parse(ops, i).result();
							if (parsed.isPresent()) items.add(parsed.get());
							else unreadable.add(i);
						}
						Record r = new Record(pos, dim, other, o.get("block").getAsString(),
								o.has("title") ? o.get("title").getAsString() : "", o.get("updated").getAsLong(), List.copyOf(items), registries);
						r.unreadable = unreadable;
						map.put(pos.asLong(), r);
					} catch (RuntimeException bad) {
						MobCounterClient.LOGGER.warn("Skipping a broken chest tracker entry in {}", file);
					}
				}
				data.put(dim, map);
			}
			return data;
		} catch (IOException | RuntimeException e) {
			MobCounterClient.LOGGER.warn("Could not read chest tracker data from {}", file, e);
			try {
				Files.copy(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
			}
			return null;
		}
	}

	private static final java.util.regex.Pattern BACKUP_NAME = java.util.regex.Pattern.compile("\\d{4}-\\d{2}-\\d{2}\\.json(\\.gz)?");

	/** Copies the file to backups/<key>/<date>.json.gz once a day, keeping the newest few. On the save thread. */
	private static void backup(String key) {
		try {
			Path dir = backupFolder(key);
			Files.createDirectories(dir);
			Path today = dir.resolve(java.time.LocalDate.now() + ".json.gz");
			if (!Files.exists(today)) {
				Path tmp = dir.resolve(today.getFileName() + ".tmp");
				Files.copy(file(key), tmp, StandardCopyOption.REPLACE_EXISTING);
				Files.move(tmp, today, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			}
			deleteOldBackups(dir);
		} catch (IOException e) {
			MobCounterClient.LOGGER.warn("Could not back up {}", file(key), e);
		}
	}

	/** The old uncompressed file is saved in the new format now: keep it as today's backup. On the save thread. */
	private static void retireOldFile(String key) {
		try {
			if (!Files.exists(oldFile(key))) return;
			Path dir = backupFolder(key);
			Files.createDirectories(dir);
			Files.move(oldFile(key), dir.resolve(java.time.LocalDate.now() + ".json"), StandardCopyOption.REPLACE_EXISTING);
			deleteOldBackups(dir);
		} catch (IOException e) {
			MobCounterClient.LOGGER.warn("Could not move {} to the backups", oldFile(key), e);
		}
	}

	/** Keeps the backups of the newest {@link #BACKUPS_KEPT} days. */
	private static void deleteOldBackups(Path dir) throws IOException {
		List<Path> backups;
		try (var list = Files.list(dir)) {
			backups = list.filter(f -> BACKUP_NAME.matcher(f.getFileName().toString()).matches()).toList();
		}
		List<String> days = backups.stream().map(ChestTracker::backupDay).distinct().sorted(Comparator.reverseOrder()).limit(BACKUPS_KEPT).toList();
		for (Path f : backups) if (!days.contains(backupDay(f))) Files.deleteIfExists(f);
	}

	private static String backupDay(Path backup) {
		return backup.getFileName().toString().substring(0, 10);
	}

	// ---------------------------------------------------------------- lists from older versions (by address)

	/**
	 * Older versions saved a server's containers by address ("mp_play.example.com"). Behind a proxy that mixed
	 * several worlds into one list, and different addresses for the same server gave separate lists. When you
	 * are in a server world, these old lists are checked against the containers around you: one whose
	 * containers are really here is copied into this world's database. The old file is kept: a list from behind
	 * a proxy can hold containers of several worlds, and each of them gets its copy when you visit it.
	 * (Containers of another world copied in by mistake are forgotten as you pass their spot.)
	 *
	 * <p>Without a seed (Minecraft 26.4 and newer) it works the other way round: the list is kept by address, and
	 * the lists saved by seed on 26.3 and older are the ones checked against the containers around you.
	 */
	private static @Nullable Map<Path, Map<String, Map<Long, Record>>> legacy;
	private static boolean legacyChecked;

	/** Lists saved the other way: by address when this world is known by its seed, and by seed when it isn't. */
	static List<Path> legacyFiles() {
		if (!Files.isDirectory(folder())) return List.of();
		boolean bySeed = loadedKey != null && loadedKey.startsWith(WORLD_PREFIX);
		try (var list = Files.list(folder())) {
			return list.filter(f -> {
				String n = f.getFileName().toString();
				return n.startsWith("mp_") && n.startsWith(WORLD_PREFIX) != bySeed && (n.endsWith(".json") || n.endsWith(".json.gz"));
			}).sorted().toList();
		} catch (IOException e) {
			return List.of();
		}
	}

	/** Containers in the old address-based files, for the "import" button. */
	static int legacyCount(ClientLevel level) {
		loadLegacy(level);
		int n = 0;
		for (var data : legacy.values()) for (var map : data.values()) n += map.size();
		return n;
	}

	private static void loadLegacy(ClientLevel level) {
		if (legacy != null) return;
		legacy = new LinkedHashMap<>();
		Map<String, List<String>> imported = readImported();
		for (Path f : legacyFiles()) {
			String name = importedName(f);
			if (imported.getOrDefault(name, List.of()).contains(loadedKey)) continue;
			waitForSave(name.substring(0, name.length() - ".json".length()));
			if (!Files.exists(f)) continue; // that save moved it to the backups; its new file is in the list or read next time
			Map<String, Map<Long, Record>> data = read(f, level.registryAccess());
			if (data != null) legacy.put(f, data);
		}
	}

	/**
	 * Moves the old lists whose containers are found here into this world. A list is taken when, in the chunks
	 * loaded around you, more of its containers are really here (same kind of container at that spot) than not,
	 * and at least one is. Returns how many containers were added.
	 */
	static int adoptLegacy(ClientLevel level, boolean all) {
		if (loadedKey == null || !loadedKey.startsWith("mp_")) return 0;
		loadLegacy(level);
		int added = 0;
		var it = legacy.entrySet().iterator();
		while (it.hasNext()) {
			var e = it.next();
			if (!all) {
				int here = 0, notHere = 0;
				for (Record r : e.getValue().getOrDefault(dimId(level), Map.of()).values()) {
					if (!isLoaded(level, r.pos)) continue;
					String id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(r.pos).getBlock()).toString();
					if (stillThere(level, r.pos, id, r.blockId)) here++;
					else notHere++;
				}
				if (here == 0 || here <= notHere) continue;
			}
			added += merge(e.getValue());
			markImported(e.getKey());
			it.remove();
		}
		if (added > 0) {
			MobCounterClient.LOGGER.info("Chest tracker: moved {} containers from older lists into {}", added, loadedKey);
			markDirty();
			saveNow();
		}
		return added;
	}

	/** Adds the containers of an old list; where both know a container, the most recently checked one wins. */
	private static int merge(Map<String, Map<Long, Record>> data) {
		int added = 0;
		for (var dimEntry : data.entrySet()) {
			Map<Long, Record> map = worlds.computeIfAbsent(dimEntry.getKey(), d -> new LinkedHashMap<>());
			for (Record r : dimEntry.getValue().values()) {
				Record mine = map.get(r.pos.asLong());
				if (mine == null || mine.updated < r.updated) {
					map.put(r.pos.asLong(), r);
					added++;
				}
			}
		}
		return added;
	}

	/** Which old lists were already copied into which worlds: file name -> world keys. */
	private static Path importedFile() {
		return folder().resolve("imported.json");
	}

	/** A list's name in imported.json: always "<key>.json", so lists imported before they were compressed still count. */
	private static String importedName(Path f) {
		String name = f.getFileName().toString();
		return name.endsWith(".gz") ? name.substring(0, name.length() - ".gz".length()) : name;
	}

	private static Map<String, List<String>> readImported() {
		Map<String, List<String>> out = new HashMap<>();
		try {
			if (!Files.exists(importedFile())) return out;
			JsonObject o = JsonParser.parseString(Files.readString(importedFile())).getAsJsonObject();
			for (String k : o.keySet()) {
				List<String> keys = new ArrayList<>();
				for (JsonElement e : o.getAsJsonArray(k)) keys.add(e.getAsString());
				out.put(k, keys);
			}
		} catch (IOException | RuntimeException e) {
			MobCounterClient.LOGGER.warn("Could not read {}", importedFile(), e);
		}
		return out;
	}

	private static void markImported(Path f) {
		Map<String, List<String>> imported = readImported();
		List<String> keys = imported.computeIfAbsent(importedName(f), k -> new ArrayList<>());
		if (!keys.contains(loadedKey)) keys.add(loadedKey);
		JsonObject o = new JsonObject();
		imported.forEach((k, v) -> {
			JsonArray a = new JsonArray();
			v.forEach(a::add);
			o.add(k, a);
		});
		try {
			Files.createDirectories(folder());
			Files.writeString(importedFile(), GSON.toJson(o));
		} catch (IOException e) {
			MobCounterClient.LOGGER.warn("Could not save {}", importedFile(), e);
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
