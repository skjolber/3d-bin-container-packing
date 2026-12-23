package com.github.skjolber.packing.packer.bruteforce.tree;

import java.math.BigInteger;
import java.util.Arrays;

import com.github.skjolber.packing.api.interrupt.PackagerInterruptSupplier;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptedException;
import com.github.skjolber.packing.packer.bruteforce.StepLimitPackagerInterruptSupplier;

/**
 * Do all the boxes fit in the container, and where. Rather than positions, this search chooses a rotation for each box and, for each pair of boxes,
 * an axis along which they are beside each other:
 *
 * <pre>
 *   +--------+
 *   |b b c c |     a and b: beside each other along y
 *   |b b c c |     a and c: along y
 *   |a a a   |     b and c: along x, so their widths must fit together
 *   +--------+
 * </pre>
 *
 * Boxes which are pairwise beside each other along an axis are in a row there, so their lengths together must fit the container; a choice which
 * makes a longer row is refused. Once all pairs have an axis, the axes are independent of each other, and on each the boxes are put in order.
 * <p>
 * So one choice stands for all the positions with the same relations, which makes it quick to show that the boxes do not fit, where the search of
 * the positions ({@link BruteForceTreeSearch}) must try them all. That one is often quicker to find an arrangement, so it runs first, and goes on
 * when this search gives up.
 * <p>
 * Only sizes and rotations are considered: not support, load limits, obstacles, initial points, groups or orders. There is no result for a part of
 * the boxes. Every box stands on the floor or on another box.
 * <p>
 * An instance is for one search.
 */
final class BruteForceTreeRelations {

	/** the sets of boxes in a row are bit sets of 2^boxes bits */
	static final int MAX_BOXES = 10;

	/** the choices to a step of the search limit, see {@link StepLimitPackagerInterruptSupplier}: a choice is much less work than a node of the tree */
	static final int CHOICES_PER_STEP = 64;

	/** the choices after which the search is bounded by volume: most searches end sooner, and the bound takes some time to make */
	static final long BOUND_AFTER = 2_000L;

	/** the search has given up */
	private static final class GivenUp extends RuntimeException {

		private static final long serialVersionUID = 1L;
		private static final GivenUp INSTANCE = new GivenUp();

		private GivenUp() {
			super(null, null, false, false);
		}
	}

	enum Answer {
		FITS, DOES_NOT_FIT, UNKNOWN
	}

	private final int n;
	private final int[] limit;
	/** per level (the boxes, largest first), the box and its distinct rotations which fit */
	private final int[] boxAt;
	private final int[][][] rotations;
	private final int[][] rotationIndex;
	/** the previous level with an identical box, or -1 */
	private final int[] twin;
	private final long maxNodes;
	private final PackagerInterruptSupplier interrupt;

	/**
	 * Per axis, bit S is set when the levels in S are in a row. The sets with level k as the highest are the bits from 2^k, and those of them where j is
	 * the next highest the 2^j bits from 2^k + 2^j: the sets T below j which are in a row with k and with j. So a choice for the pair is one AND.
	 */
	private final long[][] rows;
	private final int[][] rowLength;
	/** per axis and level, the levels beside it */
	private final int[][] beside;
	private final int[] chosen;
	private final int[][] length;
	private final int[][] start;

	private final long boundAfter;
	/** per measure, what is left of the container when each box takes its least, or null before the bound is made */
	private long[] slack;
	/** per level, rotation and measure, how much more than the least the box takes */
	private long[][][] excess;
	/** per level and measure, what the rotations of the levels before it take more than the least */
	private long[][] used;
	/** the bound has shown that the boxes do not fit */
	private boolean hopeless;

	private long nodes;
	private long orderNodes;

	/**
	 * @param container the size of the container
	 * @param boxes per box and rotation, the size
	 * @param maxNodes the choices after which to give up
	 */
	BruteForceTreeRelations(int[] container, int[][][] boxes, long maxNodes, PackagerInterruptSupplier interrupt) {
		this(container, boxes, maxNodes, BOUND_AFTER, interrupt);
	}

