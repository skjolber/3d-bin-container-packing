package com.github.skjolber.packing.cost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.cost.ContainerCostCalculator;

class ContainerCostCalculatorTest {

	@Test
	void calculatesBucketCostAndRatiosWithoutIntegerTruncation() {
		BucketContainerCostCalculator calculator = BucketContainerCostCalculator.newBuilder()
				.withVolume(1_000)
				.withFixedCost(250)
				.withBucket(0, 1_000, 10_000)
				.withBucket(1_000, 2_000, 12_500)
				.build();

		assertEquals(10_250L, calculator.calculateCost(500));
		assertEquals(10.25d, calculator.getCostPerVolume(500));
		assertEquals(20.5d, calculator.getCostPerWeight(500));
		assertEquals(10_250L, calculator.getMinimumCost());
		assertEquals(12_750L, calculator.getMaximumCost());
		assertThrows(IllegalArgumentException.class, () -> calculator.calculateCost(2_000));
	}

	@Test
	void calculatesLinearBucketCost() {
		LinearBucketWeightContainerCostCalculator calculator = new LinearBucketWeightContainerCostCalculator(
				10_000, 0, 5_000, 500, 100, 2_500, "linear", 200);

		assertEquals(10_200L, calculator.calculateCost(0));
		assertEquals(10_700L, calculator.calculateCost(1));
		assertEquals(10_700L, calculator.calculateCost(100));
		assertEquals(11_200L, calculator.calculateCost(101));
		assertEquals(35_200L, calculator.calculateCost(5_000));
	}

	@Test
	void describesItself() {
		BucketContainerCostCalculator bucket = BucketContainerCostCalculator.newBuilder()
				.withVolume(1_000)
				.withFixedCost(250)
				.withBucket(0, 1_000, 10_000)
				.withBucket(1_000, 2_000, 12_500)
				.build();

		assertEquals(1_000L, bucket.getVolume());
		assertEquals(2, bucket.getBuckets().size());
		assertEquals(1_000L, bucket.getBuckets().get(1).getMinWeight());
		assertEquals(2_000L, bucket.getBuckets().get(1).getMaxWeight());
		assertEquals(12_500L, bucket.getBuckets().get(1).getCost());
		assertThrows(UnsupportedOperationException.class, () -> bucket.getBuckets().clear());

		LinearBucketWeightContainerCostCalculator linear = new LinearBucketWeightContainerCostCalculator(
				10_000, 0, 5_000, 500, 100, 2_500, "linear", 200);

		assertEquals(10_200L, linear.getMinimumCost());
		assertEquals(200L, linear.getFixedCost());
		assertEquals(0L, linear.getMinimumWeight());
		assertEquals(5_000L, linear.getMaximumWeight());
		assertEquals(500L, linear.getStepCost());
		assertEquals(100L, linear.getStepWeight());
		assertEquals(2_500L, linear.getVolume());

		assertEquals(3_000L, new FixedContainerCostCalculator(100, 3_000, "fixed", 0).getVolume());
	}

	@Test
	void appliesVolumetricWeightFloor() {
		ContainerCostCalculator calculator = VolumeWeightBucketContainerCostCalculator.newBuilder()
				.withVolume(10_000)
				.withWeightToVolumeRatio(5.0d)
				.withBucket(0, 1_000, 15_000)
				.withBucket(1_000, 1_500, 10_000)
				.withBucket(1_500, 2_000, 11_000)
				.withBucket(2_000, 3_000, 12_000)
				.withBucket(3_000, 4_000, 13_000)
				.withBucket(4_000, 5_000, 14_000)
				.build();

		assertEquals(12_000L, calculator.getMinimumCost());
		assertEquals(14_000L, calculator.getMaximumCost());
		assertEquals(12_000L, calculator.calculateCost(1_250));
		assertEquals(12_000L, calculator.calculateCost(2_500));
		assertEquals(13_000L, calculator.calculateCost(3_500));
	}

	@Test
	void hasNoCostBeyondTheRateCard() {
		ContainerCostCalculator bucket = BucketContainerCostCalculator.newBuilder()
				.withVolume(1_000)
				.withBucket(0, 1_000, 10_000)
				.withBucket(1_000, 2_000, 12_500)
				.build();
		// the end of the last bucket is exclusive
		assertEquals(1_999L, bucket.getMaximumWeight());
		assertEquals(12_500L, bucket.calculateCost(bucket.getMaximumWeight()));
		assertThrows(IllegalArgumentException.class, () -> bucket.calculateCost(bucket.getMaximumWeight() + 1));

		ContainerCostCalculator linear = new LinearBucketWeightContainerCostCalculator(100, 10, 50, 5, 10, 1_000, null, 0);
		assertEquals(50L, linear.getMaximumWeight());
		assertEquals(120L, linear.calculateCost(linear.getMaximumWeight()));
		assertThrows(IllegalArgumentException.class, () -> linear.calculateCost(linear.getMaximumWeight() + 1));

		ContainerCostCalculator fixed = new FixedContainerCostCalculator(100, 1_000, null, 0);
		assertEquals(Long.MAX_VALUE, fixed.getMaximumWeight());
		assertEquals(100L, fixed.calculateCost(fixed.getMaximumWeight()));
	}

