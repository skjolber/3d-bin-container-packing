package com.github.skjolber.packing.accelerator.test;

import com.github.skjolber.packing.accelerator.*;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.accelerator.test.FlatTestInstances.Instance;
import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.packer.bruteforce.BruteForcePackager;

/**
 * The brute force packager (every box at every free point where it fits) with the CPU engine as its accelerator, searching with all points: the
 * placements of the packager without an accelerator in exact mode, its values when any best arrangement will do.
 */
public abstract class AbstractFlatBruteForcePackagerTest {

	/** @return the engine under test, with the options of a {@linkplain FlatEngine} */
	protected abstract BruteForceAccelerator engine(FlatEngineOptions options);


	private static final long INTERRUPT_MILLIS = 60_000L;

	private static String describe(PackagerResult result) {
		StringBuilder builder = new StringBuilder();
		for (Container container : result.getContainers()) {
			for (Placement placement : container.getStack().getPlacements()) {
				builder.append(placement.getBoxItem().getBox().getId()).append('@').append(placement.getAbsoluteX()).append(',').append(placement.getAbsoluteY()).append(',')
						.append(placement.getAbsoluteZ()).append('+').append(placement.getStackValue().getDx()).append('x').append(placement.getStackValue().getDy()).append('x')
						.append(placement.getStackValue().getDz()).append(' ');
			}
			builder.append("| ");
		}
		return builder.toString();
	}

	private static String values(PackagerResult result) {
		StringBuilder builder = new StringBuilder();
		for (Container container : result.getContainers()) {
			builder.append(container.getStack().getVolume()).append('/').append(container.getStack().getWeight()).append('/').append(container.getStack().getPlacements().size()).append(' ');
		}
		return builder.toString();
	}

	private static PackagerResult pack(BruteForcePackager packager, Instance instance) {
		List<ContainerItem> containerItems = ContainerItem.newListBuilder().withContainer(instance.container, 8).build();
		List<BoxItem> boxItems = instance.copyBoxItems();
		return packager.newResultBuilder().withContainerItems(containerItems).withBoxItems(boxItems).withMaxContainerCount(8).withInterruptDuration(INTERRUPT_MILLIS).build();
	}

	@Test
	void samePlacementsAsThePackagerWithoutAccelerator() {
		BruteForceAccelerator engine = engine(new FlatEngineOptions().withThreads(2).withMinBoxes(1).withTree(true));
		BruteForcePackager unaccelerated = BruteForcePackager.newBuilder().withTreeSearchAnyBest(false).build();
		AcceleratedBruteForcePackager accelerated = AcceleratedBruteForcePackager.newBuilder().withTreeSearchAnyBest(false).withAccelerator(engine).withAcceleratorMode(AcceleratorMode.GPU_ONLY).build();
		AcceleratedBruteForcePackager raced = AcceleratedBruteForcePackager.newBuilder().withTreeSearchAnyBest(false)
				.withAccelerator(engine).withAcceleratorMode(AcceleratorMode.AUTO).withAcceleratorGate(0).build();
		try {
			for (int seed = 0; seed < 60; seed++) {
				Instance instance = FlatTestInstances.random(seed, 5, 8);
				String expected = describe(pack(unaccelerated, instance));
				assertThat(expected).as("seed " + seed).isNotBlank();
				assertThat(describe(pack(accelerated, instance))).as("seed " + seed).isEqualTo(expected);
				assertThat(describe(pack(raced, instance))).as("seed " + seed + " raced").isEqualTo(expected);
			}
			assertThat(accelerated.getAcceleratorMismatchCount()).isZero();
			assertThat(accelerated.getAcceleratedCount()).isGreaterThan(60);
			assertThat(raced.getAcceleratorMismatchCount()).isZero();
		} finally {
			unaccelerated.close();
			accelerated.close();
			raced.close();
			engine.close();
		}
	}

