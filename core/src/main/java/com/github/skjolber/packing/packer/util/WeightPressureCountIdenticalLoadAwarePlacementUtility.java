package com.github.skjolber.packing.packer.util;

import java.util.IdentityHashMap;
import java.util.Map;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.api.Stack;

/**
 * Utility for {@code WeightPressureCountIdenticalLoadAwarePlacementControls}:
 * validates weight, max-load pressure, max-load box-count, and the
 * identical-only stacking restriction: no box of another {@link Box} touches the top of a
 * placement in an identical-only rotation. Boxes higher up are not restricted by it.
 */
public class WeightPressureCountIdenticalLoadAwarePlacementUtility extends WeightPressureCountLoadAwarePlacementUtility {

	public WeightPressureCountIdenticalLoadAwarePlacementUtility(Stack stack) {
		super(stack);
	}

	@Override
	public double calculateSupporteeLoad(BoxStackValue sv, int minX, int minY, int minZ, int maxX, int maxY) {
		double weight = 0.0;
		int z = minZ + sv.getDz();
		resetReliefWeights();
		supporteeHeight = 0;
		Map<Placement, Integer> heights = null;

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
			// the candidate would touch the top of the new box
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
			weight += effectiveWeight;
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
			// the new box would touch the top of the candidate (the boxes resting on the new box do not)
			if (candidate.getStackValue().isLoadIdenticalBoxOnly() && candidate.getBox() != box) {
				return false;
			}
			if (!isWithinMaxLoadBoxCount(candidate, 1 + supporteeHeight)) {
				return false;
			}
			placementSupporters.add(candidate);
		}
		return true;
	}
}
