package com.github.skjolber.packing.validator.load;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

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
 * Validates that only boxes of the same {@link Box} are stacked on top of each placement that
 * has the identical-box-only constraint set by
 * {@link BoxStackValue#isLoadIdenticalBoxOnly()}, through the whole stack above it.
 *
 * <p>Only placements for which {@link BoxStackValue#isLoadIdenticalBoxOnly()} returns
 * {@code true} are checked. Boxes are identical when they are the same {@link Box} object, as
 * the packagers compare them: the boxes of two {@link BoxItem}s of one box (for example of two
 * box item groups) are identical.
 *
 * <p>The check is applied recursively through the entire supportee subtree so that
 * violations at any level above the constrained placement are detected, also above a box of
 * the same box in a rotation without the constraint.
 *
 * @see BoxStackValue#isLoadIdenticalBoxOnly()
 * @see SupportGraph
 */
public class IdenticalBoxOnlyLoadValidator implements LoadValidator {

	/**
	 * {@inheritDoc}
	 *
	 * <p>Iterates all placements that require identical boxes, then walks the entire
	 * supportee subtree of each such placement. Adds a {@link NonIdenticalLoadBoxReason}
	 * for every supportee whose {@link Box} does not match.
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

			if(!checkSupporteesIdentical(graph, placement, placement, placement.getBox(), reasons, Collections.newSetFromMap(new IdentityHashMap<>()))) {
				valid = false;
			}
		}

		return valid;
	}

	/**
	 * Recursively checks that all supportees of {@code placement} are of the same
	 * {@link Box} as {@code requiredBox}. Adds a {@link NonIdenticalLoadBoxReason}
	 * for each violation found and returns {@code false} if any violation was detected.
	 *
	 * @param constrained the placement with the identical-box-only constraint, reported as the constrained placement
	 * @param placement the placement whose supportees are to be validated
	 * @param requiredBox the box that all supportees must match
	 * @param reasons the list to collect violation reasons into
	 * @param visited supportees already checked; each is checked (and reported) once, as one can be
	 *        reached through several paths (and walking every path grows exponentially)
	 * @return {@code true} if all supportees are identical; {@code false} otherwise
	 */
	private boolean checkSupporteesIdentical(SupportGraph graph, Placement constrained, Placement placement, Box requiredBox,
			List<ValidatorResultReason> reasons, Set<Placement> visited) {
		boolean valid = true;

		for(PlacementLoad load : graph.getSupportees(placement)) {
			Placement supportee = load.getPlacement();
			if(!visited.add(supportee)) {
				continue;
			}
			if(supportee.getBox() != requiredBox) {
				reasons.add(new NonIdenticalLoadBoxReason(constrained, supportee, constrained.getBoxItem(), supportee.getBoxItem()));
				valid = false;
			}

			if(!checkSupporteesIdentical(graph, constrained, supportee, requiredBox, reasons, visited)) {
				valid = false;
			}
		}

		return valid;
	}
}
