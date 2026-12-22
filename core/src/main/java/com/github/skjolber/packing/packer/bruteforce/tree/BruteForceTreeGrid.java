package com.github.skjolber.packing.packer.bruteforce.tree;

import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.ep.points3d.SimplePoint3D;

/**
 * An upper bound on the final load for each multiset of remaining boxes, independent of positions. A grid of points inside the container
 * must have enough points for all the boxes, each in its most favourable rotation. The interiors of the boxes are disjoint, and even the
 * boundary of one box is disjoint from the interiors of all the others. So we can count the boundary of the one box where it adds the most.
 * For example, in a 6 by 6 square a 4 by 4 square contains the centre and a 3 by 3 square at least touches it. The two cannot fit together.
 */
public final class BruteForceTreeGrid {

	private static final int MAX_MARKS = 4;

	/** A grid where a better load has little room to spare. Limits include the boundary of the box being placed. */
	private record TightGrid(int x, int y, int z, long[] limits, TightGrid next) {
	}

	private final int dx;
	private final int dy;
	private final int dz;
	private TightGrid tight;

	/** The best load including all the boxes already placed, or a negative volume if even those boxes cannot fit. */
	final long[] volumes;
	final long[] weights;
	final int[] boxes;

	BruteForceTreeGrid(int[] counts, BoxStackValue[][] rotations, Container container, BruteForceTreeMultisets multisets, long bestVolume, long bestWeight, int bestCount, boolean anyBest) {
		this(counts, rotations, container.getLoadDx(), container.getLoadDy(), container.getLoadDz(), container.getMaxLoadVolume(), container.getMaxLoadWeight(), multisets.fullKey,
				bestVolume, bestWeight, bestCount, anyBest);
	}

	/**
	 * The load bounds for a flat search, without position checks. The key is the mixed-radix number of boxes remaining, with the first type
	 * least significant and radix one plus the count of each type. There may be at most 4096 keys.
	 */
	public BruteForceTreeGrid(int[] counts, BoxStackValue[][] rotations, int dx, int dy, int dz, long maxLoadVolume, long maxLoadWeight) {
		this(counts, rotations, dx, dy, dz, maxLoadVolume, maxLoadWeight, fullKey(counts), -1L, 0L, 0, false);
	}

	private static int fullKey(int[] counts) {
		long keys = 1;
		for (int count : counts) {
			keys *= count + 1L;
			if(count < 0 || keys > BruteForceTreeBound.MAX_SUBSETS) {
				throw new IllegalArgumentException("Invalid multiset size");
			}
		}
		return (int)keys - 1;
	}

	/** @return the best total load volume allowed by the bounds, or a negative value for an impossible prefix */
	public long getVolume(int key) {
		return volumes[key];
	}

	/** @return the weight at the best volume */
	public long getWeight(int key) {
		return weights[key];
	}

	/** @return the number of boxes at the best volume and weight */
	public int getCount(int key) {
		return boxes[key];
	}

	private BruteForceTreeGrid(int[] counts, BoxStackValue[][] rotations, int dx, int dy, int dz, long maxLoadVolume, long maxLoadWeight, int full, long bestVolume, long bestWeight, int bestCount,
			boolean anyBest) {
		this.dx = dx;
		this.dy = dy;
		this.dz = dz;
		volumes = new long[full + 2];
		weights = new long[full + 2];
		boxes = new int[full + 2];

		// With a single group, subtracting a type's stride from the remaining key adds one box of the type to the load.
		boolean[] competitive = bestVolume < 0 ? null : new boolean[full + 1];
		int stride = 1;
		for (int t = 0; t < counts.length; t++) {
			if(counts[t] == 0) {
				continue;
			}
			long volume = rotations[t][0].getBox().getVolume();
			long weight = rotations[t][0].getBox().getWeight();
			int size = stride * (counts[t] + 1);
			for (int key = full - stride; key > full - size; key--) {
				int previous = key + stride;
				if(volumes[previous] < 0 || volume > maxLoadVolume - volumes[previous] || weight > maxLoadWeight - weights[previous]) {
					volumes[key] = -1L;
				} else {
					volumes[key] = volumes[previous] + volume;
					weights[key] = weights[previous] + weight;
					boxes[key] = boxes[previous] + 1;
					if(competitive != null) {
						competitive[key] = BruteForceTreeBound.compare(volumes[key], weights[key], boxes[key], bestVolume, bestWeight, bestCount) >= (anyBest ? 1 : 0);
					}
				}
			}
			stride = size;
		}

		long[] inside = new long[full + 1];
		long[] boundary = new long[full + 1];
		long[] minimum = new long[counts.length];
		// Zero keeps the ordinary length on that axis. Three ordinary lengths give the volume, checked above.
		for (int x = 0; x <= MAX_MARKS && x < dx; x++) {
			for (int y = 0; y <= MAX_MARKS && y < dy; y++) {
				for (int z = 0; z <= MAX_MARKS && z < dz; z++) {
					if(x + y + z != 0) {
						check(x, y, z, counts, rotations, competitive, inside, boundary, minimum);
					}
				}
			}
		}

		// For each type, let each load take the best score of adding any number of its remaining boxes.
		stride = 1;
		for (int count : counts) {
			int size = stride * (count + 1);
			for (int start = 0; start <= full; start += size) {
				for (int key = start + stride; key < start + size; key++) {
					int more = key - stride;
					if(BruteForceTreeBound.compare(volumes[more], weights[more], boxes[more], volumes[key], weights[key], boxes[key]) > 0) {
						volumes[key] = volumes[more];
						weights[key] = weights[more];
						boxes[key] = boxes[more];
					}
				}
			}
			stride = size;
		}
		// The search uses a separate key for no boxes remaining.
		volumes[full + 1] = volumes[0];
		weights[full + 1] = weights[0];
		boxes[full + 1] = boxes[0];
	}

