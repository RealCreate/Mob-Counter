package net.realcreate.mobcounter;

import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.realcreate.mobcounter.mixin.MinecraftAccessor;

import java.util.ArrayList;
import java.util.List;

/**
 * Autoclicker (replaces Auto Clicker by Mikey): clicks attack, use and jump for you. Each can be held down or
 * clicked every few ticks; attack can also click exactly when your weapon is fully charged. The key starts and
 * stops it; it is always off after joining a world, so it never surprises you.
 *
 * <p>Extras over the original: it never hits players, pets, villagers, named mobs, iron golems you built or
 * named armour stands; it stops before your tool or weapon breaks and (optionally) when your health is low; and it
 * can keep going while a menu is open or the game is in the background (tabbed out), for AFK farms.
 */
public final class AutoClicker {
	/** attack mode values: click every few ticks, click when the weapon is charged, or hold the button. */
	public static final int SPAM = 0, CHARGED = 1, HOLD = 2;
	/** Shortest and longest time between clicks, in ticks (20 ticks = 1 second). */
	public static final int MIN_DELAY = 1, MAX_DELAY = 40;
	/** Uses left at which "Save the tool" stops. */
	private static final int SAFE_USES = 5;
	/** Health (in half hearts) at or below which "Stop at low health" stops: 3 hearts. */
	private static final float LOW_HEALTH = 6f;

	private static boolean running;
	private static int attackIn, useIn, jumpIn;
	/** Keys we pressed down ourselves, to let go of when stopping or pausing. */
	private static boolean heldUse, heldJump;
	/** True while "hold attack" should keep mining / attacking (read by MinecraftMixin). */
	private static boolean holdAttack;
	private static boolean toolWarned;
	/** The attack cooldown after a miss, kept by us while a screen is open (vanilla resets it there). */
	private static int menuMissTime;

	private AutoClicker() {}

	/** True while the autoclicker itself is clicking (freecam lets these clicks through to the player). */
	private static boolean clicking;

	public static boolean clicking() {
		return clicking;
	}

	public static boolean running() {
		return running;
	}

	/** Hold attack: makes vanilla's "keep breaking the block" act as if the attack button is held. */
	public static boolean holdingAttack() {
		return running && holdAttack;
	}

	static void toggle(Minecraft client) {
		MobCounterConfig cfg = MobCounterConfig.get();
		if (running) {
			stop(client);
			overlay(client, Component.translatable("mobcounter.msg.autoclick_off"));
			return;
		}
		if (!cfg.autoclickAttack && !cfg.autoclickUse && !cfg.autoclickJump) {
			overlay(client, Component.translatable("mobcounter.msg.autoclick_nothing"));
			return;
		}
		running = true;
		attackIn = useIn = jumpIn = 0;
		toolWarned = false;
		overlay(client, Component.translatable("mobcounter.msg.autoclick_on", what(cfg)));
	}

	static void stop(Minecraft client) {
		running = false;
		holdAttack = false;
		release(client);
	}

	private static void release(Minecraft client) {
		if (heldUse) client.options.keyUse.setDown(false);
		if (heldJump) client.options.keyJump.setDown(false);
		if (heldUse || heldJump) KeyMapping.setAll(); // keys you are really holding on the keyboard stay down
		heldUse = heldJump = false;
	}

	static void tick(Minecraft client) {
		if (!running) return;
		clicking = true;
		try {
			doTick(client);
		} finally {
			clicking = false;
		}
	}

