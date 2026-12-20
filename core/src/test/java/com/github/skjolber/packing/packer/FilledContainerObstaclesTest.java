package com.github.skjolber.packing.packer;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxItemGroup;
import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.Packager;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.PackagerResultBuilder;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.api.packager.strategy.ContainerPackingStrategyFactory;
import com.github.skjolber.packing.cost.FixedContainerCostCalculator;
import com.github.skjolber.packing.packer.bruteforce.BruteForcePackager;
import com.github.skjolber.packing.packer.bruteforce.FastBruteForcePackager;
import com.github.skjolber.packing.packer.bruteforce.ParallelBruteForcePackager;
import com.github.skjolber.packing.packer.composite.CompositePackager;
import com.github.skjolber.packing.packer.laff.FastLargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.laff.LargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.plain.PlainPackager;
import com.github.skjolber.packing.packer.strategy.allocation.FewestContainersFitContainerPackingStrategy;
import com.github.skjolber.packing.packer.strategy.allocation.LowestCostFitContainerPackingStrategy;
import com.github.skjolber.packing.packer.strategy.bruteforce.BruteForceContainerPackingStrategy;
import com.github.skjolber.packing.packer.strategy.ordered.ParallelContainerPackingStrategy;
import com.github.skjolber.packing.virtualbox.VirtualBoxPackager;

/**
 * Obstacles which fill the container leave no free space, so the container can hold nothing: it is not used, rather than packed as if it
 * were empty (which put the boxes inside the obstacles).
 *
 * <pre>
 *   "full":  4 x 4 x 4, all of it an obstacle (one, or two slabs of 4 x 4 x 2)
 *   "empty": 4 x 4 x 4
 *   boxes:   three of 1 x 1 x 1
 * </pre>
 */
public class FilledContainerObstaclesTest {

	private static Supplier<Packager<?>> packager(String name) {
		switch (name) {
			case "plain": return () -> PlainPackager.newBuilder().build();
			case "laff": return () -> LargestAreaFitFirstPackager.newBuilder().build();
			case "fastLaff": return () -> FastLargestAreaFitFirstPackager.newBuilder().build();
			case "bruteForce": return () -> BruteForcePackager.newBuilder().build();
			case "fastBruteForce": return () -> FastBruteForcePackager.newBuilder().build();
			case "parallelBruteForce": return () -> ParallelBruteForcePackager.newBuilder().withThreads(2).withParallelizationCount(2).build();
			case "composite": return () -> CompositePackager.newBuilder()
					.withPackager(PlainPackager.newBuilder().build())
					.withPackager(FastBruteForcePackager.newBuilder().build(), 1000)
					.build();
			case "virtualBox": return () -> new VirtualBoxPackager(PlainPackager.newBuilder().build());
			default: throw new IllegalArgumentException(name);
		}
	}

	private static Placement obstacle(int x, int y, int z, int dx, int dy, int dz) {
		Box box = Box.newBuilder().withSize(dx, dy, dz).withWeight(0).build();
		for (BoxStackValue stackValue : box.getStackValues()) {
			if(stackValue.getDx() == dx && stackValue.getDy() == dy && stackValue.getDz() == dz) {
				return new Placement(stackValue, -1, x, y, z);
			}
		}
		throw new IllegalStateException();
	}

	private static List<Placement> obstacles(boolean slabs) {
		if(slabs) {
			return List.of(obstacle(0, 0, 0, 4, 4, 2), obstacle(0, 0, 2, 4, 4, 2));
		}
		return List.of(obstacle(0, 0, 0, 4, 4, 4));
	}

	private static Container full(boolean slabs) {
		return Container.newBuilder().withId("full").withSize(4, 4, 4).withMaxLoadWeight(100).build().withObstacles(obstacles(slabs));
	}

	private static Container empty() {
		return Container.newBuilder().withId("empty").withSize(4, 4, 4).withMaxLoadWeight(100).build();
	}

	private static List<BoxItem> boxItems() {
		return List.of(new BoxItem(Box.newBuilder().withId("a").withSize(1, 1, 1).withWeight(1).build(), 3));
	}

	private static List<BoxItemGroup> boxItemGroups() {
		return List.of(new BoxItemGroup("g", new ArrayList<>(boxItems())));
	}

