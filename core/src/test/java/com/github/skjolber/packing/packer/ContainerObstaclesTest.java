package com.github.skjolber.packing.packer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static com.github.skjolber.packing.test.ascii.PackagerResultFigures.figure;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.Order;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.api.point.Point;
import com.github.skjolber.packing.ep.points3d.DefaultPoint3D;
import com.github.skjolber.packing.packer.bruteforce.BruteForcePackager;
import com.github.skjolber.packing.packer.bruteforce.FastBruteForcePackager;
import com.github.skjolber.packing.packer.bruteforce.ParallelBruteForcePackager;
import com.github.skjolber.packing.packer.laff.FastLargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.laff.LargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.plain.PlainPackager;

/**
 * Obstacles given with the container (rather than with the container item builder) take up space too:
 *
 * <pre>
 *   container 2 x 2 x 1:  [a][b]
 *                         [X][c]     X = obstacle
 * </pre>
 */
public class ContainerObstaclesTest {

	private static Supplier<AbstractPackager<?>> packager(String name) {
		switch (name) {
			case "plain": return () -> PlainPackager.newBuilder().build();
			case "laff": return () -> LargestAreaFitFirstPackager.newBuilder().build();
			case "fastLaff": return () -> FastLargestAreaFitFirstPackager.newBuilder().build();
			case "bruteForce": return () -> BruteForcePackager.newBuilder().build();
			case "fastBruteForce": return () -> FastBruteForcePackager.newBuilder().build();
			case "parallelBruteForce": return () -> ParallelBruteForcePackager.newBuilder().withThreads(2).withParallelizationCount(2).build();
			case "bruteForceTree": return () -> BruteForcePackager.newBuilder().withTreeSearchMinBoxes(1).build();
			case "fastBruteForceTree": return () -> FastBruteForcePackager.newBuilder().withTreeSearchMinBoxes(1).build();
			case "parallelBruteForceTree": return () -> ParallelBruteForcePackager.newBuilder().withThreads(2).withParallelizationCount(2).withTreeSearchMinBoxes(1).build();
			default: throw new IllegalArgumentException(name);
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void packsAroundObstaclesOfTheContainer(String name) {
		Box obstacleBox = Box.newBuilder().withSize(1, 1, 1).withWeight(0).build();
		BoxStackValue obstacleStackValue = obstacleBox.getStackValue(0);
		Placement obstacle = new Placement(obstacleStackValue, -1, 0, 0, 0);

		Container container = Container.newBuilder().withId("c").withSize(2, 2, 1).withMaxLoadWeight(100).build().withObstacles(List.of(obstacle));

		List<BoxItem> boxItems = new ArrayList<>();
		for (String id : List.of("a", "b", "c")) {
			boxItems.add(new BoxItem(Box.newBuilder().withId(id).withSize(1, 1, 1).withWeight(1).build(), 1));
		}

		try (AbstractPackager<?> packager = packager(name).get()) {
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(List.of(new ContainerItem(container, 2)))
					.withBoxItems(boxItems)
					.withMaxContainerCount(2)
					.withInterruptDuration(10_000)
					.build();
			// <figure>
			//   z   /-------/-------|   y   z                         y                         z
			//      /   a   /   c   /|       1 +-------+-------+       2 +-------+-------+       1 +-------+-------+
			//   | /-------/-------| | /       |#######|       |         |       |       |         |       |       |
			//   |/#######/       /| |/        |#######|   b   |         |   a   |   c   |         |   b   |   c   |
			// 1 |-------|-------| | | 2       |#######|       |         |       |       |         |       |       |
			//   |#######|       | |/        0 +-------+-------+       1 +-------+-------+       0 +-------+-------+
			//   |#######|   b   | | 1         0       1       2   x     |#######|       |         0       1       2   y
			//   |#######|       |/                                      |#######|   b   |
			// 0 |-------|-------|-- x                                   |#######|       |
			//   0       1       2                                     0 +-------+-------+
			//                                                           0       1       2   x
			// </figure>
			figure(result);

			assertThat(result.isSuccess()).isTrue();
			for (Container packed : result.getContainers()) {
				for (Placement placement : packed.getStack().getPlacements()) {
					assertThat(placement.intersects3D(obstacle)).as("%s overlaps the obstacle", placement.getStackValue().getBox().getId()).isFalse();
				}
			}
		}
	}

	/**
	 * Three floating obstacles leave 24 free points, more than the 16 which the list of points of a point calculator starts with.
	 */
	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void packsAroundObstaclesWithMoreThan16FreePoints(String name) {
		Box obstacleBox = Box.newBuilder().withSize(1, 1, 1).withWeight(0).build();
		BoxStackValue obstacleStackValue = obstacleBox.getStackValue(0);
		List<Placement> obstacles = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			obstacles.add(new Placement(obstacleStackValue, -1, 1 + 3 * i, 1 + 3 * i, 1 + 3 * i));
		}
		Container container = Container.newBuilder().withId("c").withSize(20, 20, 20).withMaxLoadWeight(100).build().withObstacles(obstacles);
		assertThat(ObstaclePoints.getFreePoints(container, obstacles)).hasSize(24);

		List<BoxItem> boxItems = List.of(new BoxItem(Box.newBuilder().withId("a").withSize(2, 2, 2).withWeight(1).build(), 3));

		try (AbstractPackager<?> packager = packager(name).get()) {
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(List.of(new ContainerItem(container, 1)))
					.withBoxItems(boxItems)
					.withMaxContainerCount(1)
					.withInterruptDuration(10_000)
					.build();

			assertThat(result.isSuccess()).isTrue();
			List<Placement> placements = result.getContainers().get(0).getStack().getPlacements();
			assertThat(placements).hasSize(3);
			for (Placement placement : placements) {
				for (Placement obstacle : obstacles) {
					assertThat(placement.intersects3D(obstacle)).isFalse();
				}
			}
		}
	}

	/**
	 * A container without obstacles or initial points is empty, also after a container with them, of which the free points must not be carried
	 * over (the brute force packagers share one point calculator between the container items of a session). The box fits only the empty
	 * container; the kinds are listed both ways, as which is filled first depends on the strategy (before the fix the brute force packagers
	 * failed with the empty kind listed first). With two boxes and two empty containers the tree search fills a container too: one box
	 * finishes in the shortcut of the first order.
	 *
	 * <pre>
	 *   with an obstacle:  [X][ ][ ]    or with one initial point:  [ ][.][.]    no room for [a  a  a]
	 *   empty:             [ ][ ][ ]                                                  room for [a  a  a]
	 * </pre>
	 */
	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce", "bruteForceTree", "fastBruteForceTree", "parallelBruteForceTree" })
	public void packsAContainerWithoutObstaclesBesideOneWithThem(String name) {
		Box obstacleBox = Box.newBuilder().withSize(1, 1, 1).withWeight(0).build();
		Placement obstacle = new Placement(obstacleBox.getStackValue(0), -1, 0, 0, 0);
		Container empty = Container.newBuilder().withId("empty").withSize(3, 1, 1).withMaxLoadWeight(100).build();

		ContainerItem withObstacle = new ContainerItem(Container.newBuilder().withId("other").withSize(3, 1, 1).withMaxLoadWeight(100).build().withObstacles(List.of(obstacle)), 1);
		ContainerItem withInitialPoint = new ContainerItem(Container.newBuilder().withId("other").withSize(3, 1, 1).withMaxLoadWeight(100).build(), 1);
		withInitialPoint.setInitialPoints(List.of(new DefaultPoint3D(1, 0, 0, 2, 0, 0)));

		SoftAssertions softly = new SoftAssertions();
		for (int boxes = 1; boxes <= 2; boxes++) {
			List<BoxItem> boxItems = List.of(new BoxItem(Box.newBuilder().withId("a").withSize(3, 1, 1).withWeight(1).build(), boxes));
			for (ContainerItem other : List.of(withObstacle, withInitialPoint)) {
				for (Order order : Order.values()) {
					for (boolean emptyFirst : new boolean[] { false, true }) {
						List<ContainerItem> items = emptyFirst ? List.of(new ContainerItem(empty, boxes), other) : List.of(other, new ContainerItem(empty, boxes));
						try (AbstractPackager<?> packager = packager(name).get()) {
							PackagerResult result = packager.newResultBuilder()
									.withContainerItems(items)
									.withBoxItems(boxItems)
									.withMaxContainerCount(boxes)
									.withOrder(order)
									.withInterruptDuration(10_000)
									.build();

							String what = boxes + (boxes == 1 ? " box " : " boxes ") + (other == withObstacle ? "beside an obstacle, " : "beside an initial point, ") + order
									+ (emptyFirst ? ", the empty kind listed first" : ", the empty kind listed last");
							softly.assertThat(result.isSuccess()).as(what).isTrue();
							softly.assertThat(result.getContainers()).as(what).hasSize(boxes);
							for (Container container : result.getContainers()) {
								softly.assertThat(container.getId()).as(what).isEqualTo("empty");
								softly.assertThat(container.getStack().getPlacements()).as(what).hasSize(1);
							}
						}
					}
				}
			}
		}
		softly.assertAll();
	}

	/**
	 * Obstacles which fill the container leave no space for boxes: refused, given with the container or with the container item builder.
	 */
	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void refusesObstaclesWhichFillTheContainer(String name) {
		Box obstacleBox = Box.newBuilder().withSize(2, 2, 1).withWeight(0).build();
		Placement obstacle = new Placement(obstacleBox.getStackValue(0), -1, 0, 0, 0);
		Container empty = Container.newBuilder().withId("c").withSize(2, 2, 1).withMaxLoadWeight(100).build();
		Container full = empty.withObstacles(List.of(obstacle));

		List<BoxItem> boxItems = List.of(new BoxItem(Box.newBuilder().withId("a").withSize(1, 1, 1).withWeight(1).build(), 1));

		try (AbstractPackager<?> packager = packager(name).get()) {
			assertThatThrownBy(() -> packager.newResultBuilder()
					.withContainerItems(List.of(new ContainerItem(full, 1)))
					.withBoxItems(boxItems)
					.withMaxContainerCount(1)
					.withInterruptDuration(10_000)
					.build()).isInstanceOf(IllegalStateException.class);

			assertThatThrownBy(() -> packager.newResultBuilder()
					.withContainerItem(b -> b
							.withContainerItem(empty, 1)
							.withObstacles(o -> o.withObstacle(0, 0, 0, 2, 2, 1))))
					.isInstanceOf(IllegalStateException.class);
		}
	}

	/**
	 * Initial points given for a container with an obstacle must keep the boxes out of it, also where only a part of their free space
	 * overlaps the obstacle, and whether they are given with the container item or with the container item builder.
	 *
	 * <pre>
	 *   container 3 x 1 x 1:  [ ][ ][X]     X = obstacle
	 *                               [.]     the free space is the obstacle
	 *                         [.][.][.]     the free space starts beside the obstacle and overlaps it at its far end
	 * </pre>
	 */
	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void refusesInitialPointsWhichOverlapAnObstacle(String name) {
		for (int minX : new int[] { 2, 0 }) {
			Point overlapping = new DefaultPoint3D(minX, 0, 0, 2, 0, 0);
			ContainerItem containerItem = new ContainerItem(withObstacleAtTheEnd(), 1);
			containerItem.setInitialPoints(List.of(new DefaultPoint3D(0, 0, 0, 1, 0, 0), overlapping));

			try (AbstractPackager<?> packager = packager(name).get()) {
				assertThatThrownBy(() -> packager.createSession(new PackagerInput(oneBox(), null, List.of(containerItem), 1, Order.NONE), () -> false))
						.isInstanceOf(IllegalStateException.class).hasMessageContaining("overlaps obstacle");

				assertThatThrownBy(() -> packager.newResultBuilder()
						.withContainerItem(b -> b
								.withContainerItem(withObstacleAtTheEnd(), 1)
								.withPoints(List.of(overlapping)))
						.withBoxItems(oneBox())
						.withMaxContainerCount(1)
						.withInterruptDuration(10_000)
						.build()).isInstanceOf(IllegalStateException.class).hasMessageContaining("overlaps obstacle");
			}
		}
	}

	/**
	 * An initial point with free space right beside the obstacle is used as it is given, not replaced by the free points around the obstacle,
	 * of which the first is at x = 0.
	 *
	 * <pre>
	 *   container 3 x 1 x 1:  [ ][ ][X]     X = obstacle
	 *                            [.]        the free space
	 * </pre>
	 */
	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void packsAtAnInitialPointBesideAnObstacle(String name) {
		ContainerItem containerItem = new ContainerItem(withObstacleAtTheEnd(), 1);
		containerItem.setInitialPoints(List.of(new DefaultPoint3D(1, 0, 0, 1, 0, 0)));

		try (AbstractPackager<?> packager = packager(name).get()) {
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(List.of(containerItem))
					.withBoxItems(oneBox())
					.withMaxContainerCount(1)
					.withInterruptDuration(10_000)
					.build();

			assertThat(result.isSuccess()).isTrue();
			List<Placement> placements = result.getContainers().get(0).getStack().getPlacements();
			assertThat(placements).hasSize(1);
			assertThat(placements.get(0).getAbsoluteX()).isEqualTo(1);
		}
	}

	private static Container withObstacleAtTheEnd() {
		Placement obstacle = new Placement(Box.newBuilder().withSize(1, 1, 1).withWeight(0).build().getStackValue(0), -1, 2, 0, 0);
		return Container.newBuilder().withId("c").withSize(3, 1, 1).withMaxLoadWeight(100).build().withObstacles(List.of(obstacle));
	}

	private static List<BoxItem> oneBox() {
		return List.of(new BoxItem(Box.newBuilder().withId("a").withSize(1, 1, 1).withWeight(1).build(), 1));
	}
}
