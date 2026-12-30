package net.realcreate.mobcounter;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Finds a way on foot to a place from where a block can be clicked (A*). Only what any player can walk: level ground,
 * one block up (a jump), up to three blocks down. No doors, ladders or swimming, and never over things that hurt.
 */
final class WalkPath {
	/** Gives up after looking at this many places, or this far (blocks) from the start. */
	private static final int MAX_PLACES = 12000, MAX_AWAY = 64;
	private static final double EYES = 1.62;
	private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

	private record Place(BlockPos pos, double cost, double guess) {}

	private WalkPath() {}

	/**
	 * The points to walk to, one after the other (the first is where you are), or null if there is no way.
	 * {@code avoid} are end points that turned out not to work.
	 */
	static @Nullable List<Vec3> find(Level level, Entity player, BlockPos target, double reach, Set<BlockPos> avoid) {
		BlockPos start = start(level, player.position());
		if (start == null) return null;
		Vec3 middle = Vec3.atCenterOf(target);
		Map<BlockPos, BlockPos> cameFrom = new HashMap<>();
		Map<BlockPos, Double> cost = new HashMap<>();
		Set<BlockPos> done = new HashSet<>();
		PriorityQueue<Place> open = new PriorityQueue<>((a, b) -> Double.compare(a.guess, b.guess));
		cost.put(start, 0.0);
		open.add(new Place(start, 0, 0));
		while (!open.isEmpty() && done.size() < MAX_PLACES) {
			BlockPos at = open.poll().pos;
			if (!done.add(at)) continue;
			double floor = floor(level, at);
			Vec3 stand = new Vec3(at.getX() + 0.5, floor, at.getZ() + 0.5);
			if (!avoid.contains(at) && aim(level, player, stand.add(0, EYES, 0), target, reach) != null) {
				List<Vec3> path = new ArrayList<>();
				for (BlockPos p = at; p != null; p = cameFrom.get(p)) path.add(new Vec3(p.getX() + 0.5, floor(level, p), p.getZ() + 0.5));
				Collections.reverse(path);
				return path;
			}
			for (int[] side : SIDES) {
				boolean diagonal = side[0] != 0 && side[1] != 0;
				BlockPos next = step(level, at, floor, side[0], side[1], diagonal);
				if (next == null || done.contains(next) || next.distManhattan(start) > MAX_AWAY) continue;
				double c = cost.get(at) + (diagonal ? 1.415 : 1) + (next.getY() != at.getY() ? 0.6 : 0);
				Double before = cost.get(next);
				if (before != null && before <= c) continue;
				cost.put(next, c);
				cameFrom.put(next, at);
				open.add(new Place(next, c, c + Math.max(0, Math.sqrt(next.distToCenterSqr(middle)) - reach)));
			}
		}
		return null;
	}

	/** The place you are standing on; at the edge of a block that can be the one next to you. */
	private static @Nullable BlockPos start(Level level, Vec3 pos) {
		BlockPos feet = BlockPos.containing(pos.x, pos.y + 0.01, pos.z);
		BlockPos best = null;
		double bestDistance = Double.MAX_VALUE;
		for (BlockPos p : BlockPos.betweenClosed(feet.offset(-1, -1, -1), feet.offset(1, 1, 1))) {
			double floor = floor(level, p);
			if (Double.isNaN(floor) || Math.abs(floor - pos.y) > 0.6) continue;
			double d = Vec3.atBottomCenterOf(p).distanceToSqr(pos.x, p.getY(), pos.z);
			if (d < bestDistance) {
				bestDistance = d;
				best = p.immutable();
			}
		}
		return best;
	}

	private static @Nullable BlockPos step(Level level, BlockPos at, double floor, int dx, int dz, boolean diagonal) {
		BlockPos next = at.offset(dx, 0, dz);
		double f = floor(level, next);
		if (diagonal) {
			// Only over level ground, and not around a corner.
			return near(f, floor) && near(floor(level, at.offset(dx, 0, 0)), floor) && near(floor(level, at.offset(0, 0, dz)), floor) ? next : null;
		}
		if (!Double.isNaN(f)) return f - floor <= 1.2 ? next : null;
		BlockPos up = next.above();
		double high = floor(level, up);
		if (!Double.isNaN(high)) return high - floor <= 1.2 && free(level, at.above(2)) ? up : null;
		if (!free(level, next) || !free(level, next.above())) return null;
		for (int down = 1; down <= 3; down++) {
			BlockPos low = next.below(down);
			if (!Double.isNaN(floor(level, low))) return low;
			if (!free(level, low)) return null;
		}
		return null;
	}