	/** @param boundAfter the choices after which to bound the search by volume, or -1 */
	BruteForceTreeRelations(int[] container, int[][][] boxes, long maxNodes, long boundAfter, PackagerInterruptSupplier interrupt) {
		if(boxes.length > MAX_BOXES) {
			throw new IllegalArgumentException("Expected at most " + MAX_BOXES + " boxes, found " + boxes.length);
		}
		this.n = boxes.length;
		this.limit = container.clone();
		this.maxNodes = maxNodes;
		this.interrupt = interrupt;
		this.boundAfter = boundAfter;
		this.boxAt = new int[n];
		this.rotations = new int[n][][];
		this.rotationIndex = new int[n][];
		this.twin = new int[n];
		this.chosen = new int[n];
		this.length = new int[3][n];
		this.start = new int[3][n];
		this.beside = new int[3][n];
		this.rowLength = new int[3][1 << n];
		this.rows = new long[3][Math.max(1, (1 << n) >> 6)];

		for (int i = 0; i < n; i++) {
			int j = i;
			while (j > 0 && volume(boxes[boxAt[j - 1]]) < volume(boxes[i])) {
				boxAt[j] = boxAt[j - 1];
				j--;
			}
			boxAt[j] = i;
		}
		for (int k = 0; k < n; k++) {
			distinctRotations(k, boxes[boxAt[k]]);
		}
		for (int k = 0; k < n; k++) {
			twin[k] = -1;
			// not the first box, which mirrored rotations are left out for
			for (int j = k - 1; j > 0; j--) {
				if(Arrays.deepEquals(rotations[j], rotations[k])) {
					twin[k] = j;
					break;
				}
			}
		}
		if(n > 0) {
			skipMirrored();
		}
	}

	private static BigInteger volume(int[] size) {
		return BigInteger.valueOf(size[0]).multiply(BigInteger.valueOf(size[1])).multiply(BigInteger.valueOf(size[2]));
	}

	/** for the order of the boxes only, which any value will do for */
	private static long volume(int[][] box) {
		return box.length == 0 ? 0L : (long)box[0][0] * box[0][1] * box[0][2];
	}

	private void distinctRotations(int k, int[][] all) {
		int[][] result = new int[all.length][];
		int[] indexes = new int[all.length];
		int count = 0;
		for (int r = 0; r < all.length; r++) {
			int[] size = all[r];
			boolean use = size[0] <= limit[0] && size[1] <= limit[1] && size[2] <= limit[2];
			for (int i = 0; use && i < count; i++) {
				use = !Arrays.equals(result[i], size);
			}
			if(use) {
				result[count] = size.clone();
				indexes[count++] = r;
			}
		}
		result = Arrays.copyOf(result, count);
		// the same order for identical boxes, whatever the order they came in
		for (int i = 1; i < count; i++) {
			for (int j = i; j > 0 && Arrays.compare(result[j - 1], result[j]) > 0; j--) {
				int[] size = result[j];
				result[j] = result[j - 1];
				result[j - 1] = size;
				int index = indexes[j];
				indexes[j] = indexes[j - 1];
				indexes[j - 1] = index;
			}
		}
		rotations[k] = result;
		rotationIndex[k] = Arrays.copyOf(indexes, count);
	}

	/** Exchanging axes on which the container is equally long mirrors a packing, if every box can be turned that way: one rotation of the first box of each such set is enough. */
	private void skipMirrored() {
		int[][] permutations = { { 1, 0, 2 }, { 2, 1, 0 }, { 0, 2, 1 }, { 1, 2, 0 }, { 2, 0, 1 } };
		boolean[] skip = new boolean[rotations[0].length];
		for (int[] p : permutations) {
			if(limit[p[0]] != limit[0] || limit[p[1]] != limit[1] || limit[p[2]] != limit[2] || !isClosed(p)) {
				continue;
			}
			for (int r = 0; r < skip.length; r++) {
				if(find(rotations[0], rotations[0][r], p) < r) {
					skip[r] = true;
				}
			}
		}
		int count = 0;
		for (int r = 0; r < skip.length; r++) {
			if(!skip[r]) {
				rotations[0][count] = rotations[0][r];
				rotationIndex[0][count++] = rotationIndex[0][r];
			}
		}
		rotations[0] = Arrays.copyOf(rotations[0], count);
	}

