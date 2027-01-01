package net.realcreate.mobcounter;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BrewingStandBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.realcreate.mobcounter.mixin.MinecraftAccessor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Brewing run: your player walks past all your brewing stands and makes potions by itself. Each stand gets one of the
 * ingredient with the same one-click filling as {@link AutoBrew}; once it is used up, the next ingredient follows.
 *
 * <p>The bottles go through a machine with one lever: the first flick lets the finished potions drop out of the stands,
 * the second one puts new bottles in. From outside, a brewing stand shows which of its three places have a bottle, so
 * that is what is waited for. Nothing is picked up.
 *
 * <p>The lever and the stands are chosen once per world ({@link #startPicking}); the potion is one of
 * {@link BrewPotions}. It stops as soon as you press a walk key, close the stand, or get hurt.
 */
public final class BrewRun {
	/** Slots of a brewing stand: 0-2 bottles, 3 ingredient, 4 fuel. */
	private static final int INGREDIENT = 3, FUEL = 4;
	/** Waiting times, in ticks (20 = 1 second). */
	private static final int MAX_OPEN = 40, MAX_ANSWER = 60, MAX_BREW = 1200, MAX_BOTTLES = 600, SETTLE = 100;
	private static final int MAX_TRIES = 4;

	private enum Phase {
		/** On the way to {@link #target}, then looking at it and clicking it. */
		GO, AIM,
		/** Clicked: waiting for the stand's screen / for the lever to move. */
		OPENING, FLICKING,
		/** The stand is open: waiting for its contents and the brew before; then for the server to take the ingredient. */
		STAND, PUTTING,
		/** The lever was flicked: waiting for the potions to drop, or for new bottles. */
		DROPPING, FILLING
	}

	/** Why the lever is flicked. {@code TEST}: all stands are empty, so whichever way it is now, bottles should come. */
	private enum Lever { DROP, FILL, TEST }

	// ---- the run
	private static boolean running;
	private static Phase phase = Phase.GO;
	private static MobCounterConfig.BrewSetup setup = new MobCounterConfig.BrewSetup();
	private static BrewPotions.@Nullable Potion potion;
	private static @Nullable Level level;
	/**
	 * How many ingredients each stand (by position) has got this round. Kept when the run is stopped halfway, with the
	 * recipe and the stand filled last, so starting again goes on from there.
	 */
	private static final Map<Long, Integer> got = new HashMap<>();
	private static List<Item> gotOf = List.of();
	private static long gotLast;
	private static int step, stand, round;
	/** The stand opened now is only to see if the last ingredient is used up. */
	private static boolean checking;
	/** The stand that got an ingredient last (all others are done before it), or -1. */
	private static int lastFilled;
	private static Lever lever = Lever.DROP;
	private static boolean leverWas;
	/** Ticks in this phase; ticks to do nothing (a short human pause); ticks since the bottles changed. */
	private static int waited, pause, unchanged;
	private static int bottlesBefore;
	private static int tries;
	/** How many of the ingredient you had before putting one in. */
	private static int hadBefore;
	/** Put in and closed right away, like {@link AutoBrew} does: at the next stand we see if the server agreed. Null = nothing to see. */
	private static @Nullable Item putItem;
	private static int putStand, putStep;
	private static @Nullable Screen standScreen;
	/** The run has to begin with all walk keys up, so the key that starts it can be combined with them. */
	private static boolean keysUp;

	// ---- walking and looking
	private static BlockPos target = BlockPos.ZERO;
	private static @Nullable List<Vec3> path;
	private static int pathAt, stuck, aligned;
	private static Vec3 stuckAt = Vec3.ZERO;
	private static final Set<BlockPos> badEnds = new HashSet<>();
	private static final WalkInput input = new WalkInput();
	private static @Nullable ClientInput savedInput;
	private static @Nullable LocalPlayer walker;
	private static float fromYaw, fromPitch, toYaw, toPitch, yawSpeed;

	// ---- choosing the lever and stands
	private static boolean picking;
	private static int pickCooldown;

	private BrewRun() {}

	/** What the player's legs do. Replaces the keyboard while a run is on. */
	private static final class WalkInput extends ClientInput {
		boolean forward, jump, sprint;

		void stop() {
			forward = jump = sprint = false;
		}

		@Override
		public void tick() {
			keyPresses = new Input(forward, false, false, false, jump, false, sprint);
			moveVector = forward ? new Vec2(0, 1) : Vec2.ZERO;
		}
	}

	static boolean running() {
		return running;
	}

	static boolean picking() {
		return picking;
	}

	/** Where the run is, for the game test's messages. */
	static String debug() {
		return phase + " step " + step + " stand " + stand + " round " + round + " to " + target.toShortString() + " waited " + waited;
	}

	// ------------------------------------------------------------------ the lever and the stands of this world

	private static String key(Minecraft mc) {
		return ChestTracker.worldKey(mc) + "|" + ChestTracker.dimId(mc.level);
	}

	/** The lever and stands chosen in this world and dimension (empty if none yet). */
	static MobCounterConfig.BrewSetup setup(Minecraft mc) {
		MobCounterConfig.BrewSetup s = mc.level == null ? null : MobCounterConfig.get().brewSetups.get(key(mc));
		return s != null ? s : new MobCounterConfig.BrewSetup();
	}

	static void clearSetup(Minecraft mc) {
		if (mc.level == null) return;
		MobCounterConfig.get().brewSetups.remove(key(mc));
		MobCounterConfig.save();
	}

	/** From now on right-clicking the lever and brewing stands chooses them, until a screen is opened. */
	static void startPicking(Minecraft mc) {
		stop(mc);
		GameCompat.setScreen(null);
		picking = true;
		pickCooldown = 0;
	}

	/** A block was right-clicked. FAIL = it was used to choose something, so the game shouldn't use the block. */
	static InteractionResult onUseBlock(BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		if (!picking || mc.level == null) return InteractionResult.PASS;
		BlockState state = mc.level.getBlockState(pos);
		boolean isStand = state.getBlock() instanceof BrewingStandBlock;
		if (!isStand && !(state.getBlock() instanceof LeverBlock)) return InteractionResult.PASS;
		// Holding the button clicks again and again: only the first click counts.
		boolean held = pickCooldown > 0;
		pickCooldown = 6;
		if (held) return InteractionResult.FAIL;
		MobCounterConfig.BrewSetup s = MobCounterConfig.get().brewSetups.computeIfAbsent(key(mc), k -> new MobCounterConfig.BrewSetup());
		if (isStand) {
			if (!s.stands.remove(pos.asLong())) s.stands.add(pos.asLong());
		} else {
			s.lever = s.lever != null && s.lever == pos.asLong() ? null : (Long) pos.asLong();
		}
		MobCounterConfig.save();
		showPicking(mc);
		UiCompat.playSound(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f);
		return InteractionResult.FAIL;
	}

	private static void showPicking(Minecraft mc) {
		MobCounterConfig.BrewSetup s = setup(mc);
		overlay(mc, Component.translatable("mobcounter.brew.picking", s.stands.size(),
				Component.translatable(s.lever != null ? "mobcounter.brew.lever_yes" : "mobcounter.brew.lever_no")));
	}

	// ------------------------------------------------------------------ start and stop

	static void toggle(Minecraft mc) {
		if (picking) {
			picking = false;
			GameCompat.setScreen(new BrewScreen(null));
		} else if (running) {
			stop(mc);
			overlay(mc, Component.translatable("mobcounter.brew.stopped"));
		} else {
			start(mc);
		}
	}

	/** Starts brewing; false (with a message) if something isn't set up. */
	static boolean start(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (running || player == null || mc.level == null || mc.gameMode == null) return false;
		picking = false;
		if (AutoBrew.otherModInstalled()) return problem(mc, Component.translatable("mobcounter.brew.other_mod"));
		if (player.isSpectator() || player.isPassenger() || !player.isAlive()) return problem(mc, Component.translatable("mobcounter.brew.on_foot"));
		setup = setup(mc);
		if (setup.lever == null || setup.stands.isEmpty()) return problem(mc, Component.translatable("mobcounter.brew.no_setup"));
		potion = BrewPotions.selected();
		if (potion == null || potion.steps().isEmpty()) return problem(mc, Component.translatable("mobcounter.brew.no_potion"));
		level = mc.level;
		if (!blocksThere(mc)) return false;

		if (GameCompat.screen() != null) GameCompat.setScreen(null);
		Freecam.stop(mc);
		AutoClicker.stop(mc);
		if (MobCounterConfig.get().brewSort) InventoryTools.sortOwnInventory(mc);
		if (player.getAbilities().flying) {
			player.getAbilities().flying = false;
			player.onUpdateAbilities();
		}
		savedInput = player.input;
		walker = player;
		player.input = input;
		input.stop();
		fromYaw = toYaw = player.getYRot();
		fromPitch = toPitch = player.getXRot();
		yawSpeed = 0;
		round = 0;
		lastFilled = -1;
		keysUp = false;
		putItem = null;
		running = true;
		nextRound(mc);
		return running;
	}

	/** Lets go of the player. Safe to call at any time. */
	static void stop(Minecraft mc) {
		picking = false;
		if (!running) return;
		running = false;
		input.stop();
		if (walker != null && savedInput != null && walker.input == input) walker.input = savedInput;
		walker = null;
		savedInput = null;
		level = null;
		path = null;
		Screen open = standScreen;
		standScreen = null;
		if (open != null && GameCompat.screen() == open) open.onClose();
	}

	/** Stops and says why in chat, so you still see it when you come back. */
	private static boolean problem(Minecraft mc, Component why) {
		stop(mc);
		if (mc.player != null) {
			mc.player.sendSystemMessage(Component.translatable("mobcounter.brew.message", why).withStyle(ChatFormatting.YELLOW));
		}
		return false;
	}

	private static void overlay(Minecraft mc, Component text) {
		if (mc.player != null) mc.player.sendOverlayMessage(text);
	}

	private static boolean blocksThere(Minecraft mc) {
		if (!mc.level.hasChunkAt(BlockPos.of(setup.lever))) return problem(mc, Component.translatable("mobcounter.brew.far"));
		if (!(state(mc, BlockPos.of(setup.lever)).getBlock() instanceof LeverBlock)) return problem(mc, Component.translatable("mobcounter.brew.lever_gone"));
		for (int i = 0; i < setup.stands.size(); i++) {
			BlockPos pos = BlockPos.of(setup.stands.get(i));
			if (!mc.level.hasChunkAt(pos)) return problem(mc, Component.translatable("mobcounter.brew.far"));
			if (!(state(mc, pos).getBlock() instanceof BrewingStandBlock)) return problem(mc, Component.translatable("mobcounter.brew.stand_gone", i + 1));
		}
		return true;
	}

	// ------------------------------------------------------------------ what to do next

	private static void nextRound(Minecraft mc) {
		int rounds = MobCounterConfig.get().brewRounds;
		if (rounds > 0 && round >= rounds) {
			finished(mc, Component.translatable("mobcounter.brew.done", round));
			return;
		}
		// Enough for every stand? Otherwise the round would end with half-made potions.
		boolean goOn = round == 0 && !got.isEmpty() && gotOf.equals(potion.steps()) && setup.stands.contains(gotLast);
		if (!goOn) got.clear();
		if (!goOn) for (Item item : new HashSet<>(potion.steps())) {
			int need = 0;
			for (Item s : potion.steps()) if (s == item) need += setup.stands.size();
			int have = count(mc.player, item);
			if (have >= need) continue;
			Component name = new ItemStack(item).getHoverName();
			if (round > 0) finished(mc, Component.translatable("mobcounter.brew.done_out", round, name));
			else problem(mc, Component.translatable("mobcounter.brew.missing", name, need, have));
			return;
		}
		round++;
		step = 0;
		stand = 0;
		lastFilled = goOn ? setup.stands.indexOf(gotLast) : -1;
		checking = false;
		if (bottles(mc) == 0) {
			got.clear();
			lastFilled = -1;
			lever = Lever.TEST;
			tries = 0;
			go(BlockPos.of(setup.lever));
		} else {
			go(BlockPos.of(setup.stands.getFirst()));
		}
	}

	private static void finished(Minecraft mc, Component text) {
		stop(mc);
		mc.player.sendSystemMessage(Component.translatable("mobcounter.brew.message", text).withStyle(ChatFormatting.GREEN));
		UiCompat.playSound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL, 1.0f);
	}

	/** This stand has got this step's ingredient (or doesn't need it): on to the next one. */
	private static void nextStand(Minecraft mc) {
		close();
		if (++stand >= setup.stands.size()) {
			stand = 0;
			step++;
		}
		if (step < potion.steps().size()) {
			go(BlockPos.of(setup.stands.get(stand)));
		} else if (lastFilled >= 0) {
			// Wait at the stand that was filled last: when that one is done, they all are.
			checking = true;
			stand = lastFilled;
			go(BlockPos.of(setup.stands.get(stand)));
		} else {
			flick(Lever.DROP);
		}
	}

	private static void flick(Lever why) {
		lever = why;
		go(BlockPos.of(setup.lever));
	}

	private static void go(BlockPos to) {
		target = to;
		path = null;
		badEnds.clear();
		stuck = 0;
		aligned = 0;
		tries = 0;
		to(Phase.GO);
		pause = human(0, 1);
	}

	private static void to(Phase next) {
		phase = next;
		waited = 0;
	}

	private static int human(int min, int max) {
		return ThreadLocalRandom.current().nextInt(min, max + 1);
	}

	private static void close() {
		Screen open = standScreen;
		standScreen = null;
		if (open != null && GameCompat.screen() == open) open.onClose();
	}

	// ------------------------------------------------------------------ every tick

	static void tick(Minecraft mc) {
		if (picking) {
			if (mc.player == null || GameCompat.screen() != null) {
				picking = false;
			} else {
				if (pickCooldown > 0) pickCooldown--;
				if (mc.player.tickCount % 20 == 0) showPicking(mc);
			}
		}
		if (!running) return;
		LocalPlayer player = mc.player;
		if (player == null || player != walker || mc.level != level || mc.gameMode == null || !player.isAlive()) {
			stop(mc);
			return;
		}
		input.stop();
		if (player.hurtTime > 0) {
			problem(mc, Component.translatable("mobcounter.brew.hurt"));
			return;
		}
		var o = mc.options;
		boolean walkKey = o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown() || o.keyJump.isDown() || o.keyShift.isDown();
		if (!walkKey) keysUp = true;
		Screen screen = GameCompat.screen();
		if (walkKey && keysUp || standScreen != null && screen == null) {
			// You took over, or closed the stand.
			stop(mc);
			overlay(mc, Component.translatable("mobcounter.brew.stopped"));
			return;
		}
		boolean ours = standScreen != null ? screen == standScreen : screen == null || phase == Phase.OPENING && screen instanceof BrewingStandScreen;
		if (!ours) {
			// The pause menu, chat, your inventory...: wait until it's closed, then go to where we were again.
			putItem = null; // you may be moving items around
			if (standScreen != null || phase == Phase.OPENING) {
				standScreen = null;
				if (phase != Phase.PUTTING) go(target);
			}
			fromYaw = toYaw = player.getYRot();
			fromPitch = toPitch = player.getXRot();
			return;
		}
		fromYaw = toYaw;
		fromPitch = toPitch;
		turnTo(player, 1);
		if (player.tickCount % 10 == 0) overlay(mc, status());
		if (pause > 0) {
			pause--;
			return;
		}
		waited++;
		switch (phase) {
			case GO -> walk(mc, player);
			case AIM -> aim(mc, player);
			case OPENING -> opening(mc, player, screen);
			case STAND -> atStand(mc, player);
			case PUTTING -> putting(mc, player);
			case FLICKING -> flicking(mc);
			case DROPPING -> dropping(mc);
			case FILLING -> filling(mc);
		}
	}

	private static Component status() {
		Component doing = switch (phase) {
			case DROPPING -> Component.translatable("mobcounter.brew.dropping");
			case FILLING -> Component.translatable("mobcounter.brew.filling");
			default -> target.asLong() == setup.lever ? Component.translatable("mobcounter.brew.to_lever")
					: checking ? Component.translatable("mobcounter.brew.last_wait")
					: Component.translatable("mobcounter.brew.at", step + 1, potion.steps().size(), new ItemStack(potion.steps().get(step)).getHoverName(),
							stand + 1, setup.stands.size());
		};
		return Component.translatable("mobcounter.brew.status", potion.name(), round, doing);
	}

	// ------------------------------------------------------------------ looking around

	/** Every frame: turns the head smoothly between two ticks. */
	static void frame(Minecraft mc) {
		if (!running || mc.player == null || mc.player != walker || GameCompat.screen() != null) return;
		turnTo(mc.player, mc.getDeltaTracker().getGameTimeDeltaPartialTick(true));
	}

	private static void turnTo(LocalPlayer player, float part) {
		player.setYRot(fromYaw + (toYaw - fromYaw) * part);
		player.setXRot(fromPitch + (toPitch - fromPitch) * part);
	}

	/** Turns a bit further towards this direction: slow at first, then faster, and slower again at the end. True = there. */
	private static boolean look(float yaw, float pitch) {
		float dy = Mth.wrapDegrees(yaw - toYaw), dp = pitch - toPitch;
		yawSpeed = Math.min(yawSpeed + 10, 40);
		float most = Math.min(yawSpeed, Math.max(1.5f, Math.abs(dy) * 0.55f));
		toYaw += Math.clamp(dy, -most, most);
		float mostPitch = Math.min(25, Math.max(1.5f, Math.abs(dp) * 0.5f));
		toPitch = Math.clamp(toPitch + Math.clamp(dp, -mostPitch, mostPitch), -90, 90);
		if (Math.abs(dy) < 2) yawSpeed = 0;
		return Math.abs(dy) < 1 && Math.abs(dp) < 1;
	}

	private static float yaw(Vec3 d) {
		return (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90;
	}

	private static boolean lookAt(LocalPlayer player, Vec3 p) {
		Vec3 d = p.subtract(player.getEyePosition());
		return look(yaw(d), (float) -(Mth.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * Mth.RAD_TO_DEG));
	}

	// ------------------------------------------------------------------ walking

	private static double reach(LocalPlayer player) {
		return Math.max(2, player.blockInteractionRange() - 0.6);
	}

	private static void walk(Minecraft mc, LocalPlayer player) {
		if (path == null) {
			if (!player.onGround()) return; // still landing
			if (WalkPath.aim(mc.level, player, player.getEyePosition(), target, reach(player)) != null) {
				to(Phase.AIM);
				return;
			}
			// A little closer than needed: nobody stops exactly in the middle of a block.
			path = WalkPath.find(mc.level, player, target, reach(player) - 0.4, badEnds);
			pathAt = 1;
			stuck = 0;
			stuckAt = player.position();
			if (path == null || ++tries > MAX_TRIES) {
				problem(mc, Component.translatable("mobcounter.brew.no_way", target.getX(), target.getY(), target.getZ()));
				return;
			}
			if (path.size() == 1) {
				// Right place, but not quite in the middle of the block.
				pathAt = 0;
			}
		}
		// Close enough already: click it from here, no need to stand right in front of it.
		if (player.onGround() && WalkPath.aim(mc.level, player, player.getEyePosition(), target, reach(player) - 0.3) != null) {
			path = null;
			to(Phase.AIM);
			return;
		}
		Vec3 at = player.position();
		// Cut corners where the ground is level, as a person would.
		while (pathAt + 1 < path.size() && player.onGround() && WalkPath.straight(mc.level, at, path.get(pathAt + 1))) pathAt++;
		Vec3 to = path.get(pathAt);
		double dx = to.x - at.x, dz = to.z - at.z, away = Math.sqrt(dx * dx + dz * dz);
		boolean last = pathAt == path.size() - 1;
		if (away < (last ? 0.2 : 0.35) && Math.abs(at.y - to.y) < 0.6) {
			if (!last) {
				pathAt++;
				return;
			}
			if (player.getDeltaMovement().horizontalDistance() > 0.03) return; // still sliding
			path = null;
			if (WalkPath.aim(mc.level, player, player.getEyePosition(), target, reach(player)) != null) to(Phase.AIM);
			else badEnds.add(BlockPos.containing(to.x, to.y + 0.01, to.z));
			return;
		}
		float wanted = yaw(new Vec3(dx, 0, dz));
		// Look where you go, a little down; at the end already towards the block.
		if (away > 0.6) look(wanted, 12);
		else look(wanted, toPitch);
		boolean facing = Math.abs(Mth.wrapDegrees(wanted - toYaw)) < 30;
		input.forward = facing;
		input.sprint = facing && last && away > 3;
		input.jump = facing && player.onGround() && to.y - at.y > 0.6 && away < 1.4;
		if (at.distanceToSqr(stuckAt) > 0.04) {
			stuckAt = at;
			stuck = 0;
		} else if (++stuck > 40) {
			path = null; // something in the way (a mob, another player): look for a way again
		}
	}

	// ------------------------------------------------------------------ clicking

	private static void aim(Minecraft mc, LocalPlayer player) {
		Vec3 eyes = player.getEyePosition();
		Vec3 p = WalkPath.aim(mc.level, player, eyes, target, reach(player) + 0.3);
		if (p == null || waited > 60) {
			go2(mc);
			return;
		}
		lookAt(player, p);
		Vec3 far = eyes.add(player.getLookAngle().scale(player.blockInteractionRange()));
		BlockHitResult hit = WalkPath.clip(mc.level, player, eyes, far);
		boolean on = hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(target);
		aligned = on ? aligned + 1 : 0;
		// The server has to know first that you look at it.
		if (aligned < 2) return;
		aligned = 0;
		if (target.asLong() == setup.lever) leverWas = state(mc, target).getValueOrElse(LeverBlock.POWERED, false);
		else if (!checking) hold(player, potion.steps().get(step));
		mc.hitResult = hit;
		((MinecraftAccessor) mc).mobcounter$startUseItem();
		to(target.asLong() == setup.lever ? Phase.FLICKING : Phase.OPENING);
	}

	/** Can't click it from here after all: try again, from another place if need be. */
	private static void go2(Minecraft mc) {
		int before = tries;
		if (before >= MAX_TRIES) {
			problem(mc, Component.translatable("mobcounter.brew.no_way", target.getX(), target.getY(), target.getZ()));
			return;
		}
		go(target);
		tries = before + 1;
	}

	/** Takes the ingredient in hand if it's in the hotbar, as you would. */
	private static void hold(LocalPlayer player, Item item) {
		Inventory inv = player.getInventory();
		if (inv.getSelectedItem().is(item)) return;
		for (int i = 0; i < 9; i++) {
			if (inv.getItem(i).is(item)) {
				inv.setSelectedSlot(i);
				return;
			}
		}
	}

	private static void opening(Minecraft mc, LocalPlayer player, @Nullable Screen screen) {
		if (screen instanceof BrewingStandScreen s && player.containerMenu == s.getMenu()) {
			standScreen = s;
			to(Phase.STAND);
			pause = human(1, 2);
		} else if (waited > MAX_OPEN) {
			go2(mc);
		}
	}

	// ------------------------------------------------------------------ at a stand

	private static void atStand(Minecraft mc, LocalPlayer player) {
		if (!(player.containerMenu instanceof BrewingStandMenu menu)) return;
		if (menu.getStateId() == 0 && waited < 10) return; // contents not sent yet
		if (waited > MAX_BREW) {
			problem(mc, Component.translatable("mobcounter.brew.too_long", stand + 1));
			return;
		}
		if (putItem != null) {
			Item item = putItem;
			putItem = null;
			if (count(player, item) >= hadBefore) {
				got.put(setup.stands.get(putStand), putStep);
				problem(mc, Component.translatable("mobcounter.brew.not_taken", new ItemStack(item).getHoverName(), putStand + 1));
				return;
			}
		}
		if (!menu.getCarried().isEmpty()) return;
		boolean anyBottle = menu.getSlot(0).hasItem() || menu.getSlot(1).hasItem() || menu.getSlot(2).hasItem();
		if (!anyBottle) {
			if (checking) {
				checking = false;
				close();
				flick(Lever.DROP);
			} else {
				nextStand(mc);
			}
			return;
		}
		if (menu.getFuel() <= 0 && !menu.getSlot(FUEL).hasItem()) {
			Slot powder = find(player, menu, Items.BLAZE_POWDER);
			if (powder == null) {
				problem(mc, Component.translatable("mobcounter.brew.no_fuel", stand + 1));
				return;
			}
			AutoBrew.putOne(mc, player, menu, powder, FUEL);
			pause = human(1, 3);
			return;
		}
		if (menu.getSlot(INGREDIENT).hasItem()) {
			// Started again: this one is busy with this step's ingredient already. Otherwise still brewing the one before.
			if (!checking && got.getOrDefault(setup.stands.get(stand), 0) > step && menu.getSlot(INGREDIENT).getItem().is(potion.steps().get(step))) nextStand(mc);
			return;
		}
		if (checking) {
			checking = false;
			close();
			flick(Lever.DROP);
			return;
		}
		Item item = potion.steps().get(step);
		if (hasItAlready(menu)) {
			nextStand(mc);
			return;
		}
		Slot source = find(player, menu, item);
		if (source == null) {
			problem(mc, Component.translatable("mobcounter.brew.ran_out", new ItemStack(item).getHoverName()));
			return;
		}
		hadBefore = count(player, item);
		boolean known = menu.getSlot(INGREDIENT).mayPlace(source.getItem());
		AutoBrew.putOne(mc, player, menu, source, INGREDIENT);
		if (known) {
			putItem = item;
			putStand = stand;
			putStep = step;
			tookIt();
			nextStand(mc);
		} else {
			to(Phase.PUTTING);
		}
	}

	/** Only the server knows if it takes an ingredient the game itself doesn't: wait until it's really in there. */
	private static void putting(Minecraft mc, LocalPlayer player) {
		Item item = potion.steps().get(step);
		if (!(player.containerMenu instanceof BrewingStandMenu menu)) {
			// Another screen came in between (the pause menu): the stand is closed now.
			if (count(player, item) < hadBefore) {
				tookIt();
				nextStand(mc);
			} else {
				go(target);
			}
			return;
		}
		// What the cursor holds says nothing: see AutoBrew.clearGhost. An empty slot: it's brewed already.
		boolean there = menu.getSlot(INGREDIENT).getItem().is(item) || waited > 10 && !menu.getSlot(INGREDIENT).hasItem() && menu.getCarried().isEmpty();
		if (there && count(player, item) < hadBefore) {
			tookIt();
			nextStand(mc);
		} else if (waited > MAX_ANSWER) {
			problem(mc, Component.translatable("mobcounter.brew.not_taken", new ItemStack(item).getHoverName(), stand + 1));
		}
	}

	/** You stopped halfway and started again, and this stand got this step's ingredient before that. */
	private static boolean hasItAlready(BrewingStandMenu menu) {
		if (got.getOrDefault(setup.stands.get(stand), 0) <= step) return false;
		for (int i = 0; i < 3; i++) {
			PotionContents contents = menu.getSlot(i).getItem().get(DataComponents.POTION_CONTENTS);
			// Plain water: those are new bottles.
			if (step == 0 && contents != null && contents.is(Potions.WATER) && contents.customEffects().isEmpty()) return false;
		}
		return true;
	}

	/** This stand has taken the ingredient. */
	private static void tookIt() {
		lastFilled = stand;
		gotLast = setup.stands.get(stand);
		gotOf = potion.steps();
		got.put(gotLast, step + 1);
	}

	/** Where to take this item from: the hand, the hotbar, then the rest. Never from a locked slot. */
	private static @Nullable Slot find(LocalPlayer player, BrewingStandMenu menu, Item item) {
		Inventory inv = player.getInventory();
		Slot best = null;
		for (Slot s : menu.slots) {
			if (s.container != inv || SlotLocks.isLocked(s) || !s.getItem().is(item)) continue;
			if (s.getContainerSlot() == inv.getSelectedSlot()) return s;
			if (best == null || s.getContainerSlot() < best.getContainerSlot()) best = s;
		}
		return best;
	}

	private static int count(LocalPlayer player, Item item) {
		int n = 0;
		for (int i = 0; i < 36; i++) {
			ItemStack s = player.getInventory().getItem(i);
			if (s.is(item) && !SlotLocks.isLocked(i)) n += s.getCount();
		}
		return n;
	}

	// ------------------------------------------------------------------ the lever

	private static BlockState state(Minecraft mc, BlockPos pos) {
		return mc.level.getBlockState(pos);
	}

	/** How many bottles are in all stands together, as seen from outside. */
	private static int bottles(Minecraft mc) {
		int n = 0;
		for (long pos : setup.stands) {
			BlockState s = state(mc, BlockPos.of(pos));
			for (var has : BrewingStandBlock.HAS_BOTTLE) if (s.getValueOrElse(has, false)) n++;
		}
		return n;
	}

	private static void flicking(Minecraft mc) {
		if (state(mc, target).getValueOrElse(LeverBlock.POWERED, leverWas) != leverWas) {
			unchanged = 0;
			bottlesBefore = bottles(mc);
			to(lever == Lever.DROP ? Phase.DROPPING : Phase.FILLING);
		} else if (waited > MAX_OPEN) {
			go2(mc);
		}
	}

	private static void dropping(Minecraft mc) {
		int now = bottles(mc);
		watch(now);
		if (now == 0) {
			got.clear();
			flick(Lever.FILL);
			pause = human(12, 20); // the last ones are still falling through the hoppers
		} else if (unchanged > MAX_BOTTLES) {
			got.clear();
			problem(mc, Component.translatable("mobcounter.brew.no_drop"));
		}
	}

	private static void filling(Minecraft mc) {
		int now = bottles(mc);
		watch(now);
		if (now == setup.stands.size() * 3 || now > 0 && unchanged > SETTLE) {
			if (lever == Lever.TEST) {
				go(BlockPos.of(setup.stands.getFirst()));
			} else {
				nextRound(mc);
			}
		} else if (now == 0 && lever == Lever.TEST && unchanged > SETTLE) {
			// It was the wrong way round: once more.
			flick(Lever.FILL);
			round--;
		} else if (now == 0 && unchanged > MAX_BOTTLES) {
			problem(mc, Component.translatable("mobcounter.brew.no_bottles"));
		}
	}

	private static void watch(int now) {
		unchanged = now == bottlesBefore ? unchanged + 1 : 0;
		bottlesBefore = now;
	}
}
