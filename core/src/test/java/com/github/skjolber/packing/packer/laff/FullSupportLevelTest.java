package com.github.skjolber.packing.packer.laff;

import static com.github.skjolber.packing.test.assertj.StackPlacementAssert.assertThat;
import static com.github.skjolber.packing.test.ascii.PackagerResultFigures.figure;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxItemGroup;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.packer.AbstractPackager;
import com.github.skjolber.packing.packer.AbstractPackagerTest;
import com.github.skjolber.packing.test.assertj.PackagerResultAssert;
import com.github.skjolber.packing.test.assertj.PlacementsAssert;
import com.github.skjolber.packing.validator.stability.FullySupportedStabilityValidator;

/**
 * With full support, the first box of a new level can be fully supported only away from the level's corner: it is placed
 * on a box below, inside the free space of the level, and the container is not closed.
 */
public class FullSupportLevelTest extends AbstractPackagerTest {

	static Stream<Arguments> packagers() {
		return Stream.of(
				Arguments.of("laff", (Supplier<AbstractPackager<?>>) () -> LargestAreaFitFirstPackager.newBuilder().withRequireFullSupport(true).build()),
				Arguments.of("fastLaff", (Supplier<AbstractPackager<?>>) () -> FastLargestAreaFitFirstPackager.newBuilder().withRequireFullSupport(true).build()));
	}

	private static List<ContainerItem> containerItems() {
		return ContainerItem
				.newListBuilder()
				.withContainer(Container.newBuilder().withId("1").withEmptyWeight(1).withSize(3, 4, 2).withMaxLoadWeight(100).build(), 1)
				.build();
	}

	private static List<BoxItem> boxItems() {
		List<BoxItem> boxItems = new ArrayList<>();
		boxItems.add(new BoxItem(Box.newBuilder().withId("A").withSize(2, 3, 1).withWeight(1).build(), 1));
		boxItems.add(new BoxItem(Box.newBuilder().withId("B").withSize(1, 4, 1).withWeight(1).build(), 2));
		return boxItems;
	}

	/**
	 * A (2x3x1) starts the first level, and B (1x4x1) stands beside it. The second B starts the second level: at the
	 * corner of the level it would overhang A, so it is placed on top of the first B.
	 */
	@ParameterizedTest(name = "{0}")
	@MethodSource("packagers")
	void firstBoxOfLevelIsPlacedOnTheBoxBelow(String name, Supplier<AbstractPackager<?>> supplier) {
		List<ContainerItem> containerItems = containerItems();
		List<BoxItem> boxItems = boxItems();

		try (AbstractPackager<?> packager = supplier.get()) {
			PackagerResult result = packager.newResultBuilder().withContainerItems(containerItems).withBoxItems(boxItems).withMaxContainerCount(1).build();
			// <figure>
			//                           /-------|       z                                 y                                 z
			//                          /       /|       2                 +-------+       4                 +-------+       2 +-------------------------------+
			//                         /       / |                         |       |                         |       |         |                               |
			//                        /       /  |                         |   B   |                         |       |         |               B               |
			//   z                   /       /   |   y                     |       |                         |       |         |                               |
			//                      /       /   /|       1 +---------------+-------+       3 +---------------+       |       1 +-------------------------------+
			//   |     /-----------/       /   / | /       |               |       |         |               |       |         |                               |
			//   |    /           /       /   /  |/        |       A       |   B   |         |               |       |         |               B               |
			// 2 |   /           |-------|   /   | 4       |               |       |         |               |       |         |                               |
			//   |  /            |       |  /   /        0 +---------------+-------+         |               |   B   |       0 +-------------------------------+
			//   | /             |   B   | /   / 3         0               2       3   x     |               |       |         0                       3       4   y
			//   |/              |       |/   /                                              |       A       |       |
			// 1 |---------------|-------|   /                                               |               |       |
			//   |               |       |  /                                                |               |       |
			//   |       A       |   B   | /                                                 |               |       |
			//   |               |       |/                                                  |               |       |
			// 0 |---------------|-------|-- x                                               |               |       |
			//   0               2       3                                                 0 +---------------+-------+
			//                                                                               0               2       3   x
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess().hasContainerCount(1).hasStackSize(0, 3);
			List<Placement> placements = result.get(0).getStack().getPlacements();
			assertThat(placements.get(0)).isAt(0, 0, 0).hasBoxItemId("A");
			assertThat(placements.get(1)).isAt(2, 0, 0).hasBoxItemId("B");
			assertThat(placements.get(2)).isAt(2, 0, 1).hasBoxItemId("B");

			PlacementsAssert.assertThat(placements).isAcceptedBy(new FullySupportedStabilityValidator());
			PackagerResultAssert.assertThat(result).isAcceptedBy(validator.newResultBuilder()
					.withContainerItems(containerItems)
					.withMaxContainerCount(1)
					.withBoxItems(boxItems()));
		}
	}