	@Test
	void hasNoCostBeyondTheMaximumWeightGiven() {
		ContainerCostCalculator fixed = new FixedContainerCostCalculator(100, 1_000, "fixed", 0, 500);
		assertEquals(500L, fixed.getMaximumWeight());
		assertEquals(100L, fixed.calculateCost(500));
		assertThrows(IllegalArgumentException.class, () -> fixed.calculateCost(501));

		// below the end of the last bucket: the cost of a bucket beyond it cannot be reached
		ContainerCostCalculator bucket = BucketContainerCostCalculator.newBuilder()
				.withVolume(1_000)
				.withBucket(0, 1_000, 10_000)
				.withBucket(1_000, 2_000, 12_500)
				.withMaximumWeight(999)
				.build();
		assertEquals(999L, bucket.getMaximumWeight());
		assertEquals(10_000L, bucket.calculateCost(999));
		assertThrows(IllegalArgumentException.class, () -> bucket.calculateCost(1_000));
		assertEquals(10_000L, bucket.getMaximumCost());

		// beyond the end of the last bucket: the buckets decide
		ContainerCostCalculator wide = BucketContainerCostCalculator.newBuilder()
				.withVolume(1_000)
				.withBucket(0, 1_000, 10_000)
				.withMaximumWeight(5_000)
				.build();
		assertEquals(999L, wide.getMaximumWeight());

		ContainerCostCalculator volumeWeight = VolumeWeightBucketContainerCostCalculator.newBuilder()
				.withVolume(10_000)
				.withWeightToVolumeRatio(5.0d)
				.withBucket(0, 1_000, 15_000)
				.withBucket(1_000, 3_000, 12_000)
				.withBucket(3_000, 5_000, 14_000)
				.withMaximumWeight(3_500)
				.build();
		assertEquals(3_500L, volumeWeight.getMaximumWeight());
		assertEquals(14_000L, volumeWeight.calculateCost(3_500));
		assertThrows(IllegalArgumentException.class, () -> volumeWeight.calculateCost(3_501));

		// the volumetric weight beyond the last bucket: every load is priced as the last bucket, up to its end
		ContainerCostCalculator volumetric = VolumeWeightBucketContainerCostCalculator.newBuilder()
				.withVolume(10_000)
				.withWeightToVolumeRatio(1.0d)
				.withBucket(0, 1_000, 15_000)
				.build();
		assertEquals(999L, volumetric.getMaximumWeight());
		assertEquals(15_000L, volumetric.calculateCost(10));

		LinearBucketWeightContainerCostCalculator unlimited = LinearBucketWeightContainerCostCalculator.newBuilder()
				.withMinimumCost(100)
				.withMinimumWeight(10)
				.withStepCost(5)
				.withStepWeight(10)
				.withVolume(1_000)
				.build();
		assertEquals(Long.MAX_VALUE, unlimited.getMaximumWeight());
		assertEquals(120L, unlimited.calculateCost(50));
		assertEquals(unlimited.calculateCost(Long.MAX_VALUE), unlimited.getMaximumCost());

		// a cost at the maximum weight beyond a long
		LinearBucketWeightContainerCostCalculator overflowing = LinearBucketWeightContainerCostCalculator.newBuilder()
				.withStepCost(1_000)
				.withStepWeight(1)
				.withVolume(1_000)
				.build();
		assertThrows(ArithmeticException.class, () -> overflowing.getMaximumCost());

		LinearBucketWeightContainerCostCalculator limited = LinearBucketWeightContainerCostCalculator.newBuilder()
				.withMinimumCost(100)
				.withMinimumWeight(10)
				.withMaximumWeight(50)
				.withStepCost(5)
				.withStepWeight(10)
				.withVolume(1_000)
				.build();
		assertEquals(50L, limited.getMaximumWeight());
		assertEquals(120L, limited.getMaximumCost());
		assertThrows(IllegalArgumentException.class, () -> limited.calculateCost(51));
	}

	@Test
	void containerItemRefusesCalculatorWithoutCostForEveryLoad() {
		// a parcel rate card up to weight 10, for a parcel which can carry 20
		ContainerCostCalculator rateCard = BucketContainerCostCalculator.newBuilder()
				.withId("parcel")
				.withVolume(1_000)
				.withBucket(0, 11, 50)
				.build();
		Container heavy = Container.newBuilder().withId("parcel").withSize(10, 10, 10).withMaxLoadWeight(20).build();
		Container light = Container.newBuilder().withId("parcel").withSize(10, 10, 10).withMaxLoadWeight(10).build();

		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> new ContainerItem(heavy, 1, rateCard));
		assertEquals("Container parcel has a max load weight of 20, but its cost calculator parcel has costs only up to weight 10", e.getMessage());
		assertThrows(IllegalArgumentException.class, () -> ContainerItem.newListBuilder().withContainer(heavy, 1, rateCard));
		ContainerItem item = new ContainerItem(heavy, 1);
		assertThrows(IllegalArgumentException.class, () -> item.setCostCalculator(rateCard));

		// within the rate card
		ContainerItem lightItem = new ContainerItem(light, 1, rateCard);
		assertSame(rateCard, lightItem.getCostCalculator());
		assertSame(rateCard, new ContainerItem(lightItem).getCostCalculator());

		// a copy onto another container
		assertThrows(IllegalArgumentException.class, () -> new ContainerItem(lightItem, heavy));
		assertSame(rateCard, new ContainerItem(lightItem, light).getCostCalculator());

		// a maximum weight given to a fixed cost
		assertThrows(IllegalArgumentException.class, () -> new ContainerItem(heavy, 1, new FixedContainerCostCalculator(50, 1_000, null, 0, 10)));
		new ContainerItem(heavy, 1, new FixedContainerCostCalculator(50, 1_000, null, 0));
	}
}
