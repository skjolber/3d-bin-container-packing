package com.github.skjolber.packing.packer;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerAccess;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.Order;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.api.packager.IntermediatePackagerResult;
import com.github.skjolber.packing.api.packager.strategy.PackagerSession;
import com.github.skjolber.packing.ep.points3d.DefaultPoint3D;
import com.github.skjolber.packing.packer.bruteforce.BruteForcePackager;
import com.github.skjolber.packing.packer.bruteforce.FastBruteForcePackager;
import com.github.skjolber.packing.packer.bruteforce.ParallelBruteForcePackager;
import com.github.skjolber.packing.packer.laff.FastLargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.laff.LargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.plain.PlainPackager;

/**
 * A packager session reuses the result of one container for another container (peek) only if its boxes can be put into the other container
 * as they are: from the side the other container is loaded from ({@link ContainerAccess}), and past its obstacles. A container loaded from
 * any side takes a result packed for any access, as the rules of the top and of the door include its own; a container loaded from the top or
 * through the door only a result packed for the same access. No box of the result may have to be put in before an obstacle of the other
 * container: under one which would rest on it, or with one in its way.
 *
 * <pre>
 *   from the top:           [box][ X ]      X = obstacle
 *   through the door:       [box][ X ] |    the box would pass the obstacle on its way from the door at x = 2
 *
 *   through the door:   [ X ]               from the top:   [ X ]
 *                       [   ]                               [   ]
 *                       [box] |                             [box]    the box would pass under the obstacle
 * </pre>
 */
public class PeekAccessObstaclesReuseTest {

	private static Supplier<AbstractPackager<?>> packager(String name) {
		switch (name) {
			case "plain": return () -> PlainPackager.newBuilder().build();
			case "laff": return () -> LargestAreaFitFirstPackager.newBuilder().build();
			case "fastLaff": return () -> FastLargestAreaFitFirstPackager.newBuilder().build();
			case "bruteForce": return () -> BruteForcePackager.newBuilder().build();
			case "fastBruteForce": return () -> FastBruteForcePackager.newBuilder().build();
			case "parallelBruteForce": return () -> ParallelBruteForcePackager.newBuilder().withThreads(2).withParallelizationCount(2).build();
			default: throw new IllegalArgumentException(name);
		}
	}

	private static Placement obstacle(int x, int y, int z) {
		Box box = Box.newBuilder().withSize(1, 1, 1).withWeight(0).build();
		return new Placement(box.getStackValue(0), -1, x, y, z);
	}

	/** 2 x 1 x 1 with an obstacle at the door: a box fits only in front of it, which can be loaded from the top but not through the door. */
	private static Container beforeObstacle(String id, ContainerAccess access) {
		return Container.newBuilder().withId(id).withSize(2, 1, 1).withMaxLoadWeight(100).withAccess(access).build().withObstacles(List.of(obstacle(1, 0, 0)));
	}

	/** 1 x 1 x 3 with an obstacle on top: a box fits only under it, which can be loaded through the door but not from the top. */
	private static Container underObstacle(String id, ContainerAccess access) {
		return Container.newBuilder().withId(id).withSize(1, 1, 3).withMaxLoadWeight(100).withAccess(access).build().withObstacles(List.of(obstacle(0, 0, 2)));
	}

	private static List<BoxItem> oneBox() {
		return List.of(new BoxItem(Box.newBuilder().withId("box").withSize(1, 1, 1).withWeight(1).build(), 1));
	}