	/**
	 * As {@link #firstBoxOfLevelIsPlacedOnTheBoxBelow}, with the boxes in a group: the group fits.
	 */
	@ParameterizedTest(name = "{0}")
	@MethodSource("packagers")
	void groupWithFirstBoxOfLevelOnTheBoxBelowFits(String name, Supplier<AbstractPackager<?>> supplier) {
		List<ContainerItem> containerItems = containerItems();
		List<BoxItemGroup> groups = List.of(new BoxItemGroup("group", boxItems()));

		try (AbstractPackager<?> packager = supplier.get()) {
			PackagerResult result = packager.newResultBuilder().withContainerItems(containerItems).withBoxItemGroups(groups).withMaxContainerCount(1).build();
			// <figure>
			//                           /-------|       z                                 y                                 z
			//                          /       /|       2                 +-------+       4                 +-------+       2 +-------------------------------+
			//                         /       / |                         |       |                         |       |         |                               |
			//                        /       /  |                         |   B   |                         |       |         |               B               |
			//   z                   /       /   |   y                     |       |                         |       |         |                               |
			//                      /       /   /|       1 +---------------+-------+       3 +---------------+       |       1 +-------------------------------+
			//   |     /-----------/       /   / | /       |               |       |         |               |       |         |                               |
			//   |    /           /       /   /  |/        |       A       |   B   |         |               |       |         |               B               |
			// 2 |   /           |-------|   /   | 4       |               |       |         |               |       |         |                               |
			//   |  /            |       |  /   /        0 +---------------+-------+         |               |   B   |       0 +-------------------------------+
			//   | /             |   B   | /   / 3         0               2       3   x     |               |       |         0                       3       4   y
			//   |/              |       |/   /                                              |       A       |       |
			// 1 |---------------|-------|   /                                               |               |       |
			//   |               |       |  /                                                |               |       |
			//   |       A       |   B   | /                                                 |               |       |
			//   |               |       |/                                                  |               |       |
			// 0 |---------------|-------|-- x                                               |               |       |
			//   0               2       3                                                 0 +---------------+-------+
			//                                                                               0               2       3   x
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess().hasContainerCount(1).hasStackSize(0, 3);
			List<Placement> placements = result.get(0).getStack().getPlacements();
			assertThat(placements.get(2)).isAt(2, 0, 1).hasBoxItemId("B");

			PlacementsAssert.assertThat(placements).isAcceptedBy(new FullySupportedStabilityValidator());
			PackagerResultAssert.assertThat(result).isAcceptedBy(validator.newResultBuilder()
					.withContainerItems(containerItems)
					.withMaxContainerCount(1)
					.withBoxItemGroups(List.of(new BoxItemGroup("group", boxItems()))));
		}
	}

