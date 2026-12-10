package com.github.skjolber.packing.cost;

import java.util.ArrayList;
import java.util.List;

public class BucketContainerCostCalculator extends AbstractBucketWeightContainerCostCalculator {

	public static Builder newBuilder() {
		return new Builder();
	}

	public static class Builder {

		private final List<Bucket> buckets = new ArrayList<>();
		private long volume = -1L;
		private String id;
		private long fixedCost;
		private long maximumWeight = Long.MAX_VALUE;

		public Builder withBucket(long minWeight, long maxWeightExclusive, long cost) {
			buckets.add(new Bucket(minWeight, maxWeightExclusive, cost));
			return this;
		}

		public Builder withFixedCost(long fixedCost) {
			this.fixedCost = fixedCost;
			return this;
		}

		public Builder withId(String id) {
			this.id = id;
			return this;
		}

		public Builder withVolume(long volume) {
			this.volume = volume;
			return this;
		}

		/**
		 * @param maximumWeight the largest load weight which has a cost (inclusive); without it, one less than the end of the last bucket
		 * @return this builder
		 */
		public Builder withMaximumWeight(long maximumWeight) {
			this.maximumWeight = maximumWeight;
			return this;
		}

		public BucketContainerCostCalculator build() {
			if(volume <= 0) {
				throw new IllegalStateException("Expected positive volume");
			}
			if(buckets.isEmpty()) {
				throw new IllegalStateException("Expected one or more buckets");
			}
			return new BucketContainerCostCalculator(buckets, volume, id, fixedCost, maximumWeight);
		}
	}

	public BucketContainerCostCalculator(List<Bucket> buckets, long volume, String id, long fixedCost) {
		super(buckets, volume, id, fixedCost);
	}

	/**
	 * @param maximumWeight the largest load weight which has a cost (inclusive), at most the end of the last bucket less one
	 */
	public BucketContainerCostCalculator(List<Bucket> buckets, long volume, String id, long fixedCost, long maximumWeight) {
		super(buckets, volume, id, fixedCost, maximumWeight);
	}
}
