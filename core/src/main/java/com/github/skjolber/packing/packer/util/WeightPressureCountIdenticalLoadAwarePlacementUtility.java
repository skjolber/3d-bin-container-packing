package com.github.skjolber.packing.packer.util;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.api.PlacementLoad;
import com.github.skjolber.packing.api.Stack;

/**
 * Utility for {@code WeightPressureCountIdenticalLoadAwarePlacementControls}:
 * validates weight, max-load pressure, max-load box-count, and the
 * identical-only stacking restriction: a placement in an identical-only rotation carries
 * only boxes of its own {@link Box}, through the whole stack above it.
 */
public class WeightPressureCountIdenticalLoadAwarePlacementUtility extends WeightPressureCountLoadAwarePlacementUtility {

	/** The box of all boxes resting on the current candidate (placed under boxes already there), or null if none. */
	protected Box carriedBox;
	/** Whether the boxes resting on the current candidate are not all the same box. */
	protected boolean carriedMixed;

	public WeightPressureCountIdenticalLoadAwarePlacementUtility(Stack stack) {
		super(stack);
	}

	/**
	 * Add the boxes of {@code placement} and everything resting on it to {@link #carriedBox}.
	 *
	 * @return false if they are not all the same box
	 */
	private boolean collectCarriedBoxes(Placement placement) {
		Box box = placement.getBox();
		if(carriedBox == null) {
			carriedBox = box;
		} else if(carriedBox != box) {
			return false;
		}
		for (PlacementLoad load : placement.getSupportees()) {
			if(!collectCarriedBoxes(load.getPlacement())) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Whether a placement which is not identical-only itself rests on an identical-only placement through boxes of its
	 * own box: then what rests on it rests on that placement too, so it may only carry its own box. The boxes on an
	 * identical-only placement are of its box all the way up, so only the boxes of the placement's own box are followed
	 * down. Only a box which is identical-only in some rotations and not in others can be in a rotation without the limit
	 * on one with it, so callers check {@link Box#isLoadIdenticalBoxOnly()} first.
	 *
	 * @param placement a placement which is not identical-only, of a box which is identical-only in another rotation
	 * @return true if the boxes resting on the placement must be of its box
	 */
	protected static boolean isOnIdenticalBoxOnly(Placement placement) {
		return isOnIdenticalBoxOnly(placement, placement.getBox(), Collections.newSetFromMap(new IdentityHashMap<>()));
	}

	private static boolean isOnIdenticalBoxOnly(Placement placement, Box box, Set<Placement> visited) {
		for (PlacementLoad load : placement.getSupporters()) {
			Placement supporter = load.getPlacement();
			if(supporter.getBox() != box || !visited.add(supporter)) {
				continue;
			}
			if(supporter.getStackValue().isLoadIdenticalBoxOnly() || isOnIdenticalBoxOnly(supporter, box, visited)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public double calculateSupporteeLoad(BoxStackValue sv, int minX, int minY, int minZ, int maxX, int maxY) {
		double weight = 0.0;
		int z = minZ + sv.getDz();
		resetReliefWeights();
		supporteeHeight = 0;
		Map<Placement, Integer> heights = null;
		carriedBox = null;
		carriedMixed = false;

		for (int k = 0; k < pointSupportees.size(); k++) {
			Placement candidate = pointSupportees.get(k);
			if (candidate.getAbsoluteZ() != z) {
				continue;
			}
			if (!candidate.intersects2D(minX, maxX, minY, maxY)) {
				continue;
			}

			long area = candidate.overlapArea2D(minX, maxX, minY, maxY);
			double effectiveWeight = addSupporteeShare(candidate, area);

			if (sv.isMaxLoadPressure()) {
				if (Box.calculatePressure(area, effectiveWeight) > sv.getMaxLoadPressure()) {
					return -1.0;
				}
			}
			if (sv.isMaxLoadBoxCount()) {
				if (!isWithinSupporteeBoxCount(candidate, sv.getMaxLoadBoxCount())) {
					return -1.0;
				}
			}
			if (sv.isLoadIdenticalBoxOnly()) {
				if (candidate.getBox() != sv.getBox()) {
					return -1.0;
				}
			}

			// placed under boxes which are already there: the boxes below carry them too
			if(heights == null) {
				heights = new IdentityHashMap<>();
			}
			supporteeHeight = Math.max(supporteeHeight, getStackHeight(candidate, heights));
			if(!collectCarriedBoxes(candidate)) {
				carriedMixed = true;
			}
			weight += effectiveWeight;
		}

		if (sv.isLoadIdenticalBoxOnly() && (carriedMixed || (carriedBox != null && carriedBox != sv.getBox()))) {
			// the boxes resting on those boxes rest on the new box too
			return -1.0;
		}
		if (sv.isMaxLoadWeight() && weight > sv.getMaxLoadWeight()) {
			return -1.0;
		}
		return weight + sv.getBox().getWeight();
	}

	@Override
	public boolean populateSupporters(BoxStackValue sv, int minX, int minY, int minZ, int maxX, int maxY) {
		Box box = sv.getBox();
		placementSupporters.clear();
		int z = minZ - 1;
		for (int k = 0; k < pointSupporters.size(); k++) {
			Placement candidate = pointSupporters.get(k);
			if (candidate.getAbsoluteEndZ() != z) {
				continue;
			}
			if (!candidate.intersects2D(minX, maxX, minY, maxY)) {
				continue;
			}
			BoxStackValue candidateStackValue = candidate.getStackValue();
			// a box without the limit in any rotation is not on a placement with it
			if (candidateStackValue.isLoadIdenticalBoxOnly() || (candidateStackValue.getBox().isLoadIdenticalBoxOnly() && isOnIdenticalBoxOnly(candidate))) {
				Box candidateBox = candidateStackValue.getBox();
				// the boxes resting on the new box rest on the candidate too
				if (candidateBox != box || carriedMixed || (carriedBox != null && carriedBox != candidateBox)) {
					return false;
				}
			}
			if (!isWithinMaxLoadBoxCount(candidate, 1 + supporteeHeight)) {
				return false;
			}
			placementSupporters.add(candidate);
		}
		return true;
	}
}