	/**
	 * D (3x3x3) starts the first level, which is 3 high. Two A (turned to 1x4x1) stand beside it, and B (2x2x1) on top of
	 * them, away from the corner of its point (which starts above the floor beside D). C (1x3x4) is too tall for the level
	 * and for a new level on top, so the level is raised to the top of the container: its boxes are added to the points
	 * again, B to a point which holds it away from its corner, and C stands beside D.
	 */
	@Test
	void raisedLevelKeepsBoxOnTheBoxBelow() {
		List<ContainerItem> containerItems = ContainerItem
				.newListBuilder()
				.withContainer(Container.newBuilder().withId("1").withEmptyWeight(1).withSize(6, 4, 4).withMaxLoadWeight(100).build(), 1)
				.build();

		try (AbstractPackager<?> packager = LargestAreaFitFirstPackager.newBuilder().withRequireFullSupport(true).build()) {
			PackagerResult result = packager.newResultBuilder().withContainerItems(containerItems).withBoxItems(raisedLevelBoxItems()).withMaxContainerCount(1).build();
			// <figure>
			//                                 /-------|                         z
			//                                /       /|                         4                         +-------+
			//   z                           /       / |                                                   |       |
			//                              /       /  |                                                   |       |
			//   |     /-------------------/       /   |                                                   |       |
			//   |    /                   /       /    |                         3 +-----------------------+       |
			// 4 |   /                   |-------|     |                           |                       |       |
			//   |  /                    |       |     |                           |                       |       |
			//   | /                     |       |     |                           |                       |       |
			//   |/                      |       |     |                         2 |                       |   C   +---------------+
			// 3 |-----------------------|       |   /---------------|---|   y     |                       |       |               |
			//   |                       |       |  /               /|  /|         |           D           |       |       B       |
			//   |                       |       | /               / | / | /       |                       |       |               |
			//   |                       |       |/               /  |/  |/      1 |                       |       +-------+-------+
			// 2 |                       |   C   |---------------|   |   | 4       |                       |       |       |       |
			//   |                       |       |               |  /   /          |                       |       |   A   |   A   |
			//   |           D           |       |       B       | /   / 3         |                       |       |       |       |
			//   |                       |       |               |/   /          0 +-----------------------+-------+-------+-------+
			// 1 |                       |       |-------|-------|   / 2           0                       3       4       5       6   x
			//   |                       |       |       |       |  /
			//   |                       |       |   A   |   A   | /
			//   |                       |       |       |       |/
			// 0 |-----------------------|-------|-------|-------|-- x
			//   0                       3       4       5       6
			//
			// y                                                         z
			// 4 +-------------------------------+-------+-------+       4 +-----------------------+
			//   |                               |       |       |         |                       |
			//   |               A               |       |       |         |                       |
			//   |                               |       |       |         |                       |
			// 3 +-----------------------+-------+   A   |   A   |       3 |           C           |
			//   |                       |       |       |       |         |                       |
			//   |                       |       |       |       |         |                       |
			//   |                       |       |       |       |         |                       |
			// 2 |                       |       +-------+-------+       2 +---------------+       |
			//   |                       |       |               |         |               |       |
			//   |           D           |   C   |               |         |       B       |       |
			//   |                       |       |               |         |               |       |
			//   |                       |       |       B       |       1 +---------------+-------+-------+
			//   |                       |       |               |         |                               |
			//   |                       |       |               |         |               A               |
			//   |                       |       |               |         |                               |
			// 0 +-----------------------+-------+---------------+       0 +-------------------------------+
			//   0                       3       4       5       6   x     0               2       3       4   y
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess().hasContainerCount(1).hasStackSize(0, 6);
			List<Placement> placements = result.get(0).getStack().getPlacements();
			assertThat(find(placements, "B")).isAt(4, 0, 1);
			assertThat(find(placements, "C")).isAt(3, 0, 0);

			PlacementsAssert.assertThat(placements).isAcceptedBy(new FullySupportedStabilityValidator());
			PackagerResultAssert.assertThat(result).isAcceptedBy(validator.newResultBuilder()
					.withContainerItems(containerItems)
					.withMaxContainerCount(1)
					.withBoxItems(raisedLevelBoxItems()));
		}
	}

	private static Placement find(List<Placement> placements, String id) {
		for (Placement placement : placements) {
			if(placement.getBoxItem().getBox().getId().equals(id)) {
				return placement;
			}
		}
		throw new IllegalArgumentException(id);
	}

	private static List<BoxItem> raisedLevelBoxItems() {
		List<BoxItem> boxItems = new ArrayList<>();
		boxItems.add(new BoxItem(Box.newBuilder().withId("A").withSize(4, 1, 1).withWeight(1).build(), 3));
		boxItems.add(new BoxItem(Box.newBuilder().withId("B").withSize(2, 2, 1).withWeight(1).build(), 1));
		boxItems.add(new BoxItem(Box.newBuilder().withId("C").withSize(1, 3, 4).withWeight(1).build(), 1));
		boxItems.add(new BoxItem(Box.newBuilder().withId("D").withSize(3, 3, 3).withWeight(1).build(), 1));
		return boxItems;
	}
}
