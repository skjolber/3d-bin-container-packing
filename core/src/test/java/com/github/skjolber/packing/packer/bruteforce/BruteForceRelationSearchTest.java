package com.github.skjolber.packing.packer.bruteforce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxItemGroup;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.ep.points3d.DefaultPoint3D;

/**
 * {@link BruteForcePackager} decides from the relations of the boxes whether they all fit, where that is all which matters, and only there.
 */
class BruteForceRelationSearchTest {

	/** seven boxes of 190 of the 200 cells which do not fit: about a million steps by the positions */
	private static final int[] SIZE = { 5, 5, 8 };
	private static final int[][] BOXES = { { 3, 1, 2 }, { 3, 4, 2 }, { 4, 3, 4 }, { 4, 3, 4 }, { 3, 2, 4 }, { 2, 3, 4 }, { 3, 3, 2 } };

	/** enough by the relations, and far from enough by the positions */
	private static final long STEPS = 20_000L;

	private interface Pack {

		PackagerResult pack(BruteForcePackager packager);
	}

	private static Box.Builder box(int[] size) {
		return Box.newBuilder().withId(Arrays.toString(size)).withSize(size[0], size[1], size[2]).withRotate3D().withWeight(1);
	}

	private static List<BoxItem> items(int[][] boxes) {
		List<BoxItem> items = new ArrayList<>();
		for (int[] size : boxes) {
			items.add(new BoxItem(box(size).build(), 1));
		}
		return items;
	}

	private static ContainerItem container(int[] size, int count) {
		return new ContainerItem(Container.newBuilder().withId("c").withEmptyWeight(1).withSize(size[0], size[1], size[2]).withMaxLoadWeight(100).build(), count);
	}

	private static PackagerResult pack(BruteForcePackager packager, ContainerItem containerItem, List<BoxItem> items, int maxContainers) {
		return packager.newResultBuilder().withContainerItems(containerItem).withBoxItems(items).withMaxContainerCount(maxContainers).build();
	}

	/** whether the search ends within the steps, by the positions only and with the relations */
	private static void assertEnds(boolean positions, boolean relations, UnaryOperator<BruteForcePackager.Builder> configure, Pack pack) {
		for (boolean relationSearch : new boolean[] { false, true }) {
			BruteForcePackager packager = configure.apply(BruteForcePackager.newBuilder()).withRelationSearch(relationSearch).withMaxSteps(STEPS).build();
			try {
				PackagerResult result = pack.pack(packager);
				assertThat(result.isSuccess()).isFalse();
				assertThat(result.isTimeout()).as("relations " + relationSearch).isEqualTo(!(relationSearch ? relations : positions));
			} finally {
				packager.close();
			}
		}
	}

	@Test
	void showsSoonThatBoxesDoNotFit() {
		assertEnds(false, true, b -> b, packager -> pack(packager, container(SIZE, 1), items(BOXES), 1));
	}

	@Test
	void takesSteps() {
		// the relations are searched after 1000 steps, and take about 23000 themselves
		int[] size = { 7, 7, 7 };
		int[][] boxes = { { 3, 4, 4 }, { 3, 4, 4 }, { 3, 4, 4 }, { 3, 3, 4 }, { 2, 3, 4 }, { 3, 4, 4 }, { 3, 4, 4 }, { 3, 3, 4 } };
		assertThat(isTimeout(size, boxes, 15_000L)).isTrue();
		assertThat(isTimeout(size, boxes, 40_000L)).isFalse();
	}

	/** The 1000th node of the tree, where the relations would be searched, places the last box: the arrangement is kept, and costs no more steps. */
	@Test
	void keepsTheArrangementOfTheNodeWhereItStarts() {
		int[][] boxes = { { 7, 1, 1 }, { 6, 1, 1 }, { 6, 1, 1 }, { 4, 1, 2 }, { 4, 1, 1 }, { 3, 1, 3 }, { 6, 1, 1 }, { 6, 1, 1 }, { 1, 1, 4 } };
		List<BoxItem> items = new ArrayList<>();
		for (int[] size : boxes) {
			items.add(new BoxItem(Box.newBuilder().withId(Arrays.toString(size)).withSize(size[0], size[1], size[2]).withWeight(1).build(), 1));
		}
		int[] container = { 7, 1, 8 };
		for (boolean relationSearch : new boolean[] { false, true }) {
			BruteForcePackager tooFew = BruteForcePackager.newBuilder().withRelationSearch(relationSearch).withMaxSteps(1_008L).build();
			BruteForcePackager enough = BruteForcePackager.newBuilder().withRelationSearch(relationSearch).withMaxSteps(1_009L).build();
			try {
				assertThat(pack(tooFew, container(container, 1), items, 1).isTimeout()).as("relations " + relationSearch).isTrue();

				PackagerResult result = pack(enough, container(container, 1), items, 1);
				assertThat(result.isSuccess()).as("relations " + relationSearch).isTrue();
				assertValid(container, boxes, result.get(0), "relations " + relationSearch);
			} finally {
				tooFew.close();
				enough.close();
			}
		}
	}

