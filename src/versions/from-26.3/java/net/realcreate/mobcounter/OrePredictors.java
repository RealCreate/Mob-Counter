package net.realcreate.mobcounter;

/**
 * Makes the {@link OrePredictor} for this Minecraft version. There is none for 26.3 and newer: Minecraft rewrote its
 * world generation code in 26.3, and again in 26.4.
 */
final class OrePredictors {
	private OrePredictors() {}

	static boolean available() {
		return false;
	}

	static OrePredictor create(long seed, OrePredictor.Dimension dimension, int minY, int height) {
		throw new UnsupportedOperationException("No ore prediction for this Minecraft version");
	}
}
