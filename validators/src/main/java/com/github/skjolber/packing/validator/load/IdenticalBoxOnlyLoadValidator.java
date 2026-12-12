package com.github.skjolber.packing.validator.load;

import java.util.List;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.api.PlacementLoad;
import com.github.skjolber.packing.validator.SupportGraph;
import com.github.skjolber.packing.api.validator.ValidatorResultReason;
import com.github.skjolber.packing.api.validator.placement.LoadValidator;
import com.github.skjolber.packing.validator.load.reasons.NonIdenticalLoadBoxReason;

/**
 * Validates that no box of another type touches the top of a placement that has the identical-box-only
 * constraint set by {@link BoxStackValue#isLoadIdenticalBoxOnly()}.
 *
 * <p>Only placements for which {@link BoxStackValue#isLoadIdenticalBoxOnly()} returns
 * {@code true} are checked, and only the boxes resting directly on them (touching their top): boxes
 * higher up are not restricted by the constraint. Boxes are identical when they are the same
 * {@link Box} object, as the packagers compare them: the boxes of two {@link BoxItem}s of one box (for
 * example of two box item groups) are identical.
 *
 * @see BoxStackValue#isLoadIdenticalBoxOnly()
 * @see SupportGraph
 */
public class IdenticalBoxOnlyLoadValidator implements LoadValidator {

	/**
	 * {@inheritDoc}
	 *
	 * <p>Iterates all placements that require identical boxes, and adds a {@link NonIdenticalLoadBoxReason}
	 * for every box resting directly on such a placement whose {@link Box} does not match.
	 *
	 * @return {@code true} if no identical-box constraints are violated; {@code false} otherwise
	 */
	@Override
	public boolean isValid(List<Placement> list, List<ValidatorResultReason> reasons) {
		boolean valid = true;

		SupportGraph graph = new SupportGraph(list);
		for(Placement placement : list) {
			BoxStackValue stackValue = placement.getStackValue();

			if(!stackValue.isLoadIdenticalBoxOnly()) {
				continue;
			}

			Box requiredBox = placement.getBox();
			for(PlacementLoad load : graph.getSupportees(placement)) {
				Placement supportee = load.getPlacement();
				if(supportee.getBox() != requiredBox) {
					reasons.add(new NonIdenticalLoadBoxReason(placement, supportee, placement.getBoxItem(), supportee.getBoxItem()));
					valid = false;
				}
			}
		}

		return valid;
	}
}
