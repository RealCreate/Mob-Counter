package net.realcreate.mobcounter;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;

/** Broad mob type. Each one has its own colour and ESP switch in the settings. */
public enum MobKind {
	HOSTILE("hostile", 0xFFFF5555, true),
	PASSIVE("passive", 0xFF55FF55, true),
	WATER("water", 0xFF55FFFF, true),
	AMBIENT("ambient", 0xFFAAAAAA, false),
	OTHER("other", 0xFFFFFF55, true);

	/** Name used in the config file, e.g. "hostile". */
	public final String id;
	public final int defaultColor;
	public final boolean defaultEsp;

	MobKind(String id, int defaultColor, boolean defaultEsp) {
		this.id = id;
		this.defaultColor = defaultColor;
		this.defaultEsp = defaultEsp;
	}

	public Component label() {
		return Component.translatable("mobcounter.kind." + id);
	}

	/** Longer description for tooltips, e.g. which mobs count as "Other". */
	public Component description() {
		return Component.translatable("mobcounter.kind." + id + ".tip");
	}

	public static MobKind of(EntityType<?> type) {
		if (LivingSeasons.isBoss(type)) return HOSTILE;
		return switch (type.getCategory()) {
			case MONSTER -> HOSTILE;
			case CREATURE -> PASSIVE;
			case WATER_CREATURE, WATER_AMBIENT, UNDERGROUND_WATER_CREATURE, AXOLOTLS -> WATER;
			case AMBIENT -> AMBIENT;
			default -> OTHER; // villagers, golems, etc.
		};
	}

	/** Like {@link #of(EntityType)}, but an elder dragon that is somebody's friend is no enemy. */
	public static MobKind of(Mob mob) {
		if (LivingSeasons.isBoss(mob.getType()) && mob instanceof TamableAnimal dragon && dragon.isTame()) return PASSIVE;
		return of(mob.getType());
	}

	public static MobKind byId(String id) {
		for (MobKind k : values()) {
			if (k.id.equals(id)) return k;
		}
		return null;
	}
}
