package net.realcreate.mobcounter;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.MobCategory;

/** Broad mob type. Each one has its own colour in the settings. */
public enum MobKind {
	HOSTILE("mobcounter.kind.hostile", 0xFFFF5555),
	PASSIVE("mobcounter.kind.passive", 0xFF55FF55),
	WATER("mobcounter.kind.water", 0xFF55FFFF),
	AMBIENT("mobcounter.kind.ambient", 0xFFAAAAAA),
	OTHER("mobcounter.kind.other", 0xFFFFFF55);

	public final String key;
	public final int defaultColor;

	MobKind(String key, int defaultColor) {
		this.key = key;
		this.defaultColor = defaultColor;
	}

	public Component label() {
		return Component.translatable(key);
	}

	public static MobKind of(MobCategory category) {
		return switch (category) {
			case MONSTER -> HOSTILE;
			case CREATURE -> PASSIVE;
			case WATER_CREATURE, WATER_AMBIENT, UNDERGROUND_WATER_CREATURE, AXOLOTLS -> WATER;
			case AMBIENT -> AMBIENT;
			default -> OTHER; // villagers, golems, etc.
		};
	}
}
