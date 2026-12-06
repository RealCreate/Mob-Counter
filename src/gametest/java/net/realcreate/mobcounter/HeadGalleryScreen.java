package net.realcreate.mobcounter;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

import java.util.ArrayList;
import java.util.List;

/**
 * Test-only screen: the head icon of every vanilla mob, big (to see the framing) and at the real HUD size,
 * so a screenshot shows which ones look wrong.
 */
public class HeadGalleryScreen extends Screen {
	private static final int BIG = 40;
	private static final int CELL_W = 58;
	private static final int CELL_H = 58;

	private final List<Mob> mobs = new ArrayList<>();
	private final int page;

	public HeadGalleryScreen(int page) {
		super(Component.literal("Heads"));
		this.page = page;
	}

	/** Every vanilla mob type, created (not added to the world) so it can be drawn. */
	static List<Mob> allMobs(net.minecraft.world.level.Level level) {
		List<Mob> out = new ArrayList<>();
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			if (!"minecraft".equals(EntityType.getKey(type).getNamespace())) continue;
			try {
				Entity e = type.create(level, EntitySpawnReason.LOAD);
				if (e instanceof Mob mob) {
					mob.setId(-2_000_000 - out.size());
					out.add(mob);
				}
			} catch (RuntimeException ignored) {
			}
		}
		// Babies too (they have bigger heads for their size).
		int adults = out.size();
		for (int i = 0; i < adults; i++) {
			try {
				Entity e = out.get(i).getType().create(level, EntitySpawnReason.LOAD);
				if (e instanceof Mob mob) {
					mob.setBaby(true);
					if (mob.isBaby()) {
						mob.setId(-3_000_000 - i);
						out.add(mob);
					}
				}
			} catch (RuntimeException ignored) {
			}
		}
		return out;
	}

	@Override
	protected void init() {
		if (mobs.isEmpty() && this.minecraft.level != null) mobs.addAll(allMobs(this.minecraft.level));
	}

	public int cols() {
		return Math.max(1, (this.width - 8) / CELL_W);
	}

	public int perPage() {
		return cols() * Math.max(1, (this.height - 8) / CELL_H);
	}

	public int count() {
		return mobs.size();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		g.fill(0, 0, this.width, this.height, 0xFF202020);
		int cols = cols();
		int start = page * perPage();
		int end = Math.min(mobs.size(), start + perPage());
		for (int i = start; i < end; i++) {
			Mob mob = mobs.get(i);
			int x = 4 + ((i - start) % cols) * CELL_W;
			int y = 4 + ((i - start) / cols) * CELL_H;
			g.fill(x, y, x + BIG, y + BIG, 0x30FFFFFF);
			MobListHud.drawHead(g, mob, x, y, BIG, partialTick);
			// The real size, as in the counter list.
			MobListHud.drawIcon(g, new MobScanner.Group(mob.getType(), mob.getName(), MobKind.of(mob.getType().getCategory()), 1, mob, false),
					x + BIG + 2, y, 0xFFFFFFFF, partialTick);
			String name = (mob.isBaby() ? "baby " : "") + EntityType.getKey(mob.getType()).getPath();
			g.pose().pushMatrix();
			g.pose().translate(x, y + BIG + 2);
			g.pose().scale(0.6f);
			g.text(this.font, name, 0, 0, 0xFFFFFFFF, false);
			g.pose().popMatrix();
		}
	}
}
