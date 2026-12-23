package com.github.skjolber.packing.packer.bruteforce.tree;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.Rotation;
import com.github.skjolber.packing.ep.points3d.DefaultPoint3D;

class BruteForceTreeGridTest {

	private static BoxStackValue[] box(int dx, int dy, int weight) {
		return Box.newBuilder()
				.withSize(dx, dy, 1)
				.withRotation(Rotation.newBuilder()
						.withBottomAtZeroDegrees()
						.build())
				.withWeight(weight)
				.build().getStackValues();
	}

	private static BruteForceTreeMultisets multisets(int[] counts) {
		int[] groupEnd = new int[counts.length];
		Arrays.fill(groupEnd, counts.length);
		return new BruteForceTreeMultisets(counts, groupEnd);
	}

	@Test
	void countsTheBoundaryOfOnlyOneBox() {
		// Four 3x3 squares meet at the centre of a 6x6 square. A 4x4 square must contain that point in its interior.
		//
		// +-----+-----+       +-------+---+
		// |     |     |       |       |   |
		// |     |     |       |       |   |
		// +-----*-----+       |     * |   |
		// |     |     |       +-------+   |
		// |     |     |       |           |
		// +-----+-----+       +-----------+
		Container container = Container.newBuilder()
				.withSize(6, 6, 1)
				.withEmptyWeight(1)
				.withMaxLoadWeight(10)
				.build();
		int[] counts = { 1, 4 };
		BruteForceTreeMultisets sets = multisets(counts);
		BruteForceTreeGrid grid = new BruteForceTreeGrid(counts, new BoxStackValue[][] { box(4, 4, 1), box(3, 3, 1) }, container, sets, 0, 0, 0, true);

		assertThat(grid.volumes[sets.fullKey]).isEqualTo(36);
		assertThat(grid.boxes[sets.fullKey]).isEqualTo(4);
		int large = sets.remove(sets.fullKey, 0);
		assertThat(grid.volumes[large]).isEqualTo(16);
		assertThat(grid.volumes[sets.remove(large, 1)]).isNegative();
	}

	@Test
	void onlyThePositionCoveringTheMarkIsExcluded() {
		// To beat the 4 alone, the 2 must leave the midpoint to the 4.
		//
		// 22|4444    both fit
		// .22|...    the 2 ends at the midpoint, leaving too little on either side
		// 4444|22    both fit
		Container container = Container.newBuilder()
				.withSize(6, 1, 1)
				.withEmptyWeight(1)
				.withMaxLoadWeight(10)
				.build();
		int[] counts = { 1, 1 };
		BoxStackValue[][] types = { box(4, 1, 1), box(2, 1, 1) };
		BruteForceTreeGrid grid = new BruteForceTreeGrid(counts, types, container, multisets(counts), 4, 1, 1, true);

		for (int x = 0; x <= 4; x++) {
			assertThat(grid.excludes(0, 1, types[1][0], new DefaultPoint3D(x, 0, 0, 5, 0, 0))).as("start %d", x).isEqualTo(x > 0 && x < 4);
		}
	}

	@Test
	void keepsEveryPositionOfAPackingOpen() {
		// Six boxes of length 2 in a row of 13: one cell is left, before any of the boxes or after them.
		//
		// 1122.33445566    the cell left after the second box
		Container container = Container.newBuilder()
				.withSize(13, 1, 1)
				.withEmptyWeight(1)
				.withMaxLoadWeight(10)
				.build();
		int[] counts = { 6 };
		BoxStackValue[] box = box(2, 1, 1);
		BruteForceTreeGrid grid = new BruteForceTreeGrid(counts, new BoxStackValue[][] { box }, container, multisets(counts), 10, 5, 5, true);

		// Every way to place all six in the row, left to right, is still open.
		for (int gap = 0; gap <= 6; gap++) {
			for (int i = 0; i < 6; i++) {
				DefaultPoint3D point = new DefaultPoint3D(2 * i + (i >= gap ? 1 : 0), 0, 0, 12, 0, 0);
				assertThat(grid.excludes(i, 0, box[0], point)).as("gap %d box %d", gap, i).isFalse();
				grid.place(i, 0, box[0], point);
			}
		}
	}

	@Test
	void countsWhatTheBoxesBeforeSpent() {
		// Four 5x2 and two 4x2 boxes in rectangles of about their area. Compare with the bound counted from its definition, for every pair of
		// positions of a 5x2 and a 4x2 box, when a better load needs all the boxes, or may leave out one of the smaller.
		int together = 0;
		int alone = 0;
		for (int dx = 12; dx <= 17; dx++) {
			for (int dy = 4; dy <= 5; dy++) {
				for (int best = 47; best <= 48; best++) {
					int[] excluded = comparePairs(dx, dy, best);
					together += excluded[0];
					alone += excluded[1];
				}
			}
		}
		assertThat(alone).isPositive();
		// some positions are excluded only because of the box before
		assertThat(together).isGreaterThan(alone);
	}