	private void check(int x, int y, int z, int[] counts, BoxStackValue[][] rotations, boolean[] competitive, long[] inside, long[] boundary, long[] minimum) {
		long capacity = (long)(x == 0 ? dx : x) * (y == 0 ? dy : y) * (z == 0 ? dz : z);
		long least = Long.MAX_VALUE;
		int full = inside.length - 1;
		int stride = 1;
		for (int t = 0; t < counts.length; t++) {
			if(counts[t] == 0) {
				continue;
			}
			long open = Long.MAX_VALUE;
			long closed = Long.MAX_VALUE;
			for (BoxStackValue r : rotations[t]) {
				open = Math.min(open, open(x, r.getDx(), dx) * open(y, r.getDy(), dy) * open(z, r.getDz(), dz));
				closed = Math.min(closed, closed(x, r.getDx(), dx) * closed(y, r.getDy(), dy) * closed(z, r.getDz(), dz));
			}
			minimum[t] = open;
			int size = stride * (counts[t] + 1);
			for (int key = full - stride; key > full - size; key--) {
				if(volumes[key] < 0) {
					continue;
				}
				inside[key] = inside[key + stride] + open;
				boundary[key] = Math.max(boundary[key + stride], closed - open);
				if(inside[key] + boundary[key] > capacity) {
					volumes[key] = -1L;
				} else if(competitive != null && competitive[key]) {
					least = Math.min(least, inside[key]);
				}
			}
			stride = size;
		}

		// A placement may spend all the spare points above its type's minimum. The best can only improve, so this limit holds for the rest
		// of the search. Only keep grids with at most an eighth to spare to keep the cost per candidate low.
		if(least != Long.MAX_VALUE && capacity - least <= capacity / 8) {
			long[] limits = minimum.clone();
			for (int t = 0; t < limits.length; t++) {
				limits[t] += capacity - least;
			}
			tight = new TightGrid(x, y, z, limits, tight);
		}
	}

	boolean excludes(int type, BoxStackValue rotation, SimplePoint3D point) {
		for (TightGrid grid = tight; grid != null; grid = grid.next) {
			long covered = marks(grid.x, point.getMinX(), rotation.getDx(), dx) * marks(grid.y, point.getMinY(), rotation.getDy(), dy) * marks(grid.z, point.getMinZ(), rotation.getDz(), dz);
			if(covered > grid.limits[type]) {
				return true;
			}
		}
		return false;
	}

	/** The marks in the closed interval, from the first at or after the start through the last at or before the end. */
	private static long marks(int k, int start, int side, int length) {
		if(k == 0) {
			return side;
		}
		long before = start == 0 ? 0 : (start * (k + 1L) - 1L) / length;
		return Math.min(k, (start + side) * (k + 1L) / length) - before;
	}

	/** With k marks at multiples of length / (k + 1), an open interval covers at least ceil(side / spacing) - 1 marks. */
	private static long open(int k, int side, int length) {
		return k == 0 ? side : ((k + 1L) * side - 1L) / length;
	}

	/** Including the ends gives at least floor(side / spacing) marks, up to all k. */
	private static long closed(int k, int side, int length) {
		return k == 0 ? side : Math.min(k, (k + 1L) * side / length);
	}
}
