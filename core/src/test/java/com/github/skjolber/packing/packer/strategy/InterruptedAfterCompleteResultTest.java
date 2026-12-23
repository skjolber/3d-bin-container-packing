package com.github.skjolber.packing.packer.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.packager.strategy.ContainerPackingStrategyFactory;
import com.github.skjolber.packing.packer.bruteforce.BruteForcePackager;
import com.github.skjolber.packing.packer.strategy.bruteforce.BruteForceContainerPackingStrategy;
import com.github.skjolber.packing.packer.strategy.ordered.ParallelContainerPackingStrategy;

/** A strategy which holds all the boxes already, and is interrupted while it tries for better containers, returns what it has. */
class InterruptedAfterCompleteResultTest {

	private static ContainerItem container(int dx, int dy, int count) {
		return new ContainerItem(Container.newBuilder().withId(dx + "x" + dy).withEmptyWeight(1).withSize(dx, dy, 1).withMaxLoadWeight(100).build(), count);
	}

	/** @return the containers of six unit cubes, or "timeout" */
	private static String pack(ContainerPackingStrategyFactory factory, long maxSteps, int maxContainers, ContainerItem... containers) {
		BruteForcePackager.Builder builder = BruteForcePackager.newBuilder().withMaxSteps(maxSteps);
		if(factory != null) {
			builder.withContainerPackingStrategyFactory(factory);
		}
		try (BruteForcePackager packager = builder.build()) {
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(containers)
					.withBoxItems(new BoxItem(Box.newBuilder().withId("cube").withSize(1, 1, 1).withWeight(1).build(), 6))
					.withMaxContainerCount(maxContainers)
					.build();
			if(result.isTimeout()) {
				assertThat(result.isSuccess()).isFalse();
				return "timeout";
			}
			List<String> ids = new ArrayList<>();
			for (Container container : result.getContainers()) {
				ids.add(container.getId());
			}
			return String.join(" ", ids);
		}
	}

	@Test
	void singleContainerOfTheOrderedStrategy() {
		ContainerItem[] containers = { container(1, 6, 1), container(6, 1, 1), container(7, 1, 1) };
		// seven steps are the search of one container: the binary search starts with the middle one
		assertThat(pack(null, 6, 2, containers)).isEqualTo("timeout");
		assertThat(pack(null, 7, 2, containers)).isEqualTo("6x1");
		assertThat(pack(null, 13, 2, containers)).isEqualTo("6x1");
		assertThat(pack(null, 14, 2, containers)).isEqualTo("1x6");
		assertThat(pack(null, 7, 1, containers)).isEqualTo("6x1");
	}

	@Test
	void bruteForceStrategy() {
		// two of the small containers are found first, then the one which holds them all
		ContainerPackingStrategyFactory factory = (inventory, boxes, groups, comparator, emptyResult) -> new BruteForceContainerPackingStrategy();
		List<String> results = new ArrayList<>();
		for (int maxSteps = 1; maxSteps < 200; maxSteps++) {
			String result = pack(factory, maxSteps, 2, container(3, 1, 2), container(6, 1, 1));
			if(results.isEmpty() || !results.get(results.size() - 1).equals(result)) {
				results.add(result);
			}
		}
		assertThat(results).containsExactly("timeout", "3x1 3x1", "6x1");
	}

	@Test
	void parallelStrategy() {
		// a single thread, so the first container is searched first
		ExecutorService executorService = Executors.newSingleThreadExecutor();
		try {
			ContainerPackingStrategyFactory factory = (inventory, boxes, groups, comparator, emptyResult) -> new ParallelContainerPackingStrategy(executorService, comparator);
			assertThat(pack(factory, 6, 2, container(1, 6, 1), container(6, 1, 1))).isEqualTo("timeout");
			for (int maxSteps = 7; maxSteps < 20; maxSteps++) {
				assertThat(pack(factory, maxSteps, 2, container(1, 6, 1), container(6, 1, 1))).as("steps %d", maxSteps).isEqualTo("1x6");
			}
		} finally {
			executorService.shutdownNow();
		}
	}
}
