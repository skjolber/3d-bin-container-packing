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
	 * @throws IllegalArgumentException if the calculator has no cost for the weight (for example above the last weight of a rate card),
	 *                                  see {@link #hasCost(long)}
	 */
	long calculateCost(long weight);

	/**
	 * Whether the calculator has a cost for a load of the given weight. The cost-aware container packing strategies do not use a container
	 * for a load which it has no cost for, as if the container could not hold it.
	 * <br>
	 * <br>
	 * By default, whether {@link #calculateCost(long)} returns a cost instead of throwing an {@link IllegalArgumentException}; override it
	 * to tell without the exception.
	 *
	 * @param weight load weight
	 * @return true if {@link #calculateCost(long)} has a cost for the weight
	 */
	default boolean hasCost(long weight) {
		try {
			calculateCost(weight);
			return true;
		} catch (IllegalArgumentException e) {
			return false;
		}
	}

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