	private static boolean isTimeout(int[] size, int[][] boxes, long steps) {
		BruteForcePackager packager = BruteForcePackager.newBuilder().withMaxSteps(steps).build();
		try {
			return pack(packager, container(size, 1), items(boxes), 1).isTimeout();
		} finally {
			packager.close();
		}
	}

	@Test
	void notWithOtherRules() {
		Pack plain = packager -> pack(packager, container(SIZE, 1), items(BOXES), 1);
		// the arrangement of the loop
		assertEnds(false, false, b -> b.withTreeSearchAnyBest(false), plain);
		assertEnds(false, false, b -> b.withRequireFullSupport(true), plain);
		assertEnds(false, false, b -> b.withPointFilter(new BruteForcePackager.DefaultPointFilter()), plain);
		// a box which can carry only so much
		assertEnds(false, false, b -> b, packager -> {
			List<BoxItem> items = items(BOXES);
			items.set(0, new BoxItem(box(BOXES[0]).withMaxLoadWeight(50).build(), 1));
			return pack(packager, container(SIZE, 1), items, 1);
		});
		assertEnds(false, false, b -> b, packager -> {
			ContainerItem containerItem = container(SIZE, 1);
			containerItem.setInitialPoints(List.of(new DefaultPoint3D(0, 0, 0, SIZE[0] - 1, SIZE[1] - 1, SIZE[2] - 1)));
			return pack(packager, containerItem, items(BOXES), 1);
		});
		// the same space, beside an obstacle
		assertEnds(false, false, b -> b, packager -> packager.newResultBuilder()
				.withContainerItem(b -> b.withContainerItem(container(new int[] { SIZE[0] + 1, SIZE[1], SIZE[2] }, 1).getContainer(), 1)
						.withObstacles(o -> o.withObstacle(0, 0, 0, 1, SIZE[1], SIZE[2])))
				.withBoxItems(items(BOXES)).withMaxContainerCount(1).build());
		assertEnds(false, false, b -> b, packager -> {
			List<BoxItem> items = items(BOXES);
			items.get(0).withContainerPriority(1);
			return pack(packager, container(SIZE, 1), items, 1);
		});
		assertEnds(false, false, b -> b, packager -> {
			List<BoxItem> items = items(BOXES);
			items.get(0).withExtractionOrder(1);
			return pack(packager, container(SIZE, 1), items, 1);
		});
		assertEnds(false, false, b -> b, packager -> packager.newResultBuilder().withContainerItems(container(SIZE, 1))
				.withBoxItemGroups(List.of(new BoxItemGroup("g", items(BOXES)))).withMaxContainerCount(1).build());
	}

	@Test
	void keepsArrangementsOfSomeOfTheBoxes() {
		// the boxes need two containers, so what the first one holds matters
		assertEnds(false, false, b -> b, packager -> pack(packager, container(SIZE, 2), items(BOXES), 2));

		BruteForcePackager packager = BruteForcePackager.newBuilder().build();
		try {
			int[][] boxes = { { 2, 2, 2 }, { 2, 2, 2 }, { 2, 2, 2 }, { 3, 1, 1 }, { 3, 2, 1 }, { 1, 1, 1 }, { 2, 2, 2 }, { 2, 2, 2 } };
			PackagerResult result = pack(packager, container(new int[] { 3, 3, 4 }, 4), items(boxes), 4);
			assertThat(result.isSuccess()).isTrue();
			assertThat(result.getContainers().size()).isGreaterThan(1);
			assertThat(result.getContainers().stream().mapToInt(c -> c.getStack().size()).sum()).isEqualTo(boxes.length);
		} finally {
			packager.close();
		}
	}