	/**
	 * Pack the box in container item a, then peek whether the result can be used for container item b.
	 *
	 * @return the result for container item b, or null if the result of a was not reused
	 */
	private static IntermediatePackagerResult peek(String name, ContainerItem a, ContainerItem b) throws Exception {
		try (AbstractPackager<?> packager = packager(name).get()) {
			PackagerSession session = packager.createSession(new PackagerInput(oneBox(), null, List.of(a, b), 2, Order.NONE), () -> false);

			IntermediatePackagerResult result = session.attempt(0, null, false);
			assertThat(result).isNotNull();
			assertThat(result.isEmpty()).isFalse();

			return session.peek(1, result);
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void notReusedForAContainerLoadedThroughTheDoor(String name) throws Exception {
		ContainerItem a = new ContainerItem(beforeObstacle("a", ContainerAccess.TOP), 1);
		ContainerItem b = new ContainerItem(beforeObstacle("b", ContainerAccess.FRONT), 1);

		assertThat(peek(name, a, b)).isNull();
	}

	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void notReusedForAContainerLoadedFromTheTop(String name) throws Exception {
		ContainerItem a = new ContainerItem(underObstacle("a", ContainerAccess.FRONT), 1);
		ContainerItem b = new ContainerItem(underObstacle("b", ContainerAccess.TOP), 1);

		assertThat(peek(name, a, b)).isNull();
	}

	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void reusedForAContainerLoadedFromAnySide(String name) throws Exception {
		assertThat(peek(name, new ContainerItem(beforeObstacle("a", ContainerAccess.TOP), 1), new ContainerItem(beforeObstacle("b", ContainerAccess.ANY), 1))).isNotNull();
		assertThat(peek(name, new ContainerItem(underObstacle("a", ContainerAccess.FRONT), 1), new ContainerItem(underObstacle("b", ContainerAccess.ANY), 1))).isNotNull();
	}

	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void reusedForAContainerWithTheSameAccess(String name) throws Exception {
		assertThat(peek(name, new ContainerItem(beforeObstacle("a", ContainerAccess.TOP), 1), new ContainerItem(beforeObstacle("b", ContainerAccess.TOP), 1))).isNotNull();
		assertThat(peek(name, new ContainerItem(underObstacle("a", ContainerAccess.FRONT), 1), new ContainerItem(underObstacle("b", ContainerAccess.FRONT), 1))).isNotNull();
	}

	/**
	 * Without obstacles, but with boxes which are taken out in order: the box which is taken out first must be nearest the door, which a
	 * container loaded from the top does not ask for. The boxes are given their orders both ways, as which box a packager places first is
	 * its own; one way the result of the brute force packagers from the top breaks a rule of the door (the plain and LAFF packagers place
	 * the box which is taken out first at the end of the x axis either way, which keeps the rules of both).
	 *
	 * <pre>
	 *   from the top:       [first  ][second]        each taken out from above
	 *   through the door:   [first  ][second] |      first is behind second
	 * </pre>
	 */
	@ParameterizedTest
	@ValueSource(strings = { "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void notReusedForAContainerLoadedThroughTheDoorWithoutObstacles(String name) throws Exception {
		boolean broken = false;
		for (int first = 0; first < 2; first++) {
			ContainerItem a = new ContainerItem(Container.newBuilder().withId("a").withSize(3, 1, 1).withMaxLoadWeight(100).withAccess(ContainerAccess.TOP).build(), 1);
			ContainerItem b = new ContainerItem(Container.newBuilder().withId("b").withSize(3, 1, 1).withMaxLoadWeight(100).withAccess(ContainerAccess.FRONT).build(), 1);
			try (AbstractPackager<?> packager = packager(name).get()) {
				PackagerSession session = packager.createSession(new PackagerInput(takenOutInOrder(first), null, List.of(a, b), 2, Order.NONE), () -> false);

				IntermediatePackagerResult result = session.attempt(0, null, false);
				assertThat(result.getStack().size()).isEqualTo(2);
				broken |= !keepsExtractionOrders(result.getStack().getPlacements(), ContainerAccess.FRONT);

				assertThat(session.peek(1, result)).isNull();
			}
		}
		assertThat(broken).isTrue();
	}

	/**
	 * Through the default strategy, with three kinds: the strategy packs the second, loaded from the top, first, and then whether the first,
	 * loaded through the door, takes its result.
	 */
	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void packsBoxesWhichCanBeTakenOutThroughTheDoor(String name) {
		for (int first = 0; first < 2; first++) {
			List<ContainerItem> containerItems = List.of(
					new ContainerItem(Container.newBuilder().withId("door").withSize(3, 1, 1).withMaxLoadWeight(100).withAccess(ContainerAccess.FRONT).build(), 1),
					new ContainerItem(Container.newBuilder().withId("top").withSize(3, 1, 1).withMaxLoadWeight(100).withAccess(ContainerAccess.TOP).build(), 1),
					new ContainerItem(Container.newBuilder().withId("large").withSize(4, 1, 1).withMaxLoadWeight(100).build(), 1));

			try (AbstractPackager<?> packager = packager(name).get()) {
				PackagerResult result = packager.newResultBuilder()
						.withContainerItems(containerItems)
						.withBoxItems(takenOutInOrder(first))
						.withMaxContainerCount(1)
						.withInterruptDuration(10_000)
						.build();

				assertThat(result.isSuccess()).isTrue();
				assertThat(result.isInsertionOrder()).isTrue();
				Container container = result.getContainers().get(0);
				assertThat(keepsExtractionOrders(container.getStack().getPlacements(), container.getAccess())).as("%s, first %d", container.getId(), first).isTrue();
			}
		}
	}

	/**
	 * @param first 0 if the larger box is taken out first, 1 if the smaller
	 */
	private static List<BoxItem> takenOutInOrder(int first) {
		return List.of(
				new BoxItem(Box.newBuilder().withId("large").withSize(2, 1, 1).withWeight(1).build(), 1).withExtractionOrder(first),
				new BoxItem(Box.newBuilder().withId("small").withSize(1, 1, 1).withWeight(1).build(), 1).withExtractionOrder(1 - first));
	}

	/**
	 * @return true if no box which is taken out before another must be put in before it
	 */
	private static boolean keepsExtractionOrders(List<Placement> placements, ContainerAccess access) {
		for (Placement placement : placements) {
			for (Placement other : placements) {
				if(placement.getBoxItem().getExtractionOrder() < other.getBoxItem().getExtractionOrder() && placement.mustPrecede(other, access)) {
					return false;
				}
			}
		}
		return true;
	}

	/**
	 * The same initial points, given, but an obstacle only in b, which would rest on the box: the box cannot be put in after it, from any side.
	 *
	 * <pre>
	 *   a:  [   ]       b:  [ X ]
	 *       [box]           [box]
	 * </pre>
	 */
	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void notReusedForAContainerWithOtherObstacles(String name) throws Exception {
		Container containerA = Container.newBuilder().withId("a").withSize(1, 1, 2).withMaxLoadWeight(100).build();
		Container containerB = Container.newBuilder().withId("b").withSize(1, 1, 2).withMaxLoadWeight(100).build().withObstacles(List.of(obstacle(0, 0, 1)));

		ContainerItem a = new ContainerItem(containerA, 1);
		a.setInitialPoints(List.of(new DefaultPoint3D(0, 0, 0, 0, 0, 0)));
		ContainerItem b = new ContainerItem(containerB, 1);
		b.setInitialPoints(List.of(new DefaultPoint3D(0, 0, 0, 0, 0, 0)));

		assertThat(peek(name, a, b)).isNull();
	}

	/**
	 * The same access and the same initial points, given, but an obstacle only in b. There is a gap between it and the box, so it does not
	 * rest on the box, but it is in the way of the box.
	 *
	 * <pre>
	 *   through the door:   a:  [box]           |       b:  [box]     [ X ] |
	 *
	 *   from the top:       a:  [   ]       b:  [ X ]
	 *                           [   ]           [   ]
	 *                           [box]           [box]
	 * </pre>
	 */
	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void notReusedForAContainerWithAnObstacleInTheWayOfTheDoor(String name) throws Exception {
		assertThat(peekWithObstacleOnlyInB(name, ContainerAccess.FRONT, 3, 1, 1, obstacle(2, 0, 0))).isNull();
	}

	/** As {@link #notReusedForAContainerWithAnObstacleInTheWayOfTheDoor(String)}, from the top. */
	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void notReusedForAContainerWithAnObstacleInTheWayOfTheTop(String name) throws Exception {
		assertThat(peekWithObstacleOnlyInB(name, ContainerAccess.TOP, 1, 1, 3, obstacle(0, 0, 2))).isNull();
	}

	private static IntermediatePackagerResult peekWithObstacleOnlyInB(String name, ContainerAccess access, int dx, int dy, int dz, Placement obstacle) throws Exception {
		Container containerA = Container.newBuilder().withId("a").withSize(dx, dy, dz).withMaxLoadWeight(100).withAccess(access).build();
		Container containerB = Container.newBuilder().withId("b").withSize(dx, dy, dz).withMaxLoadWeight(100).withAccess(access).build().withObstacles(List.of(obstacle));

		ContainerItem a = new ContainerItem(containerA, 1);
		a.setInitialPoints(List.of(new DefaultPoint3D(0, 0, 0, 0, 0, 0)));
		ContainerItem b = new ContainerItem(containerB, 1);
		b.setInitialPoints(List.of(new DefaultPoint3D(0, 0, 0, 0, 0, 0)));

		return peek(name, a, b);
	}

	/**
	 * Through the default strategy: the first kind, loaded through the door, cannot hold the box, the second, loaded from the top, can; with
	 * three kinds the strategy tries the second first, and then whether the first takes its result.
	 */
	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce" })
	public void packsNoBoxPastAnObstacle(String name) {
		List<ContainerItem> containerItems = List.of(
				new ContainerItem(beforeObstacle("door", ContainerAccess.FRONT), 1),
				new ContainerItem(beforeObstacle("top", ContainerAccess.TOP), 1),
				new ContainerItem(Container.newBuilder().withId("large").withSize(3, 1, 1).withMaxLoadWeight(100).build(), 1));

		try (AbstractPackager<?> packager = packager(name).get()) {
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(containerItems)
					.withBoxItems(oneBox())
					.withMaxContainerCount(1)
					.withInterruptDuration(10_000)
					.build();

			assertThat(result.isSuccess()).isTrue();
			assertThat(result.getContainers()).hasSize(1);
			Container container = result.getContainers().get(0);
			assertThat(container.getId()).isEqualTo("top");
			for (Placement placement : container.getStack().getPlacements()) {
				for (Placement obstacle : container.getObstacles()) {
					assertThat(placement.mustPrecede(obstacle, container.getAccess())).isFalse();
				}
			}
		}
	}
}
