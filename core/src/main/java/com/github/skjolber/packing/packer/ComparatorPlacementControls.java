package com.github.skjolber.packing.packer;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.Order;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.api.Stack;
import com.github.skjolber.packing.api.packager.BoxItemComparator;
import com.github.skjolber.packing.api.packager.BoxItemSource;
import com.github.skjolber.packing.api.packager.control.placement.PlacementComparator;
import com.github.skjolber.packing.api.packager.control.point.PointControls;
import com.github.skjolber.packing.api.point.Point;
import com.github.skjolber.packing.api.point.PointCalculator;
import com.github.skjolber.packing.api.point.PointSource;

public class ComparatorPlacementControls extends AbstractComparatorPlacementControls {

	public ComparatorPlacementControls(BoxItemSource boxItems, PointControls pointControls, PointCalculator pointCalculator, Container container, Stack stack,
			Order order, PlacementComparator placementComparator, BoxItemComparator boxItemComparator) {
		super(boxItems, pointControls, pointCalculator, container, stack, order,
				placementComparator, boxItemComparator);
	}

	public Placement getPlacement(int offset, int length) {
		Placement result = null;
		resetPointBounds();
		
		// max volume and weight should already be accounted for by packager
		
		for (int i = offset; i < offset + length; i++) {
			BoxItem boxItem = boxItems.get(i);
			
			Box box = boxItem.getBox();
			
			if(order == Order.NONE) {
				// is there any point in testing this box?
				//
				// a negative integer, zero, or a positive integer as the 
				// first argument is less than, equal to, or greater than the
			    // second.
				if(result != null && boxItemComparator.compare(result.getBoxItem(), boxItem) >= 0) {
					continue;
				}
			}
			
			PointSource points = pointControls.getPoints(boxItem);

			// each point, then each rotation at it, as the load aware controls do: positions which tie are decided the
			// same way with and without load limits
			int count = filterStackValues(points, box.getStackValues());
			if(count > 0) {
				for (Point point3d : points) {
					for (int k = 0; k < count; k++) {
						BoxStackValue stackValue = fittingStackValues[k];
						if(stackValue.getArea() > point3d.getArea()) {
							continue;
						}

						if(!point3d.fits3D(stackValue)) {
							continue;
						}

						Placement placementResult = createPlacement(point3d, boxItem, stackValue);
						if(placementResult == null) {
							continue;
						}

						result = selectPlacement(result, placementResult);
					}
				}
			}

			if(order == Order.CHRONOLOGICAL) {
				// even if null
				break;
			}
			if(order == Order.CHRONOLOGICAL_ALLOW_SKIPPING && result != null) {
				break;
			}
			
		}
		return result;
	}
	
	protected Placement createPlacement(Point point3d, BoxItem boxItem, BoxStackValue stackValue) {
		Placement placement = acquirePlacement();
		placement.setStackValue(boxItem, stackValue);
		placement.setPoint(point3d);
		return placement;
	}

}