	private static void assertPackedIntoTheEmptyContainer(PackagerResult result) {
		assertThat(result.isSuccess()).isTrue();
		assertThat(result.getContainers()).hasSize(1);
		Container container = result.getContainers().get(0);
		assertThat(container.getId()).isEqualTo("empty");
		assertThat(container.getStack().getPlacements()).hasSize(3);
	}

	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce", "composite", "virtualBox" })
	public void doesNotUseAContainerWhichTheObstaclesFill(String name) throws IOException {
		for (boolean slabs : new boolean[] { false, true }) {
			Container container = full(slabs);
			assertThat(ObstaclePoints.getFreePoints(container, container.getObstacles())).isEmpty();
			try (Packager<?> packager = packager(name).get()) {
				PackagerResult result = packager.newResultBuilder()
						.withContainerItems(List.of(new ContainerItem(container, 1)))
						.withBoxItems(boxItems())
						.withMaxContainerCount(1)
						.withInterruptDuration(10_000)
						.build();
				assertThat(result.isSuccess()).as(slabs ? "two slabs" : "one obstacle").isFalse();
				for (Container packed : result.getContainers()) {
					assertThat(packed.getStack().getPlacements()).isEmpty();
				}
			}
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce", "composite", "virtualBox" })
	public void packsIntoAnotherContainerWhenTheObstaclesFillOne(String name) throws IOException {
		for (boolean slabs : new boolean[] { false, true }) {
			for (boolean groups : new boolean[] { false, true }) {
				try (Packager<?> packager = packager(name).get()) {
					PackagerResultBuilder builder = packager.newResultBuilder()
							.withContainerItems(List.of(new ContainerItem(full(slabs), 1), new ContainerItem(empty(), 1)))
							.withMaxContainerCount(2)
							.withInterruptDuration(10_000);
					if(groups) {
						builder.withBoxItemGroups(boxItemGroups());
					} else {
						builder.withBoxItems(boxItems());
					}
					assertPackedIntoTheEmptyContainer(builder.build());
				}
			}
		}
	}

	/** The obstacles given with the container item builder, rather than with the container */
	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce", "composite", "virtualBox" })
	public void packsIntoAnotherContainerWhenTheObstaclesOfTheContainerItemBuilderFillOne(String name) throws IOException {
		Container container = Container.newBuilder().withId("full").withSize(4, 4, 4).withMaxLoadWeight(100).build();
		try (Packager<?> packager = packager(name).get()) {
			PackagerResult result = packager.newResultBuilder()
					.withContainerItem(b -> b
							.withContainerItem(container, 1)
							.withObstacles(o -> o.withObstacle(0, 0, 0, 4, 4, 4)))
					.withContainerItem(b -> b.withContainerItem(empty(), 1))
					.withBoxItems(boxItems())
					.withMaxContainerCount(2)
					.withInterruptDuration(10_000)
					.build();
			assertPackedIntoTheEmptyContainer(result);
		}
	}

	/** The filled container is the only one large enough for the box: the box does not fit, and the packager says so */
	@ParameterizedTest
	@ValueSource(strings = { "plain", "laff", "fastLaff", "bruteForce", "fastBruteForce", "parallelBruteForce", "composite", "virtualBox" })
	public void doesNotPackIntoAContainerWhichTheObstaclesFillWhenOnlyItIsLargeEnough(String name) throws IOException {
		Container small = Container.newBuilder().withId("small").withSize(2, 2, 2).withMaxLoadWeight(100).build();
		List<BoxItem> large = List.of(new BoxItem(Box.newBuilder().withId("large").withSize(3, 3, 3).withWeight(1).build(), 1));
		try (Packager<?> packager = packager(name).get()) {
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(List.of(new ContainerItem(full(false), 1), new ContainerItem(small, 1)))
					.withBoxItems(large)
					.withMaxContainerCount(2)
					.withInterruptDuration(10_000)
					.build();
			assertThat(result.isSuccess()).isFalse();
			for (Container packed : result.getContainers()) {
				assertThat(packed.getStack().getPlacements()).isEmpty();
			}
		}
	}

	/** @return the full and the empty container, the full one the cheaper (some strategies need a cost for every container) */
	private static List<ContainerItem> withCosts() {
		Container full = full(false);
		Container empty = empty();
		return List.of(new ContainerItem(full, 1, new FixedContainerCostCalculator(1, full.getVolume(), "full", 0)),
				new ContainerItem(empty, 1, new FixedContainerCostCalculator(10, empty.getVolume(), "empty", 0)));
	}

	@Test
	public void packsIntoAnotherContainerWhenTheObstaclesFillOneWithEachStrategy() {
		ExecutorService executorService = Executors.newFixedThreadPool(2);
		try {
			List<ContainerPackingStrategyFactory> factories = List.of(
					(inventory, boxes, groups, comparator, emptyResult) -> new FewestContainersFitContainerPackingStrategy(),
					(inventory, boxes, groups, comparator, emptyResult) -> new LowestCostFitContainerPackingStrategy(),
					(inventory, boxes, groups, comparator, emptyResult) -> new BruteForceContainerPackingStrategy(),
					(inventory, boxes, groups, comparator, emptyResult) -> new ParallelContainerPackingStrategy(executorService, comparator));
			for (ContainerPackingStrategyFactory factory : factories) {
				try (PlainPackager packager = PlainPackager.newBuilder().withContainerPackingStrategyFactory(factory).build()) {
					PackagerResult result = packager.newResultBuilder()
							.withContainerItems(withCosts())
							.withBoxItems(boxItems())
							.withMaxContainerCount(2)
							.withInterruptDuration(10_000)
							.build();
					assertPackedIntoTheEmptyContainer(result);
				}
			}
		} finally {
			executorService.shutdownNow();
		}
		// the default strategy for costs
		try (PlainPackager packager = PlainPackager.newBuilder().build()) {
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(withCosts())
					.withBoxItems(boxItems())
					.withMaxContainerCount(2)
					.withInterruptDuration(10_000)
					.build();
			assertPackedIntoTheEmptyContainer(result);
		}
	}
}
