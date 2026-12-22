package net.realcreate.mobcounter;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;

/**
 * Makes the {@link OrePredictor} for this Minecraft version. There is none for 26.3 and newer: Minecraft rewrote its
 * world generation code in 26.3, and again in 26.4. This class still has to check, because the jar made for 26.2 also
 * runs on 26.3.
 */
final class OrePredictors {
	private static final boolean AVAILABLE = before263();

	private OrePredictors() {}

	private static boolean before263() {
		try {
			var minecraft = FabricLoader.getInstance().getModContainer("minecraft").orElseThrow().getMetadata().getVersion();
			return VersionPredicate.parse("<26.3-").test(minecraft);
		} catch (VersionParsingException e) {
			return false;
		}
	}

	static boolean available() {
		return AVAILABLE;
	}

	static OrePredictor create(long seed, OrePredictor.Dimension dimension, int minY, int height) {
		return new VanillaOrePredictor(seed, dimension, minY, height);
	}
}
