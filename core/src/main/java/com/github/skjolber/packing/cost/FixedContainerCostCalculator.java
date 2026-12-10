package com.github.skjolber.packing.cost;

import com.github.skjolber.packing.api.cost.ContainerCostCalculator;

public class FixedContainerCostCalculator implements ContainerCostCalculator {

	protected final long cost;
	protected final long volume;
	protected final long fixedCost;
	protected final long totalCost;
	protected final String id;
	protected final long maximumWeight;

	/**
	 * A calculator with a cost for every load weight.
	 */
	public FixedContainerCostCalculator(long cost, long volume, String id, long fixedCost) {
		this(cost, volume, id, fixedCost, Long.MAX_VALUE);
	}

	/**
	 * @param maximumWeight the largest load weight which has a cost (inclusive): a container is not used for a heavier load
	 */
	public FixedContainerCostCalculator(long cost, long volume, String id, long fixedCost, long maximumWeight) {
		if(cost < 0) {
			throw new IllegalArgumentException("Cost must be non-negative");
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
		this.cost = cost;
		this.maximumWeight = maximumWeight;
		this.volume = volume;
		this.id = id;
		this.fixedCost = fixedCost;
		this.totalCost = Math.addExact(cost, fixedCost);
	}

	@Override
	public long calculateCost(long weight) {
		if(weight < 0 || weight > maximumWeight) {
			throw new IllegalArgumentException("Weight " + weight + " is outside supported range 0-" + maximumWeight + " for calculator id=" + id);
		}
		return totalCost;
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

	@Override
	public long getFixedCost() {
		return fixedCost;
	}

	@Override
	public long getMaximumCost() {
		return totalCost;
	}

	@Override
	public long getMinimumCost() {
		return totalCost;
	}

	/**
	 * @return the largest load weight which has a cost, {@link Long#MAX_VALUE} unless given
	 */
	@Override
	public long getMaximumWeight() {
		return maximumWeight;
	}

	/**
	 * @return the volume which the cost per volume is calculated for
	 */
	public long getVolume() {
		return volume;
	}
}
