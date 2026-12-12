package com.github.skjolber.packing.packer;

import java.util.Arrays;
import java.util.List;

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

public class FullSupportPlacementControls extends AbstractComparatorPlacementControls {

	protected final StackSupportIndex supportIndex = createStackSupportIndex();

	// the positions of the current point and rotation whose support is checked, see isFullySupportedAt(..)
	private int[] checkedX = new int[16];
	private int[] checkedY = new int[16];
	private boolean[] checkedSupport = new boolean[16];
	private int checkedPositions;

	public FullSupportPlacementControls(BoxItemSource boxItems, PointControls pointControls,
			PointCalculator pointCalculator, Container container, Stack stack, Order order,
			PlacementComparator placementComparator, BoxItemComparator boxItemComparator) {
		super(boxItems, pointControls, pointCalculator, container, stack, order, placementComparator, boxItemComparator);
	}

	/**
	 * Create the index which the support of candidates is checked with. Called once, during construction: override to supply
	 * another index, for example one which counts or caches. As it runs before the constructor of a subclass, it must not read
	 * the fields of the subclass.
	 *
	 * @return the support index
	 */
	protected StackSupportIndex createStackSupportIndex() {
		return new StackSupportIndex();
	}

	public Placement getPlacement(int offset, int length) {
		Placement result = null;
		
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

			// each point, then each rotation at it, as the load aware controls do
			for (Point point3d : points) {
				for (BoxStackValue stackValue : box.getStackValues()) {
					if(stackValue.getArea() > point3d.getArea()) {
						continue;
					}
					
					if(!point3d.fits3D(stackValue)) {
						continue;
					}
					
					if(point3d.getMinZ() == 0 || point3d.isSupportedXYPlane(stackValue)) {
						Placement placementResult = createPlacement(boxItem, stackValue, point3d);
						if(placementResult == null) {
							continue;
						}
						
						result = selectPlacement(result, placementResult);
					} else {
						// a valid candidate is fully supported: compare it first, and check the
						// support only if it would be selected
						Placement placementResult = createPlacement(boxItem, stackValue, point3d);
						if(placementResult == null) {
							continue;
						}
						if(result != null && placementComparator.compare(result, placementResult) >= 0) {
							recyclePlacement(placementResult);
							continue;
						}
						if(!supportIndex.isFullSupport(stack.getPlacements(), point3d.getMinX(), point3d.getMinY(), point3d.getMinZ(), stackValue)) {
							recyclePlacement(placementResult);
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
		
		if(result != null) {
			return result;
		}
		
		return getFullySupportedPlacement(offset, length);
	}

	/**
	 * Try the positions within each point where the box rests on a single placement below: the corner of that placement, moved
	 * into the point. A candidate is compared first, and its support is checked only if it would be selected, as in the first
	 * pass. Several placements below can give the same position, so the support of the positions of a point and rotation is
	 * remembered.
	 */
	protected Placement getFullySupportedPlacement(int offset, int length) {
		
		Placement result = null;
		// try placing boxes within points
		// pick the points where an underlying placement exists.
		List<Placement> placements = stack.getPlacements();
		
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

			// each point, then each rotation at it, as the load aware controls do
			for (Point point3d : points) {
				if(point3d.getMinZ() == 0) {
					// on the floor: always fully supported at the point origin
					continue;
				}
				for (BoxStackValue stackValue : box.getStackValues()) {
					if(!point3d.fits3D(stackValue)) {
						continue;
					}
					
					// check viable inner points in the same plane
					// use the corners of underlying placements
					int z = point3d.getMinZ() - 1;
					// the last start which keeps the box within the point
					int minX = point3d.getMaxX() - stackValue.getDx() + 1;
					int minY = point3d.getMaxY() - stackValue.getDy() + 1;

					// a placement below must at least reach the end of the box placed at the point origin
					int minMaxX = point3d.getMinX() + stackValue.getDx() - 1;
					int minMaxY = point3d.getMinY() + stackValue.getDy() - 1;

					checkedPositions = 0;

					// the placements with their top at z, in stack order
					for (int k = supportIndex.getFirstWithEndZ(placements, z); k < supportIndex.size() && supportIndex.getEndZ(k) == z; k++) {
						Placement candidate = supportIndex.getPlacement(k);

						if(candidate.getAbsoluteX() > minX || candidate.getAbsoluteEndX() < minMaxX) {
							continue;
						}
						
						if(candidate.getAbsoluteY() > minY || candidate.getAbsoluteEndY() < minMaxY) {
							continue;
						}
						
						int x = candidate.getAbsoluteX();
						if(x < point3d.getMinX()) {
							x = point3d.getMinX();
						}
						int y = candidate.getAbsoluteY();
						if(y < point3d.getMinY()) {
							y = point3d.getMinY();
						}
						
						Placement placement = createPlacement(boxItem, stackValue, point3d.getIndex(), x, y, point3d.getMinZ());
						if(result != null && placementComparator.compare(result, placement) >= 0) {
							recyclePlacement(placement);
							continue;
						}
						if(!isFullySupportedAt(placements, x, y, point3d.getMinZ(), stackValue)) {
							recyclePlacement(placement);
							continue;
						}
						result = selectPlacement(result, placement);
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

	/**
	 * Whether the box is fully supported at the position, for a position of the current point and rotation: the support of a
	 * position is checked once.
	 */
	private boolean isFullySupportedAt(List<Placement> placements, int x, int y, int z, BoxStackValue stackValue) {
		for (int i = 0; i < checkedPositions; i++) {
			if(checkedX[i] == x && checkedY[i] == y) {
				return checkedSupport[i];
			}
		}
		boolean support = supportIndex.isFullSupport(placements, x, y, z, stackValue);
		if(checkedPositions == checkedX.length) {
			checkedX = Arrays.copyOf(checkedX, checkedPositions * 2);
			checkedY = Arrays.copyOf(checkedY, checkedPositions * 2);
			checkedSupport = Arrays.copyOf(checkedSupport, checkedPositions * 2);
		}
		checkedX[checkedPositions] = x;
		checkedY[checkedPositions] = y;
		checkedSupport[checkedPositions] = support;
		checkedPositions++;
		return support;
	}

	protected Placement createPlacement(BoxItem boxItem, BoxStackValue stackValue, int index, int x, int y, int z) {
		Placement placement = acquirePlacement();
		placement.setStackValue(boxItem, stackValue);
		placement.setPoint(index, x, y, z);
		placement.setSupportedArea(stackValue.getArea());
		return placement;
	}
	
	protected Placement createPlacement(BoxItem boxItem, BoxStackValue stackValue, Point point) {
		Placement placement = acquirePlacement();
		placement.setStackValue(boxItem, stackValue);
		placement.setPoint(point);
		placement.setSupportedArea(stackValue.getArea());
		return placement;
	}
}
