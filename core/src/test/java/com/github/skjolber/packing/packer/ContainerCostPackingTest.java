package com.github.skjolber.packing.packer;

import static org.assertj.core.api.Assertions.assertThat;
import static com.github.skjolber.packing.test.ascii.PackagerResultFigures.figure;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxItemGroup;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.cost.ContainerCostCalculator;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptSupplier;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptedException;
import com.github.skjolber.packing.api.packager.strategy.ContainerInventory;
import com.github.skjolber.packing.api.packager.strategy.ContainerResult;
import com.github.skjolber.packing.api.packager.strategy.ContainerPackingStrategy;
import com.github.skjolber.packing.api.packager.strategy.PackagerSession;
import com.github.skjolber.packing.cost.BucketContainerCostCalculator;
import com.github.skjolber.packing.cost.FixedContainerCostCalculator;
import com.github.skjolber.packing.cost.LinearBucketWeightContainerCostCalculator;
import com.github.skjolber.packing.packer.bruteforce.BruteForcePackager;
import com.github.skjolber.packing.packer.bruteforce.FastBruteForcePackager;
import com.github.skjolber.packing.packer.bruteforce.ParallelBruteForcePackager;
import com.github.skjolber.packing.packer.laff.LargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.plain.PlainPackager;
import com.github.skjolber.packing.packer.strategy.allocation.LowestCostFitContainerPackingStrategy;
import com.github.skjolber.packing.packer.strategy.bruteforce.BruteForceContainerPackingStrategy;
import com.github.skjolber.packing.packer.strategy.bruteforce.LowestCostControls;
import com.github.skjolber.packing.packer.strategy.cost.ContainerItemsCostCalculator;
import com.github.skjolber.packing.packer.strategy.cost.EstimatingContainerItemsCostCalculator;
import com.github.skjolber.packing.test.assertj.PackagerResultAssert;

class ContainerCostPackingTest {

