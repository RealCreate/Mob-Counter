package net.realcreate.mobcounter;

/** -Dmobcounter.tests=chest,feat runs only those game tests (edge, feat, chest, seed, client, malilib, play); all when unset. */
public final class TestFilter {
	private TestFilter() {}

	public static boolean runs(String name) {
		String only = System.getProperty("mobcounter.tests");
		if (only == null || only.isBlank()) return true;
		for (String s : only.split(",")) if (s.trim().equals(name)) return true;
		MobCounterClient.LOGGER.info("Skipping the '{}' game tests (mobcounter.tests={})", name, only);
		return false;
	}
}
