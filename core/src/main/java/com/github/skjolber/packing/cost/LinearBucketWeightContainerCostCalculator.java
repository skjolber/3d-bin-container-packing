package com.github.skjolber.packing.cost;

import com.github.skjolber.packing.api.cost.ContainerCostCalculator;

public class LinearBucketWeightContainerCostCalculator implements ContainerCostCalculator {

	public static Builder newBuilder() {
		return new Builder();
	}

	/**
	 * Builds a calculator with a minimum cost up to a minimum weight, then a cost for every started weight step. Without a maximum weight,
	 * every load weight has a cost.
	 */
	public static class Builder {

		private long minimumCost;
		private long minimumWeight;
		private long maximumWeight = Long.MAX_VALUE;
		private long stepCost;
		private long stepWeight = -1L;
		private long volume = -1L;
		private String id;
		private long fixedCost;

		public Builder withMinimumCost(long minimumCost) {
			this.minimumCost = minimumCost;
			return this;
		}

		public Builder withMinimumWeight(long minimumWeight) {
			this.minimumWeight = minimumWeight;
			return this;
		}

		/**
		 * @param maximumWeight the largest load weight which has a cost (inclusive); {@link Long#MAX_VALUE} if not set
		 * @return this builder
		 */
		public Builder withMaximumWeight(long maximumWeight) {
			this.maximumWeight = maximumWeight;
			return this;
		}

		public Builder withStepCost(long stepCost) {
			this.stepCost = stepCost;
			return this;
		}

		public Builder withStepWeight(long stepWeight) {
			this.stepWeight = stepWeight;
			return this;
		}

		public Builder withVolume(long volume) {
			this.volume = volume;
			return this;
		}

		public Builder withId(String id) {
			this.id = id;
			return this;
		}

		public Builder withFixedCost(long fixedCost) {
			this.fixedCost = fixedCost;
			return this;
		}

		public LinearBucketWeightContainerCostCalculator build() {
			if(volume <= 0) {
				throw new IllegalStateException("Expected positive volume");
			}
			if(stepWeight <= 0) {
				throw new IllegalStateException("Expected positive step weight");
			}
			return new LinearBucketWeightContainerCostCalculator(minimumCost, minimumWeight, maximumWeight, stepCost, stepWeight, volume, id, fixedCost);
		}
	}

	protected final long minimumWeight;
	protected final long maximumWeight;
	protected final long minimumCost;
	protected final long cost;
	protected final long weight;
	protected final long volume;
	protected final String id;
	protected final long fixedCost;

	public LinearBucketWeightContainerCostCalculator(long minimumCost, long minimumWeight, long maximumWeight,
			long cost, long weight, long volume, String id, long fixedCost) {
		if(minimumCost < 0 || cost < 0 || fixedCost < 0) {
			throw new IllegalArgumentException("Costs must be non-negative");
		}
		if(minimumWeight < 0 || maximumWeight < minimumWeight) {
			throw new IllegalArgumentException("Invalid weight range");
		}
		if(weight <= 0) {
			throw new IllegalArgumentException("Weight step must be positive");
		}
		if(volume <= 0) {
			throw new IllegalArgumentException("Volume must be positive");
		}
		this.minimumCost = minimumCost;
		this.minimumWeight = minimumWeight;
		this.maximumWeight = maximumWeight;
		this.cost = cost;
		this.weight = weight;
		this.volume = volume;
		this.id = id;
		this.fixedCost = fixedCost;
	}

	@Override
	public long calculateCost(long weight) {
		if(weight < 0 || weight > maximumWeight) {
			throw new IllegalArgumentException("Weight " + weight + " is outside supported range 0-" + maximumWeight + " for calculator id=" + id);
		}
		if(weight <= minimumWeight) {
			return Math.addExact(minimumCost, fixedCost);
		}

		long extraWeight = weight - minimumWeight;
		long count = extraWeight / this.weight;
		if(extraWeight % this.weight != 0) {
			count++;
		}

		return Math.addExact(Math.addExact(minimumCost, Math.multiplyExact(cost, count)), fixedCost);
	}

	@Override
	public double getCostPerVolume(long weight) {
		return calculateCost(weight) / (double)volume;
	}

	@Override
	public double getCostPerWeight(long weight) {
		long calculatedCost = calculateCost(weight);
		if(weight == 0) {
			return calculatedCost == 0 ? 0.0d : Double.POSITIVE_INFINITY;
		}
		return calculatedCost / (double)weight;
	}

	@Override
	public String getId() {
		return id;
	}

	/**
	 * @return the weight up to which (inclusive) the minimum cost applies
	 */
	public long getMinimumWeight() {
		return minimumWeight;
	}

	/**
	 * @return the largest weight which has a cost
	 */
	@Override
	public long getMaximumWeight() {
		return maximumWeight;
	}

	/**
	 * @return the cost of every started weight step above the minimum weight
	 */
	public long getStepCost() {
		return cost;
	}

	/**
	 * @return the weight of a step
	 */
	public long getStepWeight() {
		return weight;
	}

	/**
	 * @return the volume which the cost per volume is calculated for
	 */
	public long getVolume() {
		return volume;
	}

	@Override
	public long getFixedCost() {
		return fixedCost;
	}

	/**
	 * @return the cost at the maximum weight
	 * @throws ArithmeticException if the cost at the maximum weight does not fit in a long, as for most step costs without a maximum
	 *                             weight (which is then {@link Long#MAX_VALUE})
	 */
	@Override
	public long getMaximumCost() {
		return calculateCost(maximumWeight);
	}

	@Override
	public long getMinimumCost() {
		return Math.addExact(minimumCost, fixedCost);
	}
}