	/** @return the positions excluded with the first box placed, and those of them which are excluded without it too */
	private static int[] comparePairs(int dx, int dy, int best) {
		Container container = Container.newBuilder()
				.withSize(dx, dy, 1)
				.withEmptyWeight(1)
				.withMaxLoadWeight(100)
				.build();
		int[] counts = { 4, 2 };
		BoxStackValue[][] types = { box(5, 2, 1), box(4, 2, 1) };
		BruteForceTreeGrid grid = new BruteForceTreeGrid(counts, types, container, multisets(counts), best, 5, 5, true);
		int together = 0;
		int alone = 0;
		// the better loads leave out nothing, or one of the smaller boxes: where a grid rules one of them out, the grids after it do not count it
		if(5 * 2 * 4 + 4 * 2 * 2 > dx * dy || grid.getVolume(0) < 0 || (best < 48 && grid.getVolume(5) < 0)) {
			return new int[] { 0, 0 };
		}
		for (int x = 0; x <= dx - 5; x++) {
			for (int y = 0; y <= dy - 2; y++) {
				DefaultPoint3D first = new DefaultPoint3D(x, y, 0, dx - 1, dy - 1, 0);
				grid.place(0, 0, types[0][0], first);
				for (int x2 = 0; x2 <= dx - 4; x2++) {
					for (int y2 = 0; y2 <= dy - 2; y2++) {
						if(x2 < x + 5 && x < x2 + 4 && y2 < y + 2 && y < y2 + 2) {
							continue;
						}
						DefaultPoint3D second = new DefaultPoint3D(x2, y2, 0, dx - 1, dy - 1, 0);
						boolean excluded = grid.excludes(1, 1, types[1][0], second);
						assertThat(excluded).as("%dx%d best %d: %d,%d then %d,%d", dx, dy, best, x, y, x2, y2)
								.isEqualTo(excludes(new int[][] { { x, y, 5, 2 }, { x2, y2, 4, 2 } }, dx, dy, best + 1));
						if(excluded) {
							together++;
							if(grid.excludes(0, 1, types[1][0], second)) {
								alone++;
							}
						}
					}
				}
			}
		}
		return new int[] { together, alone };
	}

	/**
	 * The bound by its definition, for the boxes of the test above: whether in some grid the points inside the boxes placed, those on the boundary of one
	 * of them, and the fewest points inside the other boxes of the smallest better load are more than there are.
	 */
	private static boolean excludes(int[][] placed, int dx, int dy, long betterVolume) {
		int[][] sizes = { { 5, 2 }, { 4, 2 } };
		int[] counts = { 4, 2 };
		for (int kx = 0; kx <= 4; kx++) {
			for (int ky = 0; ky <= 4 && ky < dy; ky++) {
				if(kx + ky == 0) {
					continue;
				}
				long capacity = (long)(kx == 0 ? dx : kx) * (ky == 0 ? dy : ky);
				long[] fewest = new long[2];
				for (int t = 0; t < 2; t++) {
					fewest[t] = fewest(kx, sizes[t][0], dx) * fewest(ky, sizes[t][1], dy);
				}
				// the better loads
				long least = Long.MAX_VALUE;
				for (int a = 0; a <= counts[0]; a++) {
					for (int b = 0; b <= counts[1]; b++) {
						long volume = a * 10L + b * 8L;
						if(volume >= betterVolume && volume <= dx * dy) {
							least = Math.min(least, a * fewest[0] + b * fewest[1]);
						}
					}
				}
				long spare = capacity - least;
				if(least == Long.MAX_VALUE || spare > capacity / 8 && (spare > capacity / 2 || placed.length - 1 > 6 - 4)) {
					continue;
				}
				long spent = 0;
				long boundary = 0;
				for (int i = 0; i < placed.length; i++) {
					int[] b = placed[i];
					long open = count(kx, b[0], b[2], dx, false) * count(ky, b[1], b[3], dy, false);
					long closed = count(kx, b[0], b[2], dx, true) * count(ky, b[1], b[3], dy, true);
					spent += open - fewest[i];
					boundary = Math.max(boundary, closed - open);
				}
				if(spent + boundary > spare) {
					return true;
				}
			}
		}
		return false;
	}

	private static long fewest(int k, int side, int length) {
		long fewest = Long.MAX_VALUE;
		// also between the whole numbers, where the bound of a box is taken
		for (int start = 0; start <= (length - side) * 60; start++) {
			long count = 0;
			for (int m = 1; m <= k; m++) {
				long mark = 60L * length * m;
				if(mark > (long)start * (k + 1) && mark < (long)(start + side * 60) * (k + 1)) {
					count++;
				}
			}
			fewest = Math.min(fewest, k == 0 ? side : count);
		}
		return fewest;
	}