	private boolean isClosed(int[] p) {
		for (int[][] box : rotations) {
			for (int[] size : box) {
				if(find(box, size, p) == -1) {
					return false;
				}
			}
		}
		return true;
	}

	private static int find(int[][] box, int[] size, int[] p) {
		for (int r = 0; r < box.length; r++) {
			if(box[r][0] == size[p[0]] && box[r][1] == size[p[1]] && box[r][2] == size[p[2]]) {
				return r;
			}
		}
		return -1;
	}

	/** @return whether all the boxes fit; if so, the rotations and positions are available */
	Answer search() throws PackagerInterruptedException {
		try {
			return fits() ? Answer.FITS : Answer.DOES_NOT_FIT;
		} catch (GivenUp e) {
			return Answer.UNKNOWN;
		}
	}

	private boolean fits() throws PackagerInterruptedException {
		// exact: the volume of a large container is more than a long holds
		BigInteger volume = BigInteger.ZERO;
		for (int[][] box : rotations) {
			if(box.length == 0) {
				return false;
			}
			volume = volume.add(volume(box[0]));
		}
		if(volume.compareTo(volume(limit)) > 0) {
			return false;
		}
		if(!turn(0)) {
			return false;
		}
		settle();
		return true;
	}

	private void step() throws PackagerInterruptedException {
		if(nodes == maxNodes) {
			throw GivenUp.INSTANCE;
		}
		if(nodes++ % CHOICES_PER_STEP == 0 && StepLimitPackagerInterruptSupplier.step(interrupt)) {
			throw new PackagerInterruptedException();
		}
	}

	/** choose the rotation of level k */
	private boolean turn(int k) throws PackagerInterruptedException {
		if(k == n) {
			return true;
		}
		int first = twin[k] == -1 ? 0 : chosen[twin[k]];
		for (int r = first; r < rotations[k].length; r++) {
			step();
			if(slack == null && boundAfter >= 0 && nodes > boundAfter) {
				bound(k);
			}
			if(hopeless) {
				return false;
			}
			if(slack != null && !isWithinBound(k, r)) {
				continue;
			}
			chosen[k] = r;
			int bit = 1 << k;
			for (int a = 0; a < 3; a++) {
				int size = rotations[k][r][a];
				length[a][k] = size;
				beside[a][k] = 0;
				rowLength[a][bit] = size;
				rows[a][bit >> 6] |= 1L << bit;
			}
			boolean found = relate(k, 0);
			if(found) {
				return true;
			}
			for (int a = 0; a < 3; a++) {
				rows[a][bit >> 6] &= ~(1L << bit);
			}
		}
		return false;
	}

	/**
	 * Lengths can be replaced by others for which boxes in a row which fit still fit; the volumes of the replaced boxes must then fit, too. For k from 1
	 * to 3, a length is replaced by how many whole (k + 1)-ths of the container go into it, divided by k, or kept if that is exact
	 * (Fekete and Schepers). One such measure per axis: the boxes must fit by each combination of them.
	 */
	private void bound(int level) {
		// the most boxes in a row on each axis: boxes which do not overlap have different places in the grid
		long grid = 1L;
		for (int a = 0; a < 3; a++) {
			int[] shortest = new int[n];
			for (int k = 0; k < n; k++) {
				shortest[k] = Integer.MAX_VALUE;
				for (int[] size : rotations[k]) {
					shortest[k] = Math.min(shortest[k], size[a]);
				}
			}
			Arrays.sort(shortest);
			int count = 0;
			for (long sum = 0L; count < n && (sum += shortest[count]) <= limit[a];) {
				count++;
			}
			grid *= count;
		}
		if(grid < n) {
			hopeless = true;
			return;
		}
		// the plain lengths only where the sums of the volumes are far from overflow
		int from = volume(limit).bitLength() < 58 ? 0 : 1;
		int per = 4 - from;
		int measures = per * per * per;
		long[] left = new long[measures];
		excess = new long[n][][];
		used = new long[n + 1][measures];
		for (int m = 0; m < measures; m++) {
			left[m] = 1L;
			for (int a = 0, code = m; a < 3; a++, code /= per) {
				int k = from + code % per;
				left[m] *= k == 0 ? limit[a] : k * (k + 1);
			}
		}
		for (int i = 0; i < n; i++) {
			excess[i] = new long[rotations[i].length][measures];
			for (int m = 0; m < measures; m++) {
				long least = Long.MAX_VALUE;
				for (int r = 0; r < rotations[i].length; r++) {
					long value = 1L;
					for (int a = 0, code = m; a < 3; a++, code /= per) {
						value *= measure(from + code % per, rotations[i][r][a], limit[a]);
					}
					excess[i][r][m] = value;
					least = Math.min(least, value);
				}
				for (long[] values : excess[i]) {
					values[m] -= least;
				}
				left[m] -= least;
				hopeless |= left[m] < 0;
			}
		}
		slack = left;
		for (int i = 0; i < level; i++) {
			for (int m = 0; m < measures; m++) {
				used[i + 1][m] = used[i][m] + excess[i][chosen[i]][m];
			}
		}
	}

