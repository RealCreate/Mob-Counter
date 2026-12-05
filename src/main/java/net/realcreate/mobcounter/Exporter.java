package net.realcreate.mobcounter;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Exports the current mob counts and the most crowded chunks as text: copied to the clipboard and saved to
 * a file in the game folder (mobcounter-exports/), so you can paste it somewhere or keep it.
 */
final class Exporter {
	private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
	private static final DateTimeFormatter TEXT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	private Exporter() {}

	/** Builds the report text. */
	static String report(Minecraft client) {
		MobCounterConfig cfg = MobCounterConfig.get();
		// Count now, even if the counter is switched off.
		MobScanner.forceRescan();
		MobScanner.tick(client);
		StringBuilder sb = new StringBuilder();
		LocalDateTime now = LocalDateTime.now();
		sb.append("Mob Counter export - ").append(TEXT_TIME.format(now)).append('\n');
		sb.append("World: ").append(worldName(client));
		if (client.level != null) sb.append(" (").append(client.level.dimension().identifier()).append(')');
		sb.append('\n');
		if (client.player != null) {
			Vec3 p = client.player.position();
			sb.append(String.format("Position: %d %d %d%n", (int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z)));
		}
		sb.append('\n').append("Mobs within ").append(cfg.range).append(" blocks: ").append(MobScanner.total()).append('\n');
		for (MobScanner.Group g : MobScanner.groups()) {
			sb.append(String.format("  %4d x %s (%s)%n", g.count(), g.name().getString(), g.kind().id));
		}

		List<LagFinder.ChunkReport> chunks = LagFinder.scan(client);
		sb.append('\n').append("Most crowded loaded chunks (all entities):").append('\n');
		for (int i = 0; i < Math.min(10, chunks.size()); i++) {
			LagFinder.ChunkReport r = chunks.get(i);
			sb.append(String.format("  %4d entities (%d mobs) at %d %d %d (chunk %d, %d): %s%n", r.entities(), r.mobs(),
					(int) r.avgX(), (int) r.avgY(), (int) r.avgZ(), r.chunk().x(), r.chunk().z(), r.topTypesText(4).getString()));
		}
		return sb.toString();
	}

	/** Copies the report to the clipboard, saves it to a file and tells the player. */
	static void export(Minecraft client) {
		String text = report(client);
		client.keyboardHandler.setClipboard(text);
		Path file = null;
		try {
			Path dir = client.gameDirectory.toPath().resolve("mobcounter-exports");
			Files.createDirectories(dir);
			file = dir.resolve("mobs-" + FILE_TIME.format(LocalDateTime.now()) + ".txt");
			Files.writeString(file, text);
		} catch (Exception e) {
			MobCounterClient.LOGGER.warn("Could not save export", e);
		}
		if (client.player != null) {
			client.player.sendSystemMessage(file != null
					? Component.translatable("mobcounter.export.done", "mobcounter-exports/" + file.getFileName()).withStyle(ChatFormatting.GREEN)
					: Component.translatable("mobcounter.export.clipboard_only").withStyle(ChatFormatting.YELLOW));
		}
		lastExport = file;
	}

	/** The last file written (used by the game test). */
	static Path lastExport;

	private static String worldName(Minecraft client) {
		if (client.getSingleplayerServer() != null) return client.getSingleplayerServer().getWorldData().getLevelName();
		if (client.getCurrentServer() != null) return client.getCurrentServer().name + " (" + client.getCurrentServer().ip + ")";
		return "?";
	}
}
