package com.github.skjolber.packing.cost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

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
}