	/** @return the length by measure k, where the container has k * (k + 1) */
	private static long measure(int k, int size, int container) {
		if(k == 0) {
			return size;
		}
		long scaled = (long)(k + 1) * size;
		long times = scaled / container;
		return scaled % container == 0 ? times * k : times * (k + 1);
	}

	private boolean isWithinBound(int k, int r) {
		long[] before = used[k];
		long[] after = used[k + 1];
		long[] more = excess[k][r];
		boolean within = true;
		for (int m = 0; m < slack.length; m++) {
			after[m] = before[m] + more[m];
			within &= after[m] <= slack[m];
		}
		return within;
	}

	/** choose the axis of levels j and k */
	private boolean relate(int k, int j) throws PackagerInterruptedException {
		if(j == k) {
			// up to four boxes in rows which fit can always be put in order; the last level gives the positions, too
			boolean last = k == n - 1;
			if(last || k >= 4) {
				for (int a = 0; a < 3; a++) {
					if((last || beside[a][k] != 0) && !order(a, k + 1)) {
						return false;
					}
				}
			}
			return turn(k + 1);
		}
		for (int a = 0; a < 3 && !hopeless; a++) {
			if(length[a][j] > limit[a] - length[a][k]) {
				continue;
			}
			step();
			if(addRows(a, k, j)) {
				beside[a][k] |= 1 << j;
				beside[a][j] |= 1 << k;
				if(relate(k, j + 1)) {
					return true;
				}
				beside[a][k] &= ~(1 << j);
				beside[a][j] &= ~(1 << k);
			}
			clearRows(a, k, j);
		}
		return false;
	}

	private boolean addRows(int a, int k, int j) {
		long[] set = rows[a];
		int[] sums = rowLength[a];
		int max = limit[a] - length[a][k];
		int from = 1 << k;
		int next = 1 << j;
		if(j < 6) {
			long mask = (1L << next) - 1;
			long added = (set[from >> 6] >>> from) & (set[0] >>> next) & mask;
			set[from >> 6] |= added << (from + next);
			return addLengths(sums, added, next, from, max);
		}
		int words = next >> 6;
		for (int w = 0; w < words; w++) {
			long added = set[(from >> 6) + w] & set[words + w];
			set[(from >> 6) + words + w] = added;
			if(!addLengths(sums, added, next + (w << 6), from, max)) {
				return false;
			}
		}
		return true;
	}

	/** the rows T of the bits, at the offset, get the level of the bit from */
	private static boolean addLengths(int[] sums, long bits, int offset, int from, int max) {
		while (bits != 0L) {
			int t = offset + Long.numberOfTrailingZeros(bits);
			if(sums[t] > max) {
				return false;
			}
			sums[from + t] = sums[t] + sums[from];
			bits &= bits - 1;
		}
		return true;
	}

