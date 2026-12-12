package com.github.skjolber.packing.packer.strategy.allocation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.packer.AbstractPackager;
import com.github.skjolber.packing.packer.laff.FastLargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.laff.LargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.plain.PlainPackager;

/**
 * The search of the allocation feasibility check stops after {@link ContainerAllocationPlanner#FEASIBLE_SEARCH_BUDGET} steps, and lets the
 * packager pack.
 */
class ContainerAllocationPlannerBudgetTest {

	/**
	 * 54 boxes of 37 sizes, which fill 6239 of the 6240 volume units of four containers (a random order of the golden master tests,
	 * seed 603). They do not all fit: when the check before the first container spends its budget, the packager packs the first
	 * container, and then the check finds that the boxes left need more than the three containers left. Without the budget, the check
	 * before the first container kept the packager busy until the deadline (here 10 seconds; forever without one).
	 */
	@Test
	void givesUpPromptlyOnOrderWhichFillsContainersAlmostExactly() {
		List<Supplier<AbstractPackager<?>>> packagers = List.of(
				() -> PlainPackager.newBuilder().build(),
				() -> LargestAreaFitFirstPackager.newBuilder().build(),
				() -> FastLargestAreaFitFirstPackager.newBuilder().build());
		for (Supplier<AbstractPackager<?>> supplier : packagers) {
			try (AbstractPackager<?> packager = supplier.get()) {
				Random random = new Random(603);
				List<BoxItem> items = items(random);
				List<ContainerItem> containers = containers(random);

				assertThat(items.stream().mapToInt(BoxItem::getCount).sum()).isEqualTo(54);
				assertThat(items.stream().mapToLong(item -> item.getBox().getVolume() * item.getCount()).sum()).isEqualTo(6239);

				PackagerResult result = packager.newResultBuilder()
						.withContainerItems(containers)
						.withBoxItems(items)
						.withMaxContainerCount(4)
						.withInterruptDeadline(System.currentTimeMillis() + 10_000)
						.build();

				assertThat(result.isTimeout()).as(packager.getClass().getSimpleName()).isFalse();
				assertThat(result.isSuccess()).as(packager.getClass().getSimpleName()).isFalse();
				assertThat(result.size()).as(packager.getClass().getSimpleName()).isZero();
			}
		}
	}

	/** As the golden master tests draw them: 2 to 40 box types of 1 to 9 in each direction, any rotation, 1 or 2 of each. */
	private static List<BoxItem> items(Random random) {
		int boxCount = 2 + random.nextInt(39);
		List<BoxItem> items = new ArrayList<>();
		for (int i = 0; i < boxCount; i++) {
			Box box = Box.newBuilder()
					.withId("box-" + i)
					.withSize(1 + random.nextInt(9), 1 + random.nextInt(9), 1 + random.nextInt(9))
					.withRotate3D()
					.withWeight(1 + random.nextInt(5))
					.build();
			items.add(new BoxItem(box, 1 + random.nextInt(2)));
		}
		return items;
	}

	/** Four containers of 10 to 17 in each direction. */
	private static List<ContainerItem> containers(Random random) {
		Container container = Container.newBuilder()
				.withDescription("container")
				.withSize(10 + random.nextInt(8), 10 + random.nextInt(8), 10 + random.nextInt(8))
				.withEmptyWeight(1)
				.withMaxLoadWeight(1_000)
				.build();
		return ContainerItem.newListBuilder()
				.withContainer(container, 4)
				.build();
	}
}
