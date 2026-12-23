package com.github.skjolber.packing.packer.bruteforce.tree;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.github.skjolber.packing.api.BoxStackValue;

/**
 * Shows for some choices of the rotations that the boxes do not fit, from their volumes only.
 * <p>
 * The volumes of the boxes must fit the container, and so they must when the boxes are measured in another way, as long as boxes in a row which fit
 * the container still fit it. For example, count only the boxes longer than half of the container: at most one of them fits in a row, so the length
 * of such a box can count as the whole container, that of a shorter one as nothing, and exactly half as half. See Fekete and Schepers, "New classes of fast lower bounds
 * for bin packing problems" (2001).
 * <p>
 * There are a few ways to measure a length, and each axis can use any of them. There is a {@link ScaledVolumeCheck} for each such combination, and
 * the boxes must pass them all.
 */
final class BruteForceTreeRelationBound {

	/** the number of ways to measure a length: as it is, and in halves, thirds and quarters of the container */
	private static final int SCALES = 4;
	/** the volumes in a smaller container can be added up without overflow, as they are */
	private static final double MAX_VOLUME = 1L << 58;

	/** Checks that the volumes of the boxes fit the container, when the lengths along each axis are measured in a certain way. */
	private static final class ScaledVolumeCheck {

		/** what is left of the container when each box has the rotation in which it takes the least */
		private long spare;
		/** per box and rotation, how much more than the least it takes */
		private final long[][] extra;
		/** per box, how much of the spare volume the boxes before it take */
		private final long[] used;

		private ScaledVolumeCheck(int[] container, BoxStackValue[][] boxes, int[] scales) {
			this.extra = new long[boxes.length][];
			this.used = new long[boxes.length + 1];
			this.spare = 1L;
			for (int axis = 0; axis < 3; axis++) {
				spare *= scale(container[axis], container[axis], scales[axis]);
			}
			for (int box = 0; box < extra.length; box++) {
				long[] volumes = Arrays.stream(boxes[box]).mapToLong(rotation -> volume(rotation, container, scales)).toArray();
				long least = Arrays.stream(volumes).min().orElseThrow();
				extra[box] = Arrays.stream(volumes).map(volume -> volume - least).toArray();
				spare -= least;
			}
		}

		private static long volume(BoxStackValue rotation, int[] container, int[] scales) {
			long volume = 1L;
			for (int axis = 0; axis < 3; axis++) {
				volume *= scale(BruteForceTreeSymmetry.side(rotation, axis), container[axis], scales[axis]);
			}
			return volume;
		}

		/**
		 * @param scale 0 for the length as it is, or k to count the whole (k + 1)-ths of the container in it
		 * @return the measured length: the container has k * (k + 1)
		 */
		private static long scale(int length, int container, int scale) {
			if(scale == 0) {
				return length;
			}
			long parts = (long)(scale + 1) * length;
			long whole = parts / container;
			// a length of exactly so many parts keeps its share of the container; any other is rounded down, and each part counts as a k-th
			return parts % container == 0 ? whole * scale : whole * (scale + 1);
		}

		private boolean choose(int box, int rotation) {
			used[box + 1] = used[box] + extra[box][rotation];
			return used[box + 1] <= spare;
		}
	}

	private final List<ScaledVolumeCheck> checks = new ArrayList<>();
	private final boolean exceeded;

	BruteForceTreeRelationBound(int[] container, BoxStackValue[][] boxes) {
		int first = (double)container[0] * container[1] * container[2] < MAX_VOLUME ? 0 : 1;
		for (int x = first; x < SCALES; x++) {
			for (int y = first; y < SCALES; y++) {
				for (int z = first; z < SCALES; z++) {
					checks.add(new ScaledVolumeCheck(container, boxes, new int[] { x, y, z }));
				}
			}
		}
		this.exceeded = isMoreThanRows(container, boxes) || checks.stream().anyMatch(check -> check.spare < 0L);
	}

	/** If at most 2, 3 and 1 boxes fit in a row along the axes, at most 2 * 3 * 1 boxes fit the container. */
	private static boolean isMoreThanRows(int[] container, BoxStackValue[][] boxes) {
		long most = 1L;
		for (int axis = 0; axis < 3; axis++) {
			most *= mostInRow(container[axis], axis, boxes);
		}
		return boxes.length > most;
	}

	private static int mostInRow(int container, int axis, BoxStackValue[][] boxes) {
		int[] shortest = Arrays.stream(boxes)
				.mapToInt(box -> Arrays.stream(box).mapToInt(rotation -> BruteForceTreeSymmetry.side(rotation, axis)).min().orElseThrow())
				.sorted().toArray();
		int count = 0;
		long length = 0L;
		for (int next : shortest) {
			length += next;
			if(length > container) {
				break;
			}
			count++;
		}
		return count;
	}

	/** @return whether the boxes do not fit in any rotations */
	boolean isExceeded() {
		return exceeded;
	}

	/**
	 * Choose the rotation of the box, after those of the boxes before it.
	 *
	 * @return false if the boxes do not fit with these rotations, whatever those of the boxes after it
	 */
	boolean choose(int box, int rotation) {
		for (ScaledVolumeCheck check : checks) {
			if(!check.choose(box, rotation)) {
				return false;
			}
		}
		return true;
	}
}
