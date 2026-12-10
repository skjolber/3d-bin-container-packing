package com.github.skjolber.packing.api.cost;

/**
 * Calculates the cost of using one fixed-size container for a given load
 * weight. Cost and weight units are application-defined, but must be used
 * consistently by the caller.
 */
public interface ContainerCostCalculator {

	/**
	 * @param weight load weight
	 * @return cost per unit of container load volume
	 */
	double getCostPerVolume(long weight);

	/**
	 * @param weight load weight
	 * @return cost per unit of load weight
	 */
	double getCostPerWeight(long weight);

	/**
	 * @param weight load weight
	 * @return total cost for the container
	 * @throws IllegalArgumentException if the calculator has no cost for the weight: a negative weight, or a weight above
	 *                                  {@link #getMaximumWeight()} (for example above the last weight of a rate card)
	 */
	long calculateCost(long weight);

	/**
	 * The largest load weight which has a cost: {@link #calculateCost(long)} returns a cost for every weight from zero to this,
	 * inclusive. The cost-aware container packing strategies do not use a container for a heavier load, as if the container could not
	 * hold it.
	 *
	 * @return the largest load weight which has a cost, or {@link Long#MAX_VALUE} if every weight has a cost
	 */
	long getMaximumWeight();

	/**
	 * A lower bound on {@link #calculateCost(long)} for any supported load weight.
	 * Branch-and-bound container packing strategies rely on this value being no greater
	 * than the actual cost.
	 */
	long getMinimumCost();

	long getMaximumCost();

	long getFixedCost();

	String getId();
}
