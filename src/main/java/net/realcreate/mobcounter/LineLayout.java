package net.realcreate.mobcounter;

import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.IntStream;

/**
 * Works out where stacks go when sorting in rows or in columns: every kind of item gets its own line (a row or a
 * column) if there is room, so a chest reads like a shelf. With more kinds than lines, small kinds share a line,
 * but a kind is still kept in one piece. No Minecraft code in here.
 */
final class LineLayout {
	private LineLayout() {}

	/**
	 * @param caps   how many slots each line has
	 * @param counts how many stacks each kind has, in sorted order
	 * @return for each kind, the place of each of its stacks as {line, cell}; null if the kinds can't be kept in
	 *         one piece (then the caller sorts normally)
	 */
	static int[][][] place(int[] caps, int[] counts) {
		int[] inOrder = IntStream.range(0, counts.length).toArray();
		int[][][] out = ownLines(caps, counts);
		if (out == null) out = shared(caps, counts, inOrder);
		if (out == null) {
			// Biggest kinds first packs tighter.
			int[] biggest = IntStream.of(inOrder).boxed().sorted(Comparator.comparingInt((Integer k) -> -counts[k]))
					.mapToInt(Integer::intValue).toArray();
			out = shared(caps, counts, biggest);
		}
		return out;
	}

	/** Every kind starts on a new line. */
	private static int[][][] ownLines(int[] caps, int[] counts) {
		int[][][] out = new int[counts.length][][];
		int line = 0;
		for (int k = 0; k < counts.length; k++) {
			line = fill(caps, new int[caps.length], counts[k], line, out, k);
			if (line < 0) return null;
		}
		return out;
	}

	/** A kind goes on the first line with room for all of it; one that needs several lines gets empty ones. */
	private static int[][][] shared(int[] caps, int[] counts, int[] order) {
		int[][][] out = new int[counts.length][][];
		int[] used = new int[caps.length];
		int widest = Arrays.stream(caps).max().orElse(0);
		for (int k : order) {
			boolean placed = false;
			for (int line = 0; line < caps.length && !placed; line++) {
				boolean fits = counts[k] <= widest ? caps[line] - used[line] >= counts[k] : used[line] == 0 && roomFrom(caps, used, line) >= counts[k];
				if (fits) placed = fill(caps, used, counts[k], line, out, k) >= 0;
			}
			if (!placed) return null;
		}
		return out;
	}

	/** Free slots from {@code line} on, over lines that are still empty. */
	private static int roomFrom(int[] caps, int[] used, int line) {
		int room = 0;
		for (int i = line; i < caps.length && used[i] == 0; i++) room += caps[i];
		return room;
	}

	/** Puts {@code count} stacks of kind {@code k} from {@code line} on; returns the line after the last one, or -1. */
	private static int fill(int[] caps, int[] used, int count, int line, int[][][] out, int k) {
		out[k] = new int[count][];
		int n = 0;
		while (n < count) {
			if (line >= caps.length) return -1;
			while (n < count && used[line] < caps[line]) out[k][n++] = new int[]{line, used[line]++};
			line++;
		}
		return line;
	}
}