	private static boolean near(double a, double b) {
		return Math.abs(a - b) < 0.1; // false for NaN
	}

	private static boolean free(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return !hurts(state) && state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
	}

	private static boolean hurts(BlockState s) {
		return s.is(BlockTags.FIRE) || s.is(BlockTags.CAMPFIRES) || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.CACTUS) || s.is(Blocks.SWEET_BERRY_BUSH)
				|| s.is(Blocks.WITHER_ROSE) || s.is(Blocks.POWDER_SNOW) || s.is(Blocks.COBWEB) || s.is(Blocks.LAVA_CAULDRON)
				|| s.is(Blocks.NETHER_PORTAL) || s.is(Blocks.END_PORTAL) || s.is(Blocks.END_GATEWAY) || s.is(Blocks.POINTED_DRIPSTONE);
	}

	/** The height you stand at with your feet in this block, or NaN if you can't stand there. */
	static double floor(Level level, BlockPos pos) {
		if (!level.hasChunkAt(pos)) return Double.NaN;
		BlockState in = level.getBlockState(pos);
		if (hurts(in) || !in.getFluidState().isEmpty()) return Double.NaN;
		VoxelShape shape = in.getCollisionShape(level, pos);
		double floor;
		if (!shape.isEmpty()) {
			// A slab, a carpet, snow: you stand on it.
			AABB b = shape.bounds();
			if (b.maxY > 0.55 || !covers(b) || !free(level, pos.above(2))) return Double.NaN;
			floor = pos.getY() + b.maxY;
		} else {
			BlockPos under = pos.below();
			BlockState below = level.getBlockState(under);
			if (hurts(below) || below.is(Blocks.HOPPER) || below.is(BlockTags.CAULDRONS) || below.is(Blocks.COMPOSTER)) return Double.NaN;
			VoxelShape s = below.getCollisionShape(level, under);
			if (s.isEmpty()) return Double.NaN;
			AABB b = s.bounds();
			if (b.maxY < 0.87 || b.maxY > 1.01 || !covers(b)) return Double.NaN;
			floor = under.getY() + b.maxY;
		}
		return free(level, pos.above()) ? floor : Double.NaN;
	}

	private static boolean covers(AABB b) {
		return b.minX < 0.05 && b.minZ < 0.05 && b.maxX > 0.95 && b.maxZ > 0.95;
	}

	/** True if you can walk in a straight line over level ground from one point to the other. */
	static boolean straight(Level level, Vec3 from, Vec3 to) {
		if (!near(from.y, to.y)) return false;
		double length = Math.sqrt(from.distanceToSqr(to));
		int steps = (int) Math.ceil(length / 0.25);
		for (int i = 0; i <= steps; i++) {
			Vec3 p = from.lerp(to, steps == 0 ? 1 : (double) i / steps);
			for (int c = 0; c < 4; c++) {
				BlockPos cell = BlockPos.containing(p.x + (c % 2 == 0 ? -0.34 : 0.34), to.y + 0.01, p.z + (c < 2 ? -0.34 : 0.34));
				if (!near(floor(level, cell), to.y)) return false;
			}
		}
		return true;
	}

	/** Where to look to click this block from {@code eyes}, or null if it's too far away or something is in front. */
	static @Nullable Vec3 aim(Level level, Entity player, Vec3 eyes, BlockPos target, double reach) {
		if (eyes.distanceTo(Vec3.atCenterOf(target)) > reach + 1) return null;
		VoxelShape shape = level.getBlockState(target).getShape(level, target);
		if (shape.isEmpty()) return null;
		for (AABB box : shape.toAabbs()) {
			Vec3 p = box.move(target).getCenter();
			if (eyes.distanceTo(p) > reach) continue;
			BlockHitResult hit = clip(level, player, eyes, eyes.add(p.subtract(eyes).scale(1.05)));
			if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(target)) return p;
		}
		return null;
	}

	static BlockHitResult clip(Level level, Entity player, Vec3 from, Vec3 to) {
		return level.clip(new ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
	}
}
