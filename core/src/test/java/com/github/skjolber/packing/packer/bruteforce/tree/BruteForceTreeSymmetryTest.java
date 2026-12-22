package com.github.skjolber.packing.packer.bruteforce.tree;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;

import org.eclipse.collections.impl.list.mutable.primitive.IntArrayList;
import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxItemGroup;
import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerAccess;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.Order;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.Rotation;
import com.github.skjolber.packing.ep.points3d.DefaultPoint3D;
import com.github.skjolber.packing.packer.AbstractPackager;
import com.github.skjolber.packing.packer.bruteforce.BruteForcePackager;
import com.github.skjolber.packing.packer.bruteforce.ParallelBruteForcePackager;

/**
 * In containers with equal sides the search tries only one of the rotations of the first box which mirror each other: the value is the one of the
 * search of all of them, also where something in the problem keeps an arrangement from being mirrored.
 */
class BruteForceTreeSymmetryTest {

	private static final long INTERRUPT_MILLIS = 60_000L;

	private static final Rotation FIXED = Rotation.newBuilder().withBottomAtZeroDegrees().build();

	/** which sides of the container are equal */
	private enum Shape {
		WIDTH_DEPTH, WIDTH_HEIGHT, DEPTH_HEIGHT, CUBE
	}

	/** a problem with a container of the shape, which usually does not hold all the boxes */
	private static final class Problem {

		private final int[] size = new int[3];
		private final List<BoxItem> boxItems = new ArrayList<>();
		private final Random random;

		private Problem(int seed, Shape shape, Consumer<Box.Builder> configure) {
			random = new Random(seed);
			for (int i = 0; i < 3; i++) {
				size[i] = 3 + random.nextInt(4);
			}
			if(shape != Shape.DEPTH_HEIGHT && shape != Shape.WIDTH_HEIGHT) {
				size[1] = size[0];
			}
			if(shape != Shape.WIDTH_DEPTH) {
				size[2] = shape == Shape.DEPTH_HEIGHT ? size[1] : size[0];
			}
			int max = Math.max(size[0], Math.max(size[1], size[2]));
			for (int left = 4 + random.nextInt(3); left > 0;) {
				int count = Math.min(left, 1 + random.nextInt(2));
				left -= count;
				Box.Builder builder = Box.newBuilder().withId("b" + boxItems.size()).withSize(1 + random.nextInt(max), 1 + random.nextInt(max), 1 + random.nextInt(max)).withWeight(1);
				configure.accept(builder);
				boxItems.add(new BoxItem(builder.build(), count));
			}
		}

		private Container container(ContainerAccess access) {
			return Container.newBuilder().withId("c").withEmptyWeight(1).withSize(size[0], size[1], size[2]).withMaxLoadWeight(1000).withAccess(access).build();
		}

		private List<BoxItem> copy() {
			List<BoxItem> result = new ArrayList<>();
			for (BoxItem boxItem : boxItems) {
				result.add(new BoxItem(boxItem.getBox(), boxItem.getCount()));
			}
			return result;
		}
	}

	private interface Pack {

		PackagerResult pack(AbstractPackager<?> packager, Problem problem);
	}

	private static PackagerResult plain(AbstractPackager<?> packager, Problem problem) {
		return packager.newResultBuilder().withContainerItems(new ContainerItem(problem.container(ContainerAccess.ANY), 8)).withBoxItems(problem.copy()).withMaxContainerCount(8)
				.withInterruptDuration(INTERRUPT_MILLIS).build();
	}

	/** compare the value with the one of the exact search, which tries every rotation */
	private static void compare(int seeds, Shape shape, Consumer<Box.Builder> box, UnaryOperator<BruteForcePackager.Builder> configure, Pack pack) {
		BruteForcePackager all = configure.apply(BruteForcePackager.newBuilder()).withTreeSearchMinBoxes(1).withTreeSearchAnyBest(false).build();
		BruteForcePackager one = configure.apply(BruteForcePackager.newBuilder()).withTreeSearchMinBoxes(1).build();
		try {
			int packed = 0;
			for (int seed = 0; seed < seeds; seed++) {
				Problem problem = new Problem(seed, shape, box);
				String expected = BruteForceTreeSearchTest.describeValues(pack.pack(all, problem));
				assertThat(BruteForceTreeSearchTest.describeValues(pack.pack(one, problem))).as(shape + " seed " + seed).isEqualTo(expected);
				packed += expected.isEmpty() ? 0 : 1;
			}
			// a result which does not hold all the boxes is empty, and compares nothing
			assertThat(packed).isGreaterThan(seeds / 4);
		} finally {
			all.close();
			one.close();
		}
	}

