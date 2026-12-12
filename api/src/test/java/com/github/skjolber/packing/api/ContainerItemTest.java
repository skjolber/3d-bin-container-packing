package com.github.skjolber.packing.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.cost.ContainerCostCalculator;

class ContainerItemTest {

	@Test
	void countCanBeResetLikeBoxItem() {
		Container container = Container.newBuilder().withSize(1, 1, 1).withMaxLoadWeight(1).build();
		ContainerItem item = new ContainerItem(container, 3);

		item.decrement();
		item.reset();
		assertEquals(3, item.getCount());

		item.setCount(2);
		item.reset();
		assertEquals(3, item.getCount());

		item.setCount(2);
		item.mark();
		item.decrement();
		item.reset();
		assertEquals(2, item.getCount());

		item.setResetCount(4);
		item.decrementResetCount();
		ContainerItem copy = new ContainerItem(item);
		copy.reset();
		assertEquals(3, copy.getCount());
		assertEquals(2, item.getCount());
	}

	@Test
	void acceptsCalculatorWithoutMaximumWeight() {
		// a calculator written before getMaximumWeight(), which has a cost for every load
		ContainerCostCalculator calculator = new ContainerCostCalculator() {

			@Override
			public double getCostPerVolume(long weight) {
				return 0.5;
			}

			@Override
			public double getCostPerWeight(long weight) {
				return 1;
			}

			@Override
			public long calculateCost(long weight) {
				return 100 + weight;
			}

			@Override
			public long getMinimumCost() {
				return 100;
			}

			@Override
			public long getMaximumCost() {
				return Long.MAX_VALUE;
			}

			@Override
			public long getFixedCost() {
				return 100;
			}

			@Override
			public String getId() {
				return "custom";
			}
		};
		assertEquals(Long.MAX_VALUE, calculator.getMaximumWeight());

		Container container = Container.newBuilder().withSize(10, 10, 10).withMaxLoadWeight(Integer.MAX_VALUE).build();
		assertSame(calculator, new ContainerItem(container, 1, calculator).getCostCalculator());
		assertSame(calculator, ContainerItem.newListBuilder().withContainer(container, 1, calculator).build().get(0).getCostCalculator());
	}
}