	@Test
	void costAwareStrategyOwnsCostCalculator() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		AtomicInteger estimates = new AtomicInteger();
		EstimatingContainerItemsCostCalculator delegate = new EstimatingContainerItemsCostCalculator();
		ContainerItemsCostCalculator calculator = new ContainerItemsCostCalculator() {
			@Override
			public long getMinimumCost(ContainerInventory containers, List<BoxItem> boxes, int maxCount) {
				estimates.incrementAndGet();
				return delegate.getMinimumCost(containers, boxes, maxCount);
			}

			@Override
			public long getGroupMinimumCost(ContainerInventory containers, List<BoxItemGroup> groups, int maxCount) {
				estimates.incrementAndGet();
				return delegate.getGroupMinimumCost(containers, groups, maxCount);
			}
		};
		try {
			useStrategyFactory(packager,
					() -> new BruteForceContainerPackingStrategy(new LowestCostControls(calculator)));
			PackagerResult result = packager.newResultBuilder().withContainerItems(planContainers())
					.withMaxContainerCount(2).withBoxItems(twoBoxes())
					.build();
			// <figure>
			// container 1 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			//
			// container 2 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);
			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(estimates).hasPositiveValue();
		} finally {
			packager.close();
		}
	}

	@Test
	void packagerStrategyFactoryReceivesContainerCostStatus() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			List<Boolean> costStatuses = new ArrayList<>();
			packager.setContainerPackingStrategyFactory((calculator, boxes, groups, comparator, emptyResult) -> {
				costStatuses.add(calculator.hasCost());
				return (interrupt, session) -> new ContainerResult(0, List.of());
			});

			packager.newResultBuilder().withContainerItems(List.of(new ContainerItem(container("plain"), 1)))
					.withBoxItems(boxItem()).build();
			packager.newResultBuilder().withContainerItems(costedContainers())
					.withBoxItems(boxItem()).build();

			assertThat(costStatuses).containsExactly(false, true);
		} finally {
			packager.close();
		}
	}

	@Test
	void groupCountLimitsBruteForceContainerSearchDepth() {
		List<ContainerItem> containers = ContainerItem.newListBuilder()
				.withContainer(container("group"), 3).build();
		ContainerPackingStrategy strategy = (interrupt, session) -> {
			assertThat(session.countRemainingBoxes()).isEqualTo(2);
			assertThat(session.getRemainingBoxItemGroups()).hasSize(1);
			assertThat(session.getContainerInventory().getContainerCount()).isEqualTo(1);
			assertThat(session.getMaxContainerCount()).isEqualTo(1);
			return new BruteForceContainerPackingStrategy().pack(interrupt, session);
		};
		PlainPackager plain = PlainPackager.newBuilder().build();
		BruteForcePackager brute = BruteForcePackager.newBuilder().build();
		try {
			useStrategy(plain, strategy);
			useStrategy(brute, strategy);
			assertThat(plain.newResultBuilder().withContainerItems(containers)
					.withMaxContainerCount(1000).withBoxItemGroups(new BoxItemGroup("pair", List.of(twoBoxes())))
					.build().isSuccess()).isTrue();
			assertThat(brute.newResultBuilder().withContainerItems(containers)
					.withMaxContainerCount(1000).withBoxItemGroups(new BoxItemGroup("pair", List.of(twoBoxes())))
					.build().isSuccess()).isTrue();
		} finally {
			plain.close();
			brute.close();
		}
	}

	@Test
	void everyPackagerSessionCanBeRecreatedRepeatedly() {
		List<ContainerItem> containerItems = ContainerItem.newListBuilder()
				.withContainer(container("single"), 1).build();
		PlainPackager plain = PlainPackager.newBuilder().build();
		LargestAreaFitFirstPackager laff = LargestAreaFitFirstPackager.newBuilder().build();
		BruteForcePackager bruteForce = BruteForcePackager.newBuilder().build();
		FastBruteForcePackager fastBruteForce = FastBruteForcePackager.newBuilder().build();
		ParallelBruteForcePackager parallel = ParallelBruteForcePackager.newBuilder()
				.withThreads(2).withParallelizationCount(2).build();
		try {
			ContainerPackingStrategy strategy = this::packFromRecreatedSession;
			useStrategy(plain, strategy);
			useStrategy(laff, strategy);
			useStrategy(bruteForce, strategy);
			useStrategy(fastBruteForce, strategy);
			useStrategy(parallel, strategy);
			assertThat(plain.newResultBuilder().withContainerItems(containerItems)
					.withBoxItems(boxItem()).build().isSuccess()).isTrue();
			assertThat(plain.newResultBuilder().withContainerItems(containerItems)
					.withBoxItemGroups(new BoxItemGroup("group", List.of(boxItem()))).build().isSuccess()).isTrue();
			assertThat(laff.newResultBuilder().withContainerItems(containerItems)
					.withBoxItems(boxItem()).build().isSuccess()).isTrue();
			assertThat(laff.newResultBuilder().withContainerItems(containerItems)
					.withBoxItemGroups(new BoxItemGroup("group", List.of(boxItem()))).build().isSuccess()).isTrue();
			assertThat(bruteForce.newResultBuilder().withContainerItems(containerItems)
					.withBoxItems(boxItem()).build().isSuccess()).isTrue();
			assertThat(bruteForce.newResultBuilder().withContainerItems(containerItems)
					.withBoxItemGroups(new BoxItemGroup("group", List.of(boxItem()))).build().isSuccess()).isTrue();
			assertThat(fastBruteForce.newResultBuilder().withContainerItems(containerItems)
					.withBoxItems(boxItem()).build().isSuccess()).isTrue();
			assertThat(fastBruteForce.newResultBuilder().withContainerItems(containerItems)
					.withBoxItemGroups(new BoxItemGroup("group", List.of(boxItem()))).build().isSuccess()).isTrue();
			assertThat(parallel.newResultBuilder().withContainerItems(containerItems)
					.withBoxItems(boxItem()).build().isSuccess()).isTrue();
			assertThat(parallel.newResultBuilder().withContainerItems(containerItems)
					.withBoxItemGroups(new BoxItemGroup("group", List.of(boxItem()))).build().isSuccess()).isTrue();
		} finally {
			plain.close();
			laff.close();
			bruteForce.close();
			fastBruteForce.close();
			parallel.close();
		}
	}

	private ContainerResult packFromRecreatedSession(PackagerInterruptSupplier interrupt,
			PackagerSession session) throws PackagerInterruptedException {
		assertThat(session.countRemainingBoxes()).isEqualTo(1);
		assertThat(session.getContainerItem(0).getCount()).isEqualTo(1);
		Container firstPacking = session.accept(session.attempt(0, null, true));
		assertThat(session.countRemainingBoxes()).isZero();
		assertThat(firstPacking.getStack().size()).isEqualTo(1);

		PackagerSession first = session.fresh();
		assertThat(first.countRemainingBoxes()).isEqualTo(1);
		first.accept(first.attempt(0, null, true));
		assertThat(first.countRemainingBoxes()).isZero();

		PackagerSession second = first.fresh();
		assertThat(second.countRemainingBoxes()).isEqualTo(1);
		assertThat(second.getContainerItem(0).getCount()).isEqualTo(1);
		Container packed = second.accept(second.attempt(0, null, true));
		return new ContainerResult(second.getContainerInventory().getCost(), List.of(packed));
	}

	@Test
	void freshRestartsPartiallyConsumedBruteForceSessions() {
		List<ContainerItem> containerItems = ContainerItem.newListBuilder()
				.withContainer(Container.newBuilder().withSize(1, 1, 1).withMaxLoadWeight(1).build(), 2)
				.build();
		BruteForcePackager bruteForce = BruteForcePackager.newBuilder().build();
		FastBruteForcePackager fastBruteForce = FastBruteForcePackager.newBuilder().build();
		ParallelBruteForcePackager parallel = ParallelBruteForcePackager.newBuilder()
				.withThreads(2).withParallelizationCount(2).build();
		try {
			ContainerPackingStrategy strategy = this::packAfterPartialRestart;
			useStrategy(bruteForce, strategy);
			useStrategy(fastBruteForce, strategy);
			useStrategy(parallel, strategy);
			assertThat(bruteForce.newResultBuilder().withContainerItems(containerItems).withMaxContainerCount(2)
					.withBoxItems(twoBoxes()).build().isSuccess()).isTrue();
			assertThat(fastBruteForce.newResultBuilder().withContainerItems(containerItems).withMaxContainerCount(2)
					.withBoxItems(twoBoxes()).build().isSuccess()).isTrue();
			assertThat(parallel.newResultBuilder().withContainerItems(containerItems).withMaxContainerCount(2)
					.withBoxItems(twoBoxes()).build().isSuccess()).isTrue();
			assertThat(bruteForce.newResultBuilder().withContainerItems(containerItems).withMaxContainerCount(2)
					.withBoxItemGroups(new BoxItemGroup("first", List.of(boxItem())), new BoxItemGroup("second", List.of(boxItem())))
					.build().isSuccess()).isTrue();
			assertThat(fastBruteForce.newResultBuilder().withContainerItems(containerItems).withMaxContainerCount(2)
					.withBoxItemGroups(new BoxItemGroup("first", List.of(boxItem())), new BoxItemGroup("second", List.of(boxItem())))
					.build().isSuccess()).isTrue();
			assertThat(parallel.newResultBuilder().withContainerItems(containerItems).withMaxContainerCount(2)
					.withBoxItemGroups(new BoxItemGroup("first", List.of(boxItem())), new BoxItemGroup("second", List.of(boxItem())))
					.build().isSuccess()).isTrue();
		} finally {
			bruteForce.close();
			fastBruteForce.close();
			parallel.close();
		}
	}

	private ContainerResult packAfterPartialRestart(PackagerInterruptSupplier interrupt,
			PackagerSession session) throws PackagerInterruptedException {
		assertThat(session.countRemainingBoxes()).isEqualTo(2);
		Container beforeRestart = session.accept(session.attempt(0, null, false));
		assertThat(beforeRestart.getStack().size()).isEqualTo(1);
		assertThat(session.countRemainingBoxes()).isEqualTo(1);

		PackagerSession restarted = session.fresh();
		assertThat(restarted.countRemainingBoxes()).isEqualTo(2);
		assertThat(restarted.getContainerItem(0).getCount()).isEqualTo(2);
		Container first = restarted.accept(restarted.attempt(0, null, false));
		Container second = restarted.accept(restarted.attempt(0, null, true));
		assertThat(restarted.countRemainingBoxes()).isZero();
		assertThat(session.countRemainingBoxes()).isEqualTo(1);
		assertThat(beforeRestart.getStack().size()).isEqualTo(1);
		return new ContainerResult(restarted.getContainerInventory().getCost(), List.of(first, second));
	}

	@Test
	void costPlannerChoosesLowestCostContainer() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(costedContainers())
					.withBoxItems(boxItem())
					.build();
			// <figure>
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).singleElement()
					.extracting(Container::getId).isEqualTo("cheap");
		} finally {
			packager.close();
		}
	}

	@Test
	void costPlannerChoosesTwoSmallContainersOverOneExpensiveContainer() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(planContainers())
					.withMaxContainerCount(2)
					.withBoxItems(twoBoxes())
					.build();
			// <figure>
			// container 1 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			//
			// container 2 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId)
					.containsExactly("small", "small");
		} finally {
			packager.close();
		}
	}

	@Test
	void costPlannerIsUsedByBruteForcePackager() {
		FastBruteForcePackager packager = FastBruteForcePackager.newBuilder().build();
		try {
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(planContainers())
					.withMaxContainerCount(2)
					.withBoxItems(twoBoxes())
					.build();
			// <figure>
			// container 1 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			//
			// container 2 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId)
					.containsExactly("small", "small");
		} finally {
			packager.close();
		}
	}

	@Test
	void bruteForceStrategyCanOverrideCostPlanning() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			AtomicInteger comparisons = new AtomicInteger();
			useStrategyFactory(packager, () -> comparisonStrategy((first, second) -> {
						comparisons.incrementAndGet();
						return Boolean.compare(first.get(0).getId().equals("medium"), second.get(0).getId().equals("medium"));
					}));
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(costedContainers())
					.withBoxItems(boxItem())
					.build();
			// <figure>
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).singleElement()
					.extracting(Container::getId).isEqualTo("medium");
			assertThat(comparisons).hasValue(2);
		} finally {
			packager.close();
		}
	}

	@Test
	void bruteForceStrategyCanCompareTotalContainerCost() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			List<ContainerItem> containerItems = planContainers();
			Map<String, ContainerCostCalculator> calculators = new HashMap<>();
			for(ContainerItem item : containerItems) {
				calculators.put(item.getContainer().getId(), item.getCostCalculator());
			}
			// positive when the first packing is cheaper
			useStrategyFactory(packager, () -> comparisonStrategy((first, second) ->
					Long.compare(totalCost(calculators, second), totalCost(calculators, first))));
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(containerItems)
					.withMaxContainerCount(2)
					.withBoxItems(twoBoxes())
					.build();
			// <figure>
			// container 1 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			//
			// container 2 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId)
					.containsExactly("small", "small");
		} finally {
			packager.close();
		}
	}

	@Test
	void costAwareBruteForceStrategyFindsCheapestCompleteSequence() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			useStrategyFactory(packager,
					() -> new BruteForceContainerPackingStrategy(new LowestCostControls()));
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(planContainers())
					.withMaxContainerCount(2)
					.withBoxItems(twoBoxes())
					.build();
			// <figure>
			// container 1 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			//
			// container 2 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId)
					.containsExactly("small", "small");
		} finally {
			packager.close();
		}
	}

	@Test
	void costAwareBruteForceStrategyPrefersFewerContainersAtEqualCost() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			Container small = Container.newBuilder().withId("small")
					.withSize(1, 1, 1).withMaxLoadWeight(1).build();
			Container large = Container.newBuilder().withId("large")
					.withSize(2, 1, 1).withMaxLoadWeight(2).build();
			List<ContainerItem> containers = ContainerItem.newListBuilder()
					.withContainer(small, 2, cost(40, 1))
					.withContainer(large, 1, cost(80, 2))
					.build();
			useStrategyFactory(packager,
					() -> new BruteForceContainerPackingStrategy(new LowestCostControls()));
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(containers)
					.withMaxContainerCount(2)
					.withBoxItems(twoBoxes())
					.build();
			// <figure>
			//   z                         z                         y                         z
			//                             1 +-------+-------+       1 +-------+-------+       1 +-------+
			//   | /-------/-------|   y     |       |       |         |       |       |         |       |
			//   |/       /       /|         |   A   |   B   |         |   A   |   B   |         |   B   |
			// 1 |-------|-------| | /       |       |       |         |       |       |         |       |
			//   |       |       | |/      0 +-------+-------+       0 +-------+-------+       0 +-------+
			//   |   A   |   B   | | 1       0       1       2   x     0       1       2   x     0       1   y
			//   |       |       |/
			// 0 |-------|-------|-- x
			//   0       1       2
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId)
					.containsExactly("large");
		} finally {
			packager.close();
		}
	}

	@Test
	void costAwareBruteForceStrategyComparesActualLoadCost() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			Container variable = Container.newBuilder().withId("variable")
					.withSize(1, 1, 1).withMaxLoadWeight(1).build();
			Container fixed = Container.newBuilder().withId("fixed")
					.withSize(1, 1, 1).withMaxLoadWeight(1).build();
			List<ContainerItem> containers = ContainerItem.newListBuilder()
					.withContainer(variable, 1, new LinearBucketWeightContainerCostCalculator(0, 0, 1, 10, 1, 1, null, 0))
					.withContainer(fixed, 1, cost(5, 1))
					.build();
			useStrategyFactory(packager,
					() -> new BruteForceContainerPackingStrategy(new LowestCostControls()));
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(containers)
					.withBoxItems(boxItem())
					.build();
			// <figure>
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId)
					.containsExactly("fixed");
		} finally {
			packager.close();
		}
	}

	@Test
	void costEstimateFollowsForkedAndFreshSessionInventory() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		BruteForcePackager bruteForce = BruteForcePackager.newBuilder().build();
		try {
			ContainerItemsCostCalculator calculator = new EstimatingContainerItemsCostCalculator();
			ContainerPackingStrategy strategy = (interrupt, session) -> {
				assertThat(estimateMinimumCost(calculator, session, 2)).isEqualTo(80);
				PackagerSession branch = session.fork();
				branch.accept(branch.attempt(1, null, false));
				assertThat(estimateMinimumCost(calculator, branch, 1)).isEqualTo(40);
				assertThat(estimateMinimumCost(calculator, session, 2)).isEqualTo(80);
				assertThat(estimateMinimumCost(calculator, branch.fresh(), 2)).isEqualTo(80);
				return new BruteForceContainerPackingStrategy(new LowestCostControls(calculator)).pack(interrupt, session);
			};
			useStrategy(packager, strategy);
			useStrategy(bruteForce, strategy);
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(planContainers())
					.withMaxContainerCount(2)
					.withBoxItems(twoBoxes())
					.build();
			// <figure>
			// container 1 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			//
			// container 2 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);
			PackagerResultAssert.assertThat(result).isSuccess();
			PackagerResult grouped = bruteForce.newResultBuilder()
					.withContainerItems(planContainers())
					.withMaxContainerCount(2)
					.withBoxItemGroups(twoGroups())
					.build();
			// <figure>
			// container 1 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			//
			// container 2 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(grouped);
			assertThat(grouped.isSuccess()).isTrue();
		} finally {
			packager.close();
			bruteForce.close();
		}
	}

	@Test
	void bruteForceStrategyExploresCompleteContainerSequences() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			AtomicInteger comparisons = new AtomicInteger();
			useStrategyFactory(packager, () -> comparisonStrategy((first, second) -> {
				comparisons.incrementAndGet();
				int compare = Integer.compare(first.size(), second.size());
				if(compare != 0) {
					return compare;
				}
				return Integer.compare(countSmall(first), countSmall(second));
			}));
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(planContainers())
					.withMaxContainerCount(2)
					.withBoxItems(twoBoxes())
					.build();
			// <figure>
			// container 1 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			//
			// container 2 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId)
					.containsExactly("small", "small");
			assertThat(comparisons.get()).isGreaterThanOrEqualTo(2);
			for(Container container : result.getContainers()) {
				container.getStack().forEach(placement -> {
					Box placedBox = placement.getStackValue().getBox();
					assertThat(placement.getBoxItem().getBox()).isSameAs(placedBox);
				});
			}
		} finally {
			packager.close();
		}
	}

	@Test
	void bruteForceContainerPackingStrategyWorksWithFastBruteForcePackager() {
		FastBruteForcePackager packager = FastBruteForcePackager.newBuilder().build();
		try {
			useStrategyFactory(packager, () -> comparisonStrategy((first, second) ->
					Integer.compare(first.size(), second.size())));
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(planContainers())
					.withMaxContainerCount(2)
					.withBoxItems(twoBoxes())
					.build();
			// <figure>
			// container 1 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			//
			// container 2 of 2: large
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess().hasContainerCount(2);
		} finally {
			packager.close();
		}
	}

	@Test
	void bruteForceContainerPackingStrategyWorksWithGroups() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			useStrategyFactory(packager, () -> comparisonStrategy((first, second) ->
					Integer.compare(first.size(), second.size())));
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(planContainers())
					.withMaxContainerCount(2)
					.withBoxItemGroups(new BoxItemGroup("first", List.of(boxItem())),
							new BoxItemGroup("second", List.of(boxItem())))
					.build();
			// <figure>
			// container 1 of 2: small
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			//
			// container 2 of 2: large
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess().hasContainerCount(2);
		} finally {
			packager.close();
		}
	}

	@Test
	void bruteForceContainerPackingStrategyForksEachPackagerSession() {
		BruteForcePackager brute = BruteForcePackager.newBuilder().build();
		FastBruteForcePackager fast = FastBruteForcePackager.newBuilder().build();
		ParallelBruteForcePackager parallel = ParallelBruteForcePackager.newBuilder()
				.withThreads(2).withParallelizationCount(2).build();
		LargestAreaFitFirstPackager laff = LargestAreaFitFirstPackager.newBuilder().build();
		try {
			Supplier<ContainerPackingStrategy> strategyFactory = () -> comparisonStrategy(
					(first, second) -> Integer.compare(first.size(), second.size()));
			useStrategyFactory(brute, strategyFactory);
			useStrategyFactory(fast, strategyFactory);
			useStrategyFactory(parallel, strategyFactory);
			useStrategyFactory(laff, strategyFactory);
			assertThat(brute.newResultBuilder().withContainerItems(planContainers()).withMaxContainerCount(2)
					.withBoxItems(twoBoxes()).build().getContainers()).hasSize(2);
			assertThat(brute.newResultBuilder().withContainerItems(planContainers()).withMaxContainerCount(2)
					.withBoxItemGroups(twoGroups()).build().getContainers()).hasSize(2);
			assertThat(fast.newResultBuilder().withContainerItems(planContainers()).withMaxContainerCount(2)
					.withBoxItemGroups(twoGroups()).build().getContainers()).hasSize(2);
			assertThat(parallel.newResultBuilder().withContainerItems(planContainers()).withMaxContainerCount(2)
					.withBoxItems(twoBoxes()).build().getContainers()).hasSize(2);
			assertThat(parallel.newResultBuilder().withContainerItems(planContainers()).withMaxContainerCount(2)
					.withBoxItemGroups(twoGroups()).build().getContainers()).hasSize(2);
			assertThat(laff.newResultBuilder().withContainerItems(planContainers()).withMaxContainerCount(2)
					.withBoxItems(twoBoxes()).build().getContainers()).hasSize(2);
			assertThat(laff.newResultBuilder().withContainerItems(planContainers()).withMaxContainerCount(2)
					.withBoxItemGroups(twoGroups()).build().getContainers()).hasSize(2);
		} finally {
			brute.close();
			fast.close();
			parallel.close();
			laff.close();
		}
	}

	private BoxItemGroup[] twoGroups() {
		return new BoxItemGroup[] {
				new BoxItemGroup("first", List.of(boxItem())),
				new BoxItemGroup("second", List.of(boxItem()))
		};
	}

	@Test
	void bruteForceStrategySearchesBothContainerOrders() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			Container first = Container.newBuilder().withId("first").withSize(1, 1, 1).withMaxLoadWeight(1).build();
			Container second = Container.newBuilder().withId("second").withSize(1, 1, 1).withMaxLoadWeight(1).build();
			List<ContainerItem> containers = ContainerItem.newListBuilder()
					.withContainer(first, 1)
					.withContainer(second, 1)
					.build();
			useStrategyFactory(packager, () -> comparisonStrategy((left, right) ->
					Boolean.compare(left.get(0).getId().equals("second"), right.get(0).getId().equals("second"))));
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(containers)
					.withMaxContainerCount(2)
					.withBoxItems(twoBoxes())
					.build();
			// <figure>
			// container 1 of 2: second
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			//
			// container 2 of 2: first
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId)
					.containsExactly("second", "first");
		} finally {
			packager.close();
		}
	}

	private int countSmall(List<Container> containers) {
		int count = 0;
		for(Container container : containers) {
			if(container.getId().equals("small")) {
				count++;
			}
		}
		return count;
	}

	private static void useStrategy(AbstractPackager<?> packager, ContainerPackingStrategy strategy) {
		packager.setContainerPackingStrategyFactory((calculator, boxes, groups, comparator, emptyResult) -> strategy);
	}

	private static void useStrategyFactory(AbstractPackager<?> packager,
			Supplier<? extends ContainerPackingStrategy> strategyFactory) {
		packager.setContainerPackingStrategyFactory((calculator, boxes, groups, comparator, emptyResult) -> strategyFactory.get());
	}

	private static long totalCost(Map<String, ContainerCostCalculator> calculators, List<Container> containers) {
		long total = 0;
		for(Container container : containers) {
			total += calculators.get(container.getId()).calculateCost(container.getLoadWeight());
		}
		return total;
	}

	private static BruteForceContainerPackingStrategy comparisonStrategy(Comparator<List<Container>> comparator) {
		return new BruteForceContainerPackingStrategy(new ComparisonControls(comparator));
	}

	private static class ComparisonControls implements BruteForceContainerPackingStrategy.Controls {

		private final Comparator<List<Container>> comparator;
		private ContainerResult best;

		private ComparisonControls(Comparator<List<Container>> comparator) {
			this.comparator = comparator;
		}

		@Override
		public ComparisonControls copy() {
			ComparisonControls copy = new ComparisonControls(comparator);
			copy.best = best;
			return copy;
		}

		@Override
		public boolean attempt(List<Container> containers, PackagerSession state,
				List<Integer> availableContainerIndexes, int selectedContainerIndex) {
			return true;
		}

		@Override
		public boolean result(ContainerResult result) {
			if(best == null || comparator.compare(best.getPackList(), result.getPackList()) < 0) {
				best = result;
			}
			return true;
		}

		@Override
		public ContainerResult getResult() {
			return best;
		}
	}

	@Test
	void costPlannerDoesNotUseContainerWithoutCostForTheLoad() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			// the parcel rate card ends at weight 10: the cheaper parcel has no cost for the box of weight 20
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(parcelsOrPallet(100, 50))
					.withBoxItems(boxes(20, 1))
					.build();
			// <figure>
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId).containsExactly("pallet");
			assertThat(result.getCost()).isEqualTo(100);
		} finally {
			packager.close();
		}
	}

	@Test
	void costPlannerHasNoResultWhenNoContainerHasCostForTheLoad() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			Container parcel = parcel(100);
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(ContainerItem.newListBuilder()
							.withContainer(parcel, 2, parcelRates(parcel, 50))
							.build())
					.withBoxItems(boxes(20, 1))
					.build();

			PackagerResultAssert.assertThat(result).isNotSuccess();
		} finally {
			packager.close();
		}
	}

	@Test
	void costPlannerUsesContainerWhenItsMaxLoadWeightIsWithinItsRateCard() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			// a parcel holds both boxes, a load of 12 which it has no cost for: it is not used, though one box each in two parcels costs less
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(parcelsOrPallet(100, 40))
					.withMaxContainerCount(2)
					.withBoxItems(boxes(6, 2))
					.build();
			// <figure>
			//   z                         z                         y                         z
			//                             1 +-------+-------+       1 +-------+-------+       1 +-------+
			//   | /-------/-------|   y     |       |       |         |       |       |         |       |
			//   |/       /       /|         |   A   |   B   |         |   A   |   B   |         |   B   |
			// 1 |-------|-------| | /       |       |       |         |       |       |         |       |
			//   |       |       | |/      0 +-------+-------+       0 +-------+-------+       0 +-------+
			//   |   A   |   B   | | 1       0       1       2   x     0       1       2   x     0       1   y
			//   |       |       |/
			// 0 |-------|-------|-- x
			//   0       1       2
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId).containsExactly("pallet");
			assertThat(result.getCost()).isEqualTo(100);

			// with the max load weight of the parcel within its rate card, a parcel takes one box
			result = packager.newResultBuilder()
					.withContainerItems(parcelsOrPallet(9, 40))
					.withMaxContainerCount(2)
					.withBoxItems(boxes(6, 2))
					.build();
			// <figure>
			// container 1 of 2: parcel
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			//
			// container 2 of 2: parcel
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId).containsExactly("parcel", "parcel");
			assertThat(result.getCost()).isEqualTo(80);
		} finally {
			packager.close();
		}
	}

	@Test
	void lowestCostFitDoesNotUseContainerWithoutCostForTheLoad() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			useStrategyFactory(packager, LowestCostFitContainerPackingStrategy::new);
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(parcelsOrPallet(100, 50))
					.withBoxItems(boxes(20, 1))
					.build();
			// <figure>
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId).containsExactly("pallet");
		} finally {
			packager.close();
		}
	}

	@Test
	void lowestCostFitDoesNotUseContainerWithoutCostForTheLoadOfOneContainer() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			useStrategyFactory(packager, LowestCostFitContainerPackingStrategy::new);
			// in one container, the boxes are a load of 12, which the parcel has no cost for
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(parcelsOrPallet(100, 40))
					.withBoxItems(boxes(6, 2))
					.build();
			// <figure>
			//   z                         z                         y                         z
			//                             1 +-------+-------+       1 +-------+-------+       1 +-------+
			//   | /-------/-------|   y     |       |       |         |       |       |         |       |
			//   |/       /       /|         |   A   |   B   |         |   A   |   B   |         |   B   |
			// 1 |-------|-------| | /       |       |       |         |       |       |         |       |
			//   |       |       | |/      0 +-------+-------+       0 +-------+-------+       0 +-------+
			//   |   A   |   B   | | 1       0       1       2   x     0       1       2   x     0       1   y
			//   |       |       |/
			// 0 |-------|-------|-- x
			//   0       1       2
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId).containsExactly("pallet");
		} finally {
			packager.close();
		}
	}

	@Test
	void lowestCostFitDoesNotUseContainerWithoutCostForTheLoadOfSeveralContainers() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			useStrategyFactory(packager, LowestCostFitContainerPackingStrategy::new);
			// the plan of one box per parcel is the cheapest, but the parcel packs both boxes, a load which it has no cost for
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(parcelsOrPallet(100, 40))
					.withMaxContainerCount(2)
					.withBoxItems(boxes(6, 2))
					.build();
			// <figure>
			//   z                         z                         y                         z
			//                             1 +-------+-------+       1 +-------+-------+       1 +-------+
			//   | /-------/-------|   y     |       |       |         |       |       |         |       |
			//   |/       /       /|         |   A   |   B   |         |   A   |   B   |         |   B   |
			// 1 |-------|-------| | /       |       |       |         |       |       |         |       |
			//   |       |       | |/      0 +-------+-------+       0 +-------+-------+       0 +-------+
			//   |   A   |   B   | | 1       0       1       2   x     0       1       2   x     0       1   y
			//   |       |       |/
			// 0 |-------|-------|-- x
			//   0       1       2
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId).containsExactly("pallet");

			result = packager.newResultBuilder()
					.withContainerItems(parcelsOrPallet(9, 40))
					.withMaxContainerCount(2)
					.withBoxItems(boxes(6, 2))
					.build();
			// <figure>
			// container 1 of 2: parcel
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			//
			// container 2 of 2: parcel
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId).containsExactly("parcel", "parcel");
		} finally {
			packager.close();
		}
	}

	@Test
	void lowestCostBruteForceStrategyDoesNotUseContainerWithoutCostForTheLoad() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			useStrategyFactory(packager, () -> new BruteForceContainerPackingStrategy(new LowestCostControls()));
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(parcelsOrPallet(100, 50))
					.withBoxItems(boxes(20, 1))
					.build();
			// <figure>
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).extracting(Container::getId).containsExactly("pallet");
			assertThat(result.getCost()).isEqualTo(100);
		} finally {
			packager.close();
		}
	}

	/**
	 * @param parcelMaxLoadWeight the max load weight of a parcel; its rate card ends at weight 10
	 * @param parcelCost the cost of a parcel
	 * @return two parcels and a pallet (cost 100), each for two boxes of 1 x 1 x 1
	 */
	private List<ContainerItem> parcelsOrPallet(int parcelMaxLoadWeight, long parcelCost) {
		Container parcel = parcel(parcelMaxLoadWeight);
		Container pallet = Container.newBuilder()
				.withId("pallet")
				.withSize(2, 1, 1)
				.withMaxLoadWeight(100)
				.build();
		return ContainerItem.newListBuilder()
				.withContainer(parcel, 2, parcelRates(parcel, parcelCost))
				.withContainer(pallet, 1, cost(100))
				.build();
	}

	private Container parcel(int maxLoadWeight) {
		return Container.newBuilder()
				.withId("parcel")
				.withSize(2, 1, 1)
				.withMaxLoadWeight(maxLoadWeight)
				.build();
	}

	/**
	 * @return a rate card which has a cost for loads below weight 10 only
	 */
	private ContainerCostCalculator parcelRates(Container parcel, long cost) {
		return BucketContainerCostCalculator.newBuilder()
				.withVolume(parcel.getMaxLoadVolume())
				.withId("parcel")
				.withBucket(0, 10, cost)
				.build();
	}

	private BoxItem boxes(int weight, int count) {
		return new BoxItem(Box.newBuilder()
				.withSize(1, 1, 1)
				.withWeight(weight)
				.build(), count);
	}

	@Test
	void controlledContainerBuilderCanAttachCost() {
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			PackagerResult result = packager.newResultBuilder()
					.withContainerItem(builder -> builder
							.withContainerItem(container("controlled"), 1)
							.withCostCalculator(cost(10)))
					.withBoxItems(boxItem())
					.build();
			// <figure>
			//   z                 z                 y                 z
			//                     1 +-------+       1 +-------+       1 +-------+
			//   | /-------|   y     |       |         |       |         |       |
			//   |/       /|         |   A   |         |   A   |         |   A   |
			// 1 |-------| | /       |       |         |       |         |       |
			//   |       | |/      0 +-------+       0 +-------+       0 +-------+
			//   |   A   | | 1       0       1   x     0       1   x     0       1   y
			//   |       |/
			// 0 |-------|-- x
			//   0       1
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess();
			assertThat(result.getContainers()).singleElement()
					.extracting(Container::getId).isEqualTo("controlled");
		} finally {
			packager.close();
		}
	}

	private List<ContainerItem> costedContainers() {
		return ContainerItem.newListBuilder()
				.withContainer(container("expensive", 10), 1, cost(300, 1_000))
				.withContainer(container("cheap", 20), 1, cost(100, 8_000))
				.withContainer(container("medium", 15), 1, cost(200, 3_375))
				.build();
	}

	private static long estimateMinimumCost(ContainerItemsCostCalculator calculator,
			PackagerSession session, int maxCount) {
		if(session.getRemainingBoxItemGroups() != null) {
			return calculator.getGroupMinimumCost(session.getContainerInventory(),
					session.getRemainingBoxItemGroups(), maxCount);
		}
		return calculator.getMinimumCost(session.getContainerInventory(),
				session.getRemainingBoxItems(), maxCount);
	}

	private List<ContainerItem> planContainers() {
		Container large = Container.newBuilder()
				.withId("large")
				.withSize(2, 1, 1)
				.withMaxLoadWeight(2)
				.build();
		Container small = Container.newBuilder()
				.withId("small")
				.withSize(1, 1, 1)
				.withMaxLoadWeight(1)
				.build();
		return ContainerItem.newListBuilder()
				.withContainer(large, 1, cost(100, 2))
				.withContainer(small, 2, cost(40, 1))
				.build();
	}

	private BoxItem twoBoxes() {
		return new BoxItem(Box.newBuilder()
				.withSize(1, 1, 1)
				.withWeight(1)
				.build(), 2);
	}

	private FixedContainerCostCalculator cost(long cost) {
		return cost(cost, 1_000);
	}

	private FixedContainerCostCalculator cost(long cost, long volume) {
		return new FixedContainerCostCalculator(cost, volume, null, 0);
	}

	private Container container(String id) {
		return container(id, 10);
	}

	private Container container(String id, int size) {
		return Container.newBuilder()
				.withId(id)
				.withSize(size, size, size)
				.withMaxLoadWeight(100)
				.build();
	}

	private BoxItem boxItem() {
		return new BoxItem(Box.newBuilder()
				.withSize(1, 1, 1)
				.withWeight(1)
				.build(), 1);
	}

}