	@Test
	void sameValues() {
		for (Shape shape : Shape.values()) {
			compare(150, shape, Box.Builder::withRotate3D, b -> b, BruteForceTreeSymmetryTest::plain);
			compare(100, shape, Box.Builder::withRotate2D, b -> b, BruteForceTreeSymmetryTest::plain);
		}
	}

	@Test
	void sameValuesWithBoxesWhichDoNotRotate() {
		for (Shape shape : Shape.values()) {
			int[] boxes = { 0 };
			compare(150, shape, b -> {
				b.withRotation(boxes[0]++ % 3 == 0 ? FIXED : Rotation.THREE_D);
			}, b -> b, BruteForceTreeSymmetryTest::plain);
		}
	}

	@Test
	void sameValuesWithFullSupport() {
		for (Shape shape : Shape.values()) {
			compare(300, shape, Box.Builder::withRotate3D, b -> b.withRequireFullSupport(true), BruteForceTreeSymmetryTest::plain);
		}
	}

	@Test
	void sameValuesWithAPointFilter() {
		// a filter which prefers one side
		compare(150, Shape.WIDTH_DEPTH, Box.Builder::withRotate3D, b -> b.withPointFilter((calculator, stackValue) -> {
			IntArrayList indexes = new IntArrayList();
			IntStream.range(0, calculator.size()).filter(i -> calculator.get(i).fits3D(stackValue) && calculator.get(i).getMinX() <= calculator.get(i).getMinY()).forEach(indexes::add);
			return indexes.intIterator();
		}), BruteForceTreeSymmetryTest::plain);
	}

	@Test
	void sameValuesWithBoxLoadLimits() {
		// boxes which carry nothing: beside each other, but not on top of each other
		for (Shape shape : Shape.values()) {
			compare(150, shape, b -> b.withRotate3D().withMaxLoadWeight(0), b -> b, BruteForceTreeSymmetryTest::plain);
		}
	}

	@Test
	void sameValuesWithInitialPoints() {
		// the free space is not mirrored: a slab along one side is taken
		compare(150, Shape.WIDTH_DEPTH, Box.Builder::withRotate3D, b -> b, (packager, problem) -> {
			ContainerItem containerItem = new ContainerItem(problem.container(ContainerAccess.ANY), 8);
			containerItem.setInitialPoints(List.of(new DefaultPoint3D(1, 0, 0, problem.size[0] - 1, problem.size[1] - 1, problem.size[2] - 1)));
			return packager.newResultBuilder().withContainerItems(containerItem).withBoxItems(problem.copy()).withMaxContainerCount(8).withInterruptDuration(INTERRUPT_MILLIS).build();
		});
	}

	@Test
	void sameValuesWithObstacles() {
		compare(150, Shape.WIDTH_DEPTH, Box.Builder::withRotate3D, b -> b,
				(packager, problem) -> packager.newResultBuilder()
						.withContainerItem(b -> b.withContainerItem(problem.container(ContainerAccess.ANY), 8).withObstacles(o -> o.withObstacle(0, 0, 0, 1, problem.size[1], problem.size[2])))
						.withBoxItems(problem.copy()).withMaxContainerCount(8).withInterruptDuration(INTERRUPT_MILLIS).build());
	}

	@Test
	void sameValuesWithExtractionOrders() {
		compare(300, Shape.WIDTH_DEPTH, Box.Builder::withRotate3D, b -> b, (packager, problem) -> {
			List<BoxItem> boxItems = problem.copy();
			for (int i = 0; i < boxItems.size(); i++) {
				boxItems.get(i).withExtractionOrder(1 + i % 2);
			}
			return packager.newResultBuilder().withContainerItems(new ContainerItem(problem.container(ContainerAccess.FRONT), 8)).withBoxItems(boxItems).withMaxContainerCount(8)
					.withInterruptDuration(INTERRUPT_MILLIS).build();
		});
	}

