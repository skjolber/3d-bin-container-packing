package com.github.skjolber.packing.cost;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.github.skjolber.packing.api.cost.ContainerCostCalculator;

public abstract class AbstractBucketWeightContainerCostCalculator implements ContainerCostCalculator {

	public static class Bucket {

		private final long cost;
		private final long minWeight;
		private final long maxWeight;

		/**
		 * @param minWeight minimum load weight, inclusive
		 * @param maxWeight maximum load weight, exclusive
		 * @param cost variable cost for this bucket
		 */
		public Bucket(long minWeight, long maxWeight, long cost) {
			if(minWeight < 0) {
				throw new IllegalArgumentException("Minimum weight must be non-negative");
			}
			if(maxWeight <= minWeight) {
				throw new IllegalArgumentException("Maximum weight must be greater than minimum weight");
			}
			if(cost < 0) {
				throw new IllegalArgumentException("Cost must be non-negative");
			}
			this.minWeight = minWeight;
			this.maxWeight = maxWeight;
			this.cost = cost;
		}

		public boolean holds(long weight) {
			return minWeight <= weight && weight < maxWeight;
		}

		public long getCost() {
			return cost;
		}

		public long getMaxWeight() {
			return maxWeight;
		}

		public long getMinWeight() {
			return minWeight;
		}
	}

	protected final long minimumWeight;
	/** the end of the last bucket, exclusive */
	protected final long maximumWeight;
	/** the largest load weight which has a cost (inclusive): the lower of the maximum weight given and the end of the last bucket, less one */
	protected final long maximumLoadWeight;

	protected final long minimumCost;
	protected final long maximumCost;

	protected final long volume;
	protected final List<Bucket> buckets;
	protected final String id;
	protected final long fixedCost;

	protected AbstractBucketWeightContainerCostCalculator(List<Bucket> buckets, long volume, String id, long fixedCost) {
		this(buckets, volume, id, fixedCost, Long.MAX_VALUE);
	}

	/**
	 * @param maximumWeight the largest load weight which has a cost (inclusive), at most the end of the last bucket less one
	 */
	protected AbstractBucketWeightContainerCostCalculator(List<Bucket> buckets, long volume, String id, long fixedCost, long maximumWeight) {
		if(buckets == null || buckets.isEmpty()) {
			throw new IllegalArgumentException("Expected one or more buckets");
		}
		if(volume <= 0) {
			throw new IllegalArgumentException("Volume must be positive");
		}
		if(fixedCost < 0) {
			throw new IllegalArgumentException("Fixed cost must be non-negative");
		}
		if(maximumWeight < 0) {
			throw new IllegalArgumentException("Maximum weight must be non-negative");
		}

		List<Bucket> copy = new ArrayList<>(buckets);
		for(int i = 1; i < copy.size(); i++) {
			Bucket previous = copy.get(i - 1);
			Bucket current = copy.get(i);
			if(previous.maxWeight != current.minWeight) {
				throw new IllegalArgumentException("Expected contiguous, ascending buckets at index " + i);
			}
		}

		long maximumLoadWeight = Math.min(maximumWeight, copy.get(copy.size() - 1).maxWeight - 1);

		// the buckets which a load can reach: a load below the first bucket costs as the first bucket
		long minCost = Long.MAX_VALUE;
		long maxCost = Long.MIN_VALUE;
		for(int i = 0; i < copy.size(); i++) {
			Bucket bucket = copy.get(i);
			if(i > 0 && bucket.minWeight > maximumLoadWeight) {
				break;
			}
			minCost = Math.min(minCost, bucket.cost);
			maxCost = Math.max(maxCost, bucket.cost);
		}

		this.buckets = Collections.unmodifiableList(copy);
		this.minimumWeight = copy.get(0).minWeight;
		this.maximumWeight = copy.get(copy.size() - 1).maxWeight;
		this.maximumLoadWeight = maximumLoadWeight;
		this.minimumCost = Math.addExact(minCost, fixedCost);
		this.maximumCost = Math.addExact(maxCost, fixedCost);
		this.fixedCost = fixedCost;
		this.volume = volume;
		this.id = id;
	}

	public long getMinimumWeight() {
		return minimumWeight;
	}

	/**
	 * @return the largest load weight which has a cost: the maximum weight given, or one less than the end of the last bucket (which is
	 *         exclusive) if that is lower
	 */
	@Override
	public long getMaximumWeight() {
		return maximumLoadWeight;
	}

	/**
	 * @return the buckets, contiguous and in ascending order of weight (not modifiable)
	 */
	public List<Bucket> getBuckets() {
		return buckets;
	}

	/**
	 * @return the volume which the cost per volume is calculated for
	 */
	public long getVolume() {
		return volume;
	}

	@Override
	public long getMinimumCost() {
		return minimumCost;
	}

	@Override
	public long getMaximumCost() {
		return maximumCost;
	}

	@Override
	public double getCostPerVolume(long weight) {
		return calculateCost(weight) / (double)volume;
	}

	@Override
	public double getCostPerWeight(long weight) {
		long cost = calculateCost(weight);
		if(weight == 0) {
			return cost == 0 ? 0.0d : Double.POSITIVE_INFINITY;
		}
		return cost / (double)weight;
	}

	@Override
	public long getFixedCost() {
		return fixedCost;
	}

	@Override
	public long calculateCost(long weight) {
		if(weight < 0 || weight > maximumLoadWeight) {
			throw new IllegalArgumentException("Weight " + weight + " is outside supported range 0-" + maximumLoadWeight + " for calculator id=" + id);
		}
		if(weight < minimumWeight) {
			return Math.addExact(buckets.get(0).cost, fixedCost);
		}

		for(Bucket bucket : buckets) {
			if(bucket.holds(weight)) {
				return Math.addExact(bucket.cost, fixedCost);
			}
		}

		throw new IllegalStateException("No cost bucket matched weight " + weight + " for calculator id=" + id);
	}

	@Override
	public String getId() {
		return id;
	}
}