	private static long count(int k, int start, int side, int length, boolean ends) {
		if(k == 0) {
			return side;
		}
		long count = 0;
		for (int m = 1; m <= k; m++) {
			long mark = (long)length * m;
			long from = (long)start * (k + 1);
			long to = (long)(start + side) * (k + 1);
			if(ends ? mark >= from && mark <= to : mark > from && mark < to) {
				count++;
			}
		}
		return count;
	}

	@Test
	void aTurnCanMakeBothBoxesFit() {
		Container container = Container.newBuilder()
				.withSize(6, 4, 1)
				.withEmptyWeight(1)
				.withMaxLoadWeight(10)
				.build();
		int[] counts = { 0, 2, 0 };
		BruteForceTreeMultisets sets = multisets(counts);
		BoxStackValue[] rotations = Box.newBuilder()
				.withSize(4, 3, 1)
				.withWeight(1)
				.withRotate2D()
				.build().getStackValues();
		BruteForceTreeGrid grid = new BruteForceTreeGrid(counts, new BoxStackValue[][] { null, rotations, null }, container, sets, 0, 0, 0, true);

		int one = sets.remove(sets.fullKey, 1);
		int both = sets.remove(one, 1);
		assertThat(grid.volumes[sets.fullKey]).isEqualTo(24);
		assertThat(grid.volumes[one]).isEqualTo(24);
		assertThat(grid.volumes[both]).isEqualTo(24);
	}

	@Test
	void ordersCompletionsByVolumeThenWeightThenCount() {
		Container container = Container.newBuilder()
				.withSize(10, 1, 1)
				.withEmptyWeight(1)
				.withMaxLoadWeight(3)
				.build();
		int[] counts = { 1, 1, 2 };
		BruteForceTreeMultisets sets = multisets(counts);
		BruteForceTreeGrid grid = new BruteForceTreeGrid(counts, new BoxStackValue[][] { box(4, 1, 1), box(4, 1, 2), box(2, 1, 1) }, container, sets, 0, 0, 0, true);

		// 4 + 2 + 2 beats 4 + 4 at the same weight. After placing the heavier 4 only one box can follow.
		assertThat(grid.volumes[sets.fullKey]).isEqualTo(8);
		assertThat(grid.weights[sets.fullKey]).isEqualTo(3);
		assertThat(grid.boxes[sets.fullKey]).isEqualTo(3);
		int heavy = sets.remove(sets.fullKey, 1);
		assertThat(grid.volumes[heavy]).isEqualTo(8);
		assertThat(grid.boxes[heavy]).isEqualTo(2);
		assertThat(grid.volumes[sets.remove(heavy, 2)]).isEqualTo(6);
	}

	@Test
	void usesLongProductsForTheGridAndTheLoad() {
		Container container = Container.newBuilder()
				.withSize(2_000_000_000, 6, 1)
				.withEmptyWeight(1)
				.withMaxLoadWeight(10)
				.build();
		int[] counts = { 1, 1 };
		BruteForceTreeMultisets sets = multisets(counts);
		BruteForceTreeGrid grid = new BruteForceTreeGrid(counts, new BoxStackValue[][] { box(1_200_000_000, 4, 1), box(1_000_000_000, 3, 1) }, container, sets, 0, 0, 0, true);

		assertThat(grid.volumes[sets.fullKey]).isEqualTo(4_800_000_000L);
	}

	@Test
	void keepsPositionsOfHugeBoxes() {
		// the spare points and the fewest points of the first box add up to more than a long holds
		int dy = 1_500_000_000;
		int dz = 1_200_000_000;
		Container container = Container.newBuilder().withId("c").withEmptyWeight(1).withSize(5, dy, dz).withMaxLoadWeight(100).build();
		BoxStackValue[][] types = { { Box.newBuilder().withId("a").withSize(5, dy, dz).withWeight(1).build().getStackValue(0) },
				{ Box.newBuilder().withId("b").withSize(3, dy, dz).withWeight(1).build().getStackValue(0) } };
		int[] counts = { 1, 5 };
		BruteForceTreeGrid grid = new BruteForceTreeGrid(counts, types, container, multisets(counts), 0, 0, 0, true);
		DefaultPoint3D corner = new DefaultPoint3D(0, 0, 0, 4, dy - 1, dz - 1);
		assertThat(grid.excludes(0, 0, types[0][0], corner)).isFalse();
		assertThat(grid.excludes(0, 1, types[1][0], corner)).isFalse();
	}
}