	@Test
	void sameValuesWithBoxItemGroups() {
		// the boxes of a group must be insertable after the groups before it, from the front or from above
		for (Shape shape : Shape.values()) {
			for (ContainerAccess access : List.of(ContainerAccess.FRONT, ContainerAccess.TOP)) {
				compare(200, shape, Box.Builder::withRotate3D, b -> b, (packager, problem) -> {
					List<BoxItem> boxItems = problem.copy();
					int half = (boxItems.size() + 1) / 2;
					List<BoxItemGroup> groups = new ArrayList<>();
					groups.add(new BoxItemGroup("first", new ArrayList<>(boxItems.subList(0, half))));
					if(half < boxItems.size()) {
						groups.add(new BoxItemGroup("second", new ArrayList<>(boxItems.subList(half, boxItems.size()))));
					}
					return packager.newResultBuilder().withContainerItems(new ContainerItem(problem.container(access), 8)).withBoxItemGroups(groups).withOrder(Order.CHRONOLOGICAL)
							.withMaxContainerCount(8).withInterruptDuration(INTERRUPT_MILLIS).build();
				});
			}
		}
	}

	@Test
	void sameValuesWithThreads() {
		BruteForcePackager all = BruteForcePackager.newBuilder().withTreeSearchMinBoxes(1).withTreeSearchAnyBest(false).build();
		ParallelBruteForcePackager one = ParallelBruteForcePackager.newBuilder().withThreads(3).withParallelizationCount(48).withTreeSearchMinBoxes(1).withTreeSearchStealing(true).build();
		try {
			for (Shape shape : Shape.values()) {
				for (int seed = 0; seed < 40; seed++) {
					Problem problem = new Problem(seed, shape, Box.Builder::withRotate3D);
					String expected = BruteForceTreeSearchTest.describeValues(plain(all, problem));
					assertThat(BruteForceTreeSearchTest.describeValues(plain(one, problem))).as(shape + " seed " + seed).isEqualTo(expected);
				}
			}
		} finally {
			all.close();
			one.close();
		}
	}

	private static BoxStackValue[] rotations(Box.Builder builder) {
		return builder.withId("b").withWeight(1).build().getStackValues();
	}

	private static int skipped(boolean[] mirrored) {
		int count = 0;
		for (boolean value : mirrored) {
			count += value ? 1 : 0;
		}
		return count;
	}

	@Test
	void keepsOneRotationOfEachPair() {
		BoxStackValue[][] box = { rotations(Box.newBuilder().withSize(1, 2, 3).withRotate3D()) };
		int[] counts = { 1 };
		assertThat(box[0]).hasSize(6);
		assertThat(BruteForceTreeSymmetry.mirrored(counts, box, 4, 5, 6, true)).isNull();
		// a pair for each height, width or depth
		assertThat(skipped(BruteForceTreeSymmetry.mirrored(counts, box, 5, 5, 6, true)[0])).isEqualTo(3);
		assertThat(skipped(BruteForceTreeSymmetry.mirrored(counts, box, 5, 6, 5, true)[0])).isEqualTo(3);
		assertThat(skipped(BruteForceTreeSymmetry.mirrored(counts, box, 6, 5, 5, true)[0])).isEqualTo(3);
		// in a cube all six are the same
		assertThat(BruteForceTreeSymmetry.mirrored(counts, box, 5, 5, 5, true)[0]).containsExactly(false, true, true, true, true, true);
		// without the height, a cube is a square
		assertThat(BruteForceTreeSymmetry.mirrored(counts, box, 5, 5, 5, false)).isDeepEqualTo(BruteForceTreeSymmetry.mirrored(counts, box, 5, 5, 6, true));
		assertThat(BruteForceTreeSymmetry.mirrored(counts, box, 5, 6, 5, false)).isNull();
	}

	@Test
	void everyBoxMustHaveItsMirrorImage() {
		BoxStackValue[] free = rotations(Box.newBuilder().withSize(1, 2, 3).withRotate3D());
		BoxStackValue[] flat = rotations(Box.newBuilder().withSize(1, 2, 3).withRotate2D());
		BoxStackValue[] fixed = rotations(Box.newBuilder().withSize(1, 2, 3).withRotation(FIXED));
		assertThat(BruteForceTreeSymmetry.mirrored(new int[] { 1, 1 }, new BoxStackValue[][] { free, fixed }, 5, 5, 5, true)).isNull();
		// a box item without boxes left does not count
		assertThat(BruteForceTreeSymmetry.mirrored(new int[] { 1, 0 }, new BoxStackValue[][] { free, fixed }, 5, 5, 5, true)).isNotNull();
		// a box which keeps its height still has its mirror image in the floor plan
		boolean[][] mirrored = BruteForceTreeSymmetry.mirrored(new int[] { 1, 1 }, new BoxStackValue[][] { free, flat }, 5, 5, 5, true);
		assertThat(skipped(mirrored[0])).isEqualTo(3);
		assertThat(skipped(mirrored[1])).isEqualTo(1);
	}
}