	/** the answers are those by the positions, and the arrangements are valid, whichever search finds them */
	@Test
	void sameAnswers() {
		BruteForcePackager positions = BruteForcePackager.newBuilder().withRelationSearch(false).withMaxSteps(100_000L).build();
		BruteForcePackager relations = BruteForcePackager.newBuilder().withMaxSteps(2_500L).build();
		BruteForcePackager fewPositions = BruteForcePackager.newBuilder().withRelationSearch(false).withMaxSteps(2_500L).build();
		try {
			Random random = new Random(1);
			// decided by the relations: that the boxes do not fit, and that they do
			int[] decided = new int[2];
			for (int problem = 0; problem < 1_500; problem++) {
				int[] size = { 5 + random.nextInt(4), 5 + random.nextInt(4), 5 + random.nextInt(4) };
				int[][] boxes = problem % 3 == 0 ? random(random, size, 6 + random.nextInt(3)) : cut(random, size, 9);
				if(Arrays.stream(boxes).mapToInt(b -> b[0] * b[1] * b[2]).sum() > size[0] * size[1] * size[2]) {
					continue;
				}
				PackagerResult result = pack(relations, container(size, 1), items(boxes), 1);
				if(result.isTimeout() || !pack(fewPositions, container(size, 1), items(boxes), 1).isTimeout()) {
					continue;
				}
				String description = Arrays.toString(size) + " " + Arrays.deepToString(boxes);
				decided[result.isSuccess() ? 1 : 0]++;
				if(result.isSuccess()) {
					assertValid(size, boxes, result.get(0), description);
				}
				PackagerResult expected = pack(positions, container(size, 1), items(boxes), 1);
				if(!expected.isTimeout()) {
					assertThat(result.isSuccess()).as(description).isEqualTo(expected.isSuccess());
				}
			}
			assertThat(decided[0]).isGreaterThan(20);
			assertThat(decided[1]).isGreaterThan(5);
		} finally {
			positions.close();
			relations.close();
			fewPositions.close();
		}
	}

	private static int[][] random(Random random, int[] size, int count) {
		double side = Math.cbrt((0.75 + 0.2 * random.nextDouble()) * size[0] * size[1] * size[2] / count);
		int[][] boxes = new int[count][];
		for (int i = 0; i < count; i++) {
			boxes[i] = new int[] { side(random, side), side(random, side), side(random, side) };
		}
		return boxes;
	}

	/** the container cut into boxes, which fit then: always the largest one, in two */
	private static int[][] cut(Random random, int[] size, int count) {
		List<int[]> boxes = new ArrayList<>(List.of(size.clone()));
		while (boxes.size() < count) {
			boxes.sort((a, b) -> Integer.compare(b[0] * b[1] * b[2], a[0] * a[1] * a[2]));
			int[] first = boxes.remove(0);
			int axis = random.nextInt(3);
			while (first[axis] == 1) {
				axis = (axis + 1) % 3;
			}
			int[] second = first.clone();
			first[axis] = 1 + random.nextInt(first[axis] - 1);
			second[axis] -= first[axis];
			boxes.add(first);
			boxes.add(second);
		}
		return boxes.toArray(int[][]::new);
	}

	private static int side(Random random, double side) {
		return Math.max(1, (int)Math.round(side * (0.7 + 0.6 * random.nextDouble())));
	}

	private static void assertValid(int[] size, int[][] boxes, Container container, String description) {
		List<Placement> placements = container.getStack().getPlacements();
		List<String> expected = new ArrayList<>();
		for (int[] box : boxes) {
			expected.add(Arrays.toString(box));
		}
		assertThat(placements.stream().map(p -> p.getStackValue().getBox().getId())).as(description).containsExactlyInAnyOrderElementsOf(expected);
		for (int i = 0; i < placements.size(); i++) {
			Placement placement = placements.get(i);
			assertThat(placement.getAbsoluteX()).as(description).isBetween(0, size[0] - placement.getStackValue().getDx());
			assertThat(placement.getAbsoluteY()).as(description).isBetween(0, size[1] - placement.getStackValue().getDy());
			assertThat(placement.getAbsoluteZ()).as(description).isBetween(0, size[2] - placement.getStackValue().getDz());
			// each stands on the floor or on a box placed before it
			boolean stands = placement.getAbsoluteZ() == 0;
			for (int j = 0; j < i; j++) {
				Placement other = placements.get(j);
				assertThat(other.intersects(placement)).as(description).isFalse();
				stands |= other.intersects2D(placement) && other.getAbsoluteEndZ() + 1 == placement.getAbsoluteZ();
			}
			assertThat(stands).as(description).isTrue();
		}
	}
}
