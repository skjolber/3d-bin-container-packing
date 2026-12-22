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
			assertThat(grid.excludes(1, types[1][0], new DefaultPoint3D(x, 0, 0, 5, 0, 0))).as("start %d", x).isEqualTo(x > 0 && x < 4);
		}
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
}