	@Test
	void sameValuesWhenAnyBestWillDo() {
		BruteForceAccelerator engine = engine(new FlatEngineOptions().withThreads(2).withMinBoxes(1).withTree(true));
		BruteForcePackager unaccelerated = BruteForcePackager.newBuilder().build();
		AcceleratedBruteForcePackager accelerated = AcceleratedBruteForcePackager.newBuilder().withAccelerator(engine).withAcceleratorMode(AcceleratorMode.GPU_ONLY).build();
		try {
			for (int seed = 0; seed < 60; seed++) {
				Instance instance = FlatTestInstances.random(seed, 5, 8);
				assertThat(values(pack(accelerated, instance))).as("seed " + seed).isEqualTo(values(pack(unaccelerated, instance)));
			}
			assertThat(accelerated.getAcceleratorMismatchCount()).isZero();
			assertThat(accelerated.getAcceleratedCount()).isGreaterThan(60);
		} finally {
			unaccelerated.close();
			accelerated.close();
			engine.close();
		}
	}

	/**
	 * A container which the accelerator searches, beside one with an obstacle which the packager searches itself: the winner is placed from the points of
	 * an empty container, not from those around the obstacle of the other kind (the point calculator serves both), so it is confirmed.
	 */
	@Test
	void confirmsTheWinnerBesideAContainerWithObstacles() {
		BruteForceAccelerator engine = engine(new FlatEngineOptions().withThreads(2).withMinBoxes(1).withTree(true));
		BruteForcePackager unaccelerated = BruteForcePackager.newBuilder().withTreeSearchAnyBest(false).build();
		AcceleratedBruteForcePackager accelerated = AcceleratedBruteForcePackager.newBuilder().withTreeSearchAnyBest(false).withAccelerator(engine).withAcceleratorMode(AcceleratorMode.GPU_ONLY).build();
		Box obstacleBox = Box.newBuilder().withSize(1, 1, 1).withWeight(0).build();
		try {
			for (int seed = 0; seed < 10; seed++) {
				Instance instance = FlatTestInstances.random(seed, 5, 8);
				Container container = instance.container;
				Container obstructed = Container.newBuilder().withId("obstructed").withEmptyWeight(1).withSize(container.getDx(), container.getDy(), container.getDz())
						.withMaxLoadWeight(container.getMaxLoadWeight()).build().withObstacles(List.of(new Placement(obstacleBox.getStackValue(0), -1, 0, 0, 0)));
				for (boolean emptyFirst : new boolean[] { false, true }) {
					List<ContainerItem> containerItems = emptyFirst ? List.of(new ContainerItem(container, 8), new ContainerItem(obstructed, 8))
							: List.of(new ContainerItem(obstructed, 8), new ContainerItem(container, 8));
					String expected = describe(pack(unaccelerated, containerItems, instance.copyBoxItems()));
					assertThat(describe(pack(accelerated, containerItems, instance.copyBoxItems()))).as("seed " + seed + (emptyFirst ? ", the empty kind first" : "")).isEqualTo(expected);
				}
			}
			assertThat(accelerated.getAcceleratedCount()).isPositive();
			assertThat(accelerated.getAcceleratorMismatchCount()).isZero();
		} finally {
			unaccelerated.close();
			accelerated.close();
			engine.close();
		}
	}

	private static PackagerResult pack(BruteForcePackager packager, List<ContainerItem> containerItems, List<BoxItem> boxItems) {
		return packager.newResultBuilder().withContainerItems(containerItems).withBoxItems(boxItems).withMaxContainerCount(8).withInterruptDuration(INTERRUPT_MILLIS).build();
	}