	private static void doTick(Minecraft client) {
		MobCounterConfig cfg = MobCounterConfig.get();
		LocalPlayer player = client.player;
		if (player == null || client.gameMode == null || client.level == null) {
			stop(client);
			return;
		}
		if (cfg.autoclickLowHealth && player.getHealth() <= LOW_HEALTH && !player.isCreative()) {
			stop(client);
			overlay(client, Component.translatable("mobcounter.msg.autoclick_health").withStyle(ChatFormatting.RED));
			return;
		}
		var screen = GameCompat.screen();
		if (screen != null && !cfg.autoclickBackground) {
			// "Keep going in menus" is off: wait until the screen closes.
			holdAttack = false;
			release(client);
			return;
		}
		if (player.isSpectator()) return;
		MinecraftAccessor mc = (MinecraftAccessor) client;
		// In freecam (and in menus) vanilla's own click handling doesn't reach the player: we click ourselves.
		boolean freecam = Freecam.active();
		boolean ourselves = screen != null || freecam;
		// Holding was switched off while running (another profile, or the settings): let go.
		if (heldUse && (ourselves || !cfg.autoclickUse || !cfg.autoclickUseHold) || heldJump && !cfg.autoclickJump) release(client);
		if (screen != null) {
			// While any screen is open (pause menu when tabbed out, inventory, chat...) vanilla blocks attacking
			// by setting its "miss" cooldown to 10000 every tick. Use our own cooldown instead.
			client.missTime = Math.max(0, menuMissTime - 1);
		}

		// ---- Attack
		holdAttack = false;
		if (cfg.autoclickAttack && mayAttack(client, player, cfg)) {
			switch (cfg.autoclickAttackMode) {
				case HOLD -> {
					holdAttack = true;
					// Vanilla only keeps mining while no screen is open; in a menu we do it ourselves.
					if (ourselves) mc.mobcounter$continueAttack(true);
				}
				case CHARGED -> {
					if (player.getAttackStrengthScale(0.5f) >= 1f && client.missTime <= 0 && !player.isUsingItem()) {
						mc.mobcounter$startAttack();
					}
				}
				default -> {
					if (--attackIn <= 0) {
						attackIn = cfg.autoclickAttackDelay;
						if (!player.isUsingItem()) mc.mobcounter$startAttack();
					}
				}
			}
		}

		menuMissTime = screen != null ? client.missTime : 0;

		// ---- Use
		if (cfg.autoclickUse) {
			if (cfg.autoclickUseHold) {
				if (!ourselves) {
					client.options.keyUse.setDown(true);
					heldUse = true;
				} else if (!player.isUsingItem() && --useIn <= 0) {
					useIn = 4; // vanilla's delay between uses while the button is held
					mc.mobcounter$startUseItem();
				}
			} else if (--useIn <= 0) {
				useIn = cfg.autoclickUseDelay;
				if (!player.isUsingItem()) mc.mobcounter$startUseItem();
			}
		}

		// ---- Jump (not in freecam: there the jump key flies the camera up)
		if (freecam) {
			if (heldJump) {
				client.options.keyJump.setDown(false);
				KeyMapping.setAll();
				heldJump = false;
			}
		} else if (cfg.autoclickJump) {
			if (cfg.autoclickJumpHold) {
				client.options.keyJump.setDown(true);
				heldJump = true;
			} else if (--jumpIn <= 0) {
				jumpIn = cfg.autoclickJumpDelay;
				client.options.keyJump.setDown(true);
				heldJump = true;
			} else if (heldJump) {
				// A tap: down for one tick, then up again.
				client.options.keyJump.setDown(false);
				heldJump = false;
			}
		}
	}

	/** Whether attacking now is allowed by the attack options (shield, target, tool). */
	private static boolean mayAttack(Minecraft client, LocalPlayer player, MobCounterConfig cfg) {
		if (cfg.autoclickShield && player.isBlocking()) return false;
		Entity target = client.hitResult instanceof EntityHitResult hit ? hit.getEntity() : null;
		if (cfg.autoclickMobsOnly && (target == null || !(target instanceof LivingEntity))) return false;
		if (target != null && cfg.autoclickProtect && isProtected(target)) return false;
		if (cfg.autoclickSaveTool && almostBroken(player.getMainHandItem())) {
			if (!toolWarned) overlay(client, Component.translatable("mobcounter.msg.autoclick_tool").withStyle(ChatFormatting.YELLOW));
			toolWarned = true;
			return false;
		}
		toolWarned = false;
		return true;
	}

	/** Things "Don't hit players and pets" never attacks. */
	static boolean isProtected(Entity e) {
		// Item frames, boats, minecarts... Armour stands are hit like mobs (unless named, below).
		if (!(e instanceof LivingEntity)) return true;
		if (e instanceof Player || e instanceof AbstractVillager) return true;
		if (e instanceof OwnableEntity own && own.getOwnerReference() != null) return true; // tamed pets and horses
		if (e instanceof IronGolem golem && golem.isPlayerCreated()) return true;
		return e.hasCustomName();
	}

	private static boolean almostBroken(ItemStack s) {
		return s.isDamageableItem() && s.getMaxDamage() - s.getDamageValue() <= SAFE_USES;
	}

	/** "Attack, Use" etc.: the parts that are switched on. */
	static Component what(MobCounterConfig cfg) {
		List<String> parts = new ArrayList<>();
		if (cfg.autoclickAttack) parts.add("mobcounter.autoclick.part.attack");
		if (cfg.autoclickUse) parts.add("mobcounter.autoclick.part.use");
		if (cfg.autoclickJump) parts.add("mobcounter.autoclick.part.jump");
		MutableComponent out = Component.empty();
		for (int i = 0; i < parts.size(); i++) {
			if (i > 0) out.append(", ");
			out.append(Component.translatable(parts.get(i)));
		}
		return out;
	}

	private static void overlay(Minecraft client, Component text) {
		if (client.player != null) client.player.sendOverlayMessage(text);
	}

	/** The small "Autoclicker: Attack" line in a corner of the screen while it runs. */
	static final UiCompat.HudPart HUD = (GuiGraphicsExtractor graphics, DeltaTracker delta) -> {
		MobCounterConfig cfg = MobCounterConfig.get();
		Minecraft client = Minecraft.getInstance();
		if (!running || !cfg.autoclickHud || GameCompat.hudHidden()) return;
		Component text = Component.translatable("mobcounter.autoclick.hud_line", what(cfg));
		int w = client.font.width(text);
		int corner = cfg.autoclickHudCorner;
		int x = (corner == 1 || corner == 3) ? graphics.guiWidth() - w - 4 : 4;
		int y = corner >= 2 ? graphics.guiHeight() - client.font.lineHeight - 4 : 4;
		graphics.text(client.font, text, x, y, 0xFFFFAA00, true);
	};
}