	private void clearRows(int a, int k, int j) {
		int from = (1 << k) + (1 << j);
		if(j < 6) {
			rows[a][from >> 6] &= ~(((1L << (1 << j)) - 1) << from);
		} else {
			Arrays.fill(rows[a], from >> 6, (from + (1 << j)) >> 6, 0L);
		}
	}

	/** put the first levels in order along the axis: beside each other where they must be, within the container */
	private boolean order(int a, int count) throws PackagerInterruptedException {
		int all = (1 << count) - 1;
		Arrays.fill(start[a], 0, count, 0);
		int left = 0;
		for (int u = 0; u < count; u++) {
			if((beside[a][u] & all) != 0) {
				left |= 1 << u;
			}
		}
		return order(a, all, left, 0, -1);
	}

	/**
	 * Place the levels left, in the order of their starts (and among equal starts their numbers): each at the end of the last level beside it.
	 */
	private boolean order(int a, int all, int left, int lastStart, int last) throws PackagerInterruptedException {
		int[] starts = start[a];
		int[] sizes = length[a];
		// a level which nothing left is beside: nothing depends on it, so it is no choice
		for (int bits = left; bits != 0; bits &= bits - 1) {
			int u = Integer.numberOfTrailingZeros(bits);
			if((beside[a][u] & left) == 0) {
				left &= ~(1 << u);
			}
		}
		if(left == 0) {
			return true;
		}
		int tried = 0;
		while (true) {
			// the earliest one not tried
			int v = -1;
			for (int bits = left & ~tried; bits != 0; bits &= bits - 1) {
				int u = Integer.numberOfTrailingZeros(bits);
				if((starts[u] > lastStart || starts[u] == lastStart && u > last) && (v == -1 || starts[u] < starts[v])) {
					v = u;
				}
			}
			if(v == -1) {
				return false;
			}
			tried |= 1 << v;
			orderNodes++;
			step();
			int end = starts[v] + sizes[v];
			int rest = left & ~(1 << v);
			int after = beside[a][v] & rest;
			boolean fits = true;
			for (int bits = after; fits && bits != 0; bits &= bits - 1) {
				int u = Integer.numberOfTrailingZeros(bits);
				fits = Math.max(end, starts[u]) <= limit[a] - sizes[u];
			}
			if(!fits) {
				continue;
			}
			int[] saved = starts.clone();
			for (int bits = after; bits != 0; bits &= bits - 1) {
				int u = Integer.numberOfTrailingZeros(bits);
				starts[u] = Math.max(end, starts[u]);
			}
			if(order(a, all, rest, starts[v], v)) {
				return true;
			}
			System.arraycopy(saved, 0, starts, 0, saved.length);
		}
	}

	/** let the boxes down, the lowest first, each until it stands on another or on the floor */
	private void settle() {
		int done = 0;
		for (int i = 0; i < n; i++) {
			int k = -1;
			for (int u = 0; u < n; u++) {
				if((done & (1 << u)) == 0 && (k == -1 || start[2][u] < start[2][k])) {
					k = u;
				}
			}
			int z = 0;
			for (int u = 0; u < n; u++) {
				if((done & (1 << u)) != 0 && overlaps(0, u, k) && overlaps(1, u, k)) {
					z = Math.max(z, start[2][u] + length[2][u]);
				}
			}
			start[2][k] = z;
			done |= 1 << k;
		}
	}

	private boolean overlaps(int a, int u, int v) {
		return start[a][u] < start[a][v] + length[a][v] && start[a][v] < start[a][u] + length[a][u];
	}

	/** @return per box, in the order given, the index of its rotation, and its position (x, y, z) */
	int[][] getPlacements() {
		int[][] result = new int[n][];
		for (int k = 0; k < n; k++) {
			result[boxAt[k]] = new int[] { rotationIndex[k][chosen[k]], start[0][k], start[1][k], start[2][k] };
		}
		return result;
	}

	/** @return the choices tried: rotations, axes, and boxes put in order */
	long getNodes() {
		return nodes;
	}

	/** @return the boxes put in order, a part of the nodes */
	long getOrderNodes() {
		return orderNodes;
	}
}