	@Test
	void anEngineWithoutTheTreeSearchDoesNotApply() {
		// the loop over the orders takes the best point of each rotation, not all points: the packager searches itself
		BruteForceAccelerator engine = engine(new FlatEngineOptions().withThreads(2).withMinBoxes(1).withTree(false));
		BruteForcePackager unaccelerated = BruteForcePackager.newBuilder().withTreeSearchAnyBest(false).build();
		AcceleratedBruteForcePackager accelerated = AcceleratedBruteForcePackager.newBuilder().withTreeSearchAnyBest(false).withAccelerator(engine).withAcceleratorMode(AcceleratorMode.GPU_ONLY).build();
		try {
			for (int seed = 0; seed < 10; seed++) {
				Instance instance = FlatTestInstances.random(seed, 5, 8);
				assertThat(describe(pack(accelerated, instance))).as("seed " + seed).isEqualTo(describe(pack(unaccelerated, instance)));
			}
			assertThat(accelerated.getAcceleratedCount()).isZero();
			assertThat(accelerated.getAcceleratorFallbackCount()).isZero();
			assertThat(accelerated.getAcceleratorMismatchCount()).isZero();
		} finally {
			unaccelerated.close();
			accelerated.close();
			engine.close();
		}
	}

	/** With an accelerator which does not search a state twice ({@link FlatStateCache}): the same values, and every winner confirmed by the packager. */
	@Test
	void sameValuesWithTheStateCache() {
		BruteForceAccelerator engine = engine(new FlatEngineOptions().withThreads(2).withMinBoxes(1).withTree(true).withStateCache(1024));
		BruteForcePackager unaccelerated = BruteForcePackager.newBuilder().build();
		AcceleratedBruteForcePackager accelerated = AcceleratedBruteForcePackager.newBuilder().withAccelerator(engine).withAcceleratorMode(AcceleratorMode.GPU_ONLY).build();
		try {
			for (int seed = 0; seed < 60; seed++) {
				Instance instance = FlatTestInstances.random(seed, 5, 8);
				assertThat(values(pack(accelerated, instance))).as("seed " + seed).isEqualTo(values(pack(unaccelerated, instance)));
			}
			assertThat(accelerated.getAcceleratorMismatchCount()).isZero();
			assertThat(accelerated.getAcceleratedCount()).isGreaterThan(60);
		} finally {
			unaccelerated.close();
			accelerated.close();
			engine.close();
		}
	}

	private static PackagerResult packWithLoadLimit(BruteForcePackager packager, List<ContainerItem> containerItems, int kind) {
		return packager.newResultBuilder()
				.withContainerItems(containerItems)
				.withBoxItems(AbstractFlatAcceleratedPackagerTest.boxItemsWithLoadLimit(kind))
				.withMaxContainerCount(2)
				.withInterruptDuration(INTERRUPT_MILLIS)
				.build();
	}

	@Test
	void doesNotAccelerateBoxesWithLoadLimits() {
		BruteForceAccelerator engine = engine(new FlatEngineOptions().withThreads(2).withMinBoxes(1).withTree(true));
		BruteForcePackager unaccelerated = BruteForcePackager.newBuilder()
				.withTreeSearchAnyBest(false)
				.build();
		AcceleratedBruteForcePackager accelerated = AcceleratedBruteForcePackager.newBuilder()
				.withTreeSearchAnyBest(false)
				.withAccelerator(engine)
				.withAcceleratorMode(AcceleratorMode.GPU_ONLY)
				.build();
		try {
			Container container = Container.newBuilder()
					.withId("c")
					.withEmptyWeight(1)
					.withSize(4, 4, 4)
					.withMaxLoadWeight(100)
					.build();
			List<ContainerItem> containerItems = ContainerItem.newListBuilder()
					.withContainer(container, 2)
					.build();
			for (int kind = 0; kind < 4; kind++) {
				String expected = describe(packWithLoadLimit(unaccelerated, containerItems, kind));
				assertThat(expected).as("kind " + kind).isNotBlank();
				assertThat(describe(packWithLoadLimit(accelerated, containerItems, kind))).as("kind " + kind).isEqualTo(expected);
			}
			assertThat(accelerated.getAcceleratedCount()).isZero();
			assertThat(accelerated.getAcceleratorFallbackCount()).isZero();
		} finally {
			unaccelerated.close();
			accelerated.close();
			engine.close();
		}
	}
}
