package com.github.skjolber.packing.ep.points2d;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

import org.eclipse.collections.api.block.comparator.primitive.IntComparator;
import org.eclipse.collections.impl.list.mutable.primitive.IntArrayList;

import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.api.packager.BoxItemGroupSource;
import com.github.skjolber.packing.api.packager.BoxItemSource;
import com.github.skjolber.packing.api.point.Point;
import com.github.skjolber.packing.api.point.PointCalculator;
import com.github.skjolber.packing.ep.PlacementList;

/**
 * 
 * Implementation of so-called extreme points in 2D.
 *
 */

public class DefaultPointCalculator2D implements PointCalculator {

	public static final Comparator<Point2D> COMPARATOR_X = new Comparator<Point2D>() {

		@Override
		public int compare(Point2D o1, Point2D o2) {
			return Integer.compare(o1.getMinX(), o2.getMinX());
		}
	};

	protected int containerMaxX;
	protected int containerMaxY;
	protected int containerMaxZ;

	protected Point2DFlagList values = new Point2DFlagList();
	protected PlacementList placements;

	// reuse working variables
	protected final Point2DList addXX = new Point2DList();
	protected final Point2DList addYY = new Point2DList();

	protected final IntArrayList moveToYY = new IntArrayList();
	protected final IntArrayList moveToXX = new IntArrayList();

	// points cut in place: by index, the add in which the point was cut (see prepareCut())
	protected int[] cutRound = new int[16];
	protected int round;

	protected Placement containerPlacement;

	protected long minAreaLimit = 0;

	protected final boolean copyOnConstrain;

	protected Point2DList initialPoints;

	private IntComparator COMPARATOR_MOVE_TO_YY = (a, b) -> {
		return Point2D.COMPARATOR_MOVE_YY.compare(values.get(a), values.get(b));
	};

	private IntComparator COMPARATOR_MOVE_TO_XX = (a, b) -> {
		return Point2D.COMPARATOR_MOVE_XX.compare(values.get(a), values.get(b));
	};
	
	public DefaultPointCalculator2D(boolean immutablePoints, BoxItemSource boxItemSource) {
		this.copyOnConstrain = immutablePoints;
		
		int count = 0;
		for(int i = 0; i < boxItemSource.size(); i++) {
			count += boxItemSource.get(i).getCount();
		}
		
		this.placements = new PlacementList(count);
	}

	public DefaultPointCalculator2D(boolean immutablePoints, int capacity) {
		this.copyOnConstrain = immutablePoints;
		this.placements = new PlacementList(capacity);
	}	

	@SuppressWarnings("unchecked")
	public void setSize(int dx, int dy, int dz) {
		if(containerPlacement != null && containerMaxX == dx - 1 && containerMaxY == dy - 1 && containerMaxZ == dz - 1) {
			// unchanged: keep the container placement, as the 3D calculator does
			return;
		}
		this.containerMaxX = dx - 1;
		this.containerMaxY = dy - 1;
		this.containerMaxZ = dz - 1;

		BoxStackValue stackValue = new BoxStackValue(dx, dy, dz, null, -1);
		
		this.containerPlacement = new Placement(stackValue, new DefaultPoint2D(0, 0, 0, dx - 1, dy - 1, dz - 1), false);
	}

	private DefaultPoint2D createContainerPoint() {
		DefaultPoint2D point = new DefaultPoint2D(0, 0, 0, containerMaxX, containerMaxY, containerMaxZ, containerPlacement, containerPlacement);
		point.setIndex(0);
		return point;
	}

	@Override
	public void addLast(Point point, Placement placement) {
		placements.add(placement);
	}

	@Override
	public void addLast(int index, Placement placement) {
		placements.add(placement);
	}

	public boolean add(Point point, Placement placement) {
		if(point.getIndex() == -1) {
			return add(values.getIndex(point, 0), placement);
		} 
		return add(point.getIndex(), placement);
	}
	
	public boolean add(Point point, Placement placement, int filteredIndex, int filteredSize) {
		if(point.getIndex() == -1) {
			if(filteredSize == size()) {
				// i.e. no filtering was performed
				return add(filteredIndex, placement);
			}
			if(point == values.get(filteredIndex)) {
				// i.e. filtering only after index
				return add(filteredIndex, placement);
			}
			
			// TODO point index is probably close to filtered index if no too many items have been filtered
			
			return add(values.getIndex(point, filteredIndex), placement);
		} 
		return add(point.getIndex(), placement);
	}	
	

	public boolean add(int index, Placement placement) {
		SimplePoint2D point = values.get(index);
		
		// check supported planes when placement is not placed at point
		boolean xSupport = point.getMinY() == placement.getAbsoluteY() && point.isXSupport(placement.getAbsoluteX());
		boolean ySupport = point.getMinX() == placement.getAbsoluteX() && point.isYSupport(placement.getAbsoluteY());
		
		return add(point, index, placement, xSupport, ySupport);
	}
	
	private boolean fits2D(Point2D point, Placement placement) {
		BoxStackValue stackValue = placement.getStackValue();
		int endX = placement.getAbsoluteX() + stackValue.getDx() - 1;
		int endY = placement.getAbsoluteY() + stackValue.getDy() - 1;

		return point.getMinX() <= placement.getAbsoluteX() &&
				point.getMinY() <= placement.getAbsoluteY() &&
				point.getMaxX() >= endX &&
				point.getMaxY() >= endY;
	}
	
	public boolean addObstacle(Placement placement) {
		// find a point which holds the placement
		for(int i = 0; i < values.size(); i++) {
			SimplePoint2D point = values.get(i);
			
			if(fits2D(point, placement)) {
				// check supported planes when placement is not placed at point
				// check supported planes when placement is not placed at point
				boolean xSupport = point.getMinY() == placement.getAbsoluteY() && point.isXSupport(placement.getAbsoluteX());
				boolean ySupport = point.getMinX() == placement.getAbsoluteX() && point.isYSupport(placement.getAbsoluteY());
				
				add(point, i, placement, xSupport, ySupport);
				
				return true;
			}
		}
		return false;
	}

	public boolean add(Point2D source, int index, Placement placement, boolean xSupport, boolean ySupport) {
		// overall approach:
		// Do not iterate over placements to find point max / mins, rather
		// project existing points. 
		//  
		// project points swallowed by the placement, then delete them
		// project points shadowed by the placement to the other side
		// add points shadowed by the two new points (if they could be moved in the negative direction)
		// remove points which are eclipsed by others

		// keep track of placement borders, where possible
		
		if(addXX.getCapacity() < values.size()) {
			int capacity = values.size() + 32;
			moveToXX.ensureCapacity(capacity);
			moveToYY.ensureCapacity(capacity);
			
			addXX.ensureAdditionalCapacity(capacity);
			addYY.ensureAdditionalCapacity(capacity);
		}
		
		int xx = placement.getAbsoluteEndX() + 1;
		int yy = placement.getAbsoluteEndY() + 1;

		//       |
		//       |
		//       |        |---------------| 
		//       |       
		//       |        |               |
		//       |    
		//  minY |        x════════════════         <---- support for a range of x (at minY)
		//       |                     
		//       |                    
		//       |--------------------------
		//               minX             maxX

		boolean xxSupport = xSupport && source.isXSupport(xx); // i.e. is source minY also minY at XX?

		//
		// vmaxY |                    
		//       |          
		//  yy   |        ║ - - - |
		//       |        ║
		//       |        ║       |
		//       |        ║              <-- support for a range of Y (at minX)
		//       |        ║       |
		//       |        ║  
		//  minY |        x - - - |
		//       |
		//       |-----------------------------
		//               minX    maxX
		//   

		boolean yySupport = ySupport && source.isYSupport(yy); // i.e. is source minX also minX at YY?

		//    y
		//    |                          |
		//    |                          |
		//    |                          |
		// yy |         |-------|        |
		//    | a       |     b |        |
		//    |         |  b    |        |
		//    | a       |       |        |
		//    |     a   | b     |        |
		//    a---------b-------|        |
		//    |         |   c            |
		//    |         |     c          |
		//    |         |  c             |
		//    |         |      c         |
		//    |---------c----------------|--- x
		//		               xx 
		//
		// a - shadowed x
		// b - swallowed
		// c - shadowed y
		//
		// Copy maxX and maxY from existing points:
		// a & b used to determine maxX at yy
		// b & c used to determine maxY at xx

		// determine start and end index based on previous sort (in x direction)

		int pointIndex;
		if(yySupport) {
			// b and c only

			// already have index for point at absoluteX
			pointIndex = index;
			while (pointIndex > 0 && values.get(pointIndex - 1).getMinX() == placement.getAbsoluteX()) {
				pointIndex--;
			}
		} else {
			pointIndex = 0;
		}
		int endIndex = values.binarySearchPlusMinX(index + 1, placement.getAbsoluteEndX());

		for (int i = pointIndex; i < endIndex; i++) {
			SimplePoint2D point = values.get(i);

			if(point.getMinY() > placement.getAbsoluteEndY()) {
				// 
				// |
				// |
				// |  *           *        *
				// |          
				// |          |------|
				// |          |      |     *
				// |          |------|
				// |                       
				// |                       *
				// |                       
				// ---------------------------
				//
				continue;
			}

			// Points within (xx, yy, zz)
			// 
			// |
			// |
			// |          
			// | *  *     |------|
			// |          |  *  *|
			// |   *      |------|
			// |              *        
			// |     *   *       *
			// | *         *            
			// ---------------------------
			//

			if(point.getMinX() >= placement.getAbsoluteX() && point.getMinY() >= placement.getAbsoluteY()) {

				// 
				// |
				// |
				// |
				// |          
				// |          |------|
				// |          | *  * |     
				// |          |------|
				// |                       
				// |                       
				// |                       
				// ---------------------------
				//

				if(canMoveX(point, xx)) {
					moveToXX.add(i);
				}
				if(canMoveY(point, yy)) {
					moveToYY.add(i);
				}

				values.flag(i);

				continue;
			}

			if(xxSupport && yySupport) {
				// do not move points to xx, yy, or zz
				// 
				// |
				// |          ║
				// |          ║
				// |          ║------|
				// |   *      ║      |
				// |      *   ║══════════
				// |                       
				// |    *    *    *   
				// |                       
				// ---------------------------
				// 

				continue;
			}

			// Points within (xx, yy, zz), excluding the placement itself
			// 
			// |
			// |
			// |          
			// | *  *     |------|
			// |          |      |
			// |   *      |------|
			// |              *        
			// |     *   *       *
			// | *         *            
			// ---------------------------
			//

			// does any point intersect the xx, yy or zz planes?
			if(canMoveX(point, xx)) {
				// yz plane
				moveToXX.add(i);
			}

			if(canMoveY(point, yy)) {
				// xz plane
				moveToYY.add(i);
			}
		}

		if(!moveToXX.isEmpty()) {
			moveToXX.sortThis(COMPARATOR_MOVE_TO_XX);

			add: for (int i = 0; i < moveToXX.size(); i++) {
				SimplePoint2D p = values.get(moveToXX.get(i));
				// add point on the other side
				// with x support
				for (int k = 0; k < addXX.size(); k++) {
					SimplePoint2D add = addXX.get(k);
					if(add.eclipsesMovedX(p, xx)) {
						continue add;
					}
				}

				// check that moving the point to xx does not make it eclipsed by others
				if(isEclipsedAt(xx, p.getMinY(), p.getMaxX(), p.getMaxY(), endIndex)) {
					continue add;
				}

				// note: the new point might shadow one of the previous points
				SimplePoint2D moveX = p.moveX(xx, placement);
				addXX.add(moveX);
			}
		}

		if(!moveToYY.isEmpty()) {
			moveToYY.sortThis(COMPARATOR_MOVE_TO_YY);

			add: for (int i = 0; i < moveToYY.size(); i++) {
				SimplePoint2D p = values.get(moveToYY.get(i));

				// add point on the other side
				// with x support
				for (int k = 0; k < addYY.size(); k++) {
					SimplePoint2D add = addYY.get(k);
					if(add.eclipsesMovedY(p, yy)) {
						continue add;
					}
				}

				// check that moving the point to yy does not make it eclipsed by others
				if(isEclipsedAt(p.getMinX(), yy, p.getMaxX(), p.getMaxY(), endIndex)) {
					continue add;
				}

				SimplePoint2D moveY = p.moveY(yy, placement);
				addYY.add(moveY);
			}
		}

		if(xxSupport && yySupport) {
			// no constrain necessary
		} else if(yySupport) {

			//
			// vmaxY |                    
			//       |          
			//  yy   |        ║ - - - |
			//       |        ║
			//       |        ║       |
			//       |        ║              
			//       |        ║       |
			//       |        ║  
			//  minY |        x - - - |
			//       |          *   *
			//       |        *   *
			//       |          *    *
			//       |-----------------------------
			//               minX    maxX
			//   
			// so only those points between 0 and minY 
			// and between minX and maxX need to be constrained

			if(copyOnConstrain) {
				constrainMaxYWithCopy(placement, pointIndex, endIndex);
			} else {
				constrainMaxY(placement, pointIndex, endIndex);
			}
		} else if(xxSupport) {

			//       |
			//       |
			//       |     *  |---------------| 
			//       | *     
			//       |    *   |               |
			//       |  * 
			//  minY |    *   x════════════════        
			//       |                     
			//       |                    
			//       |--------------------------
			//               minX             maxX
			//
			// so only those points between 0 and minX (inclusive)
			// and between minY and maxY need to be constrained

			if(copyOnConstrain) {
				constrainMaxXWithCopy(placement, 0, endIndex);
			} else {
				constrainMaxX(placement, 0, endIndex);
			}
		} else {
			if(copyOnConstrain) {
				constrainFloatingMaxWithCopy(placement, endIndex);
			} else {
				constrainFloatingMax(placement, endIndex);
			}
		}
		
		// TODO if many points are flagged, it may pay off to clean up here
		// endIndex -= values.removeFlagged();

		placements.add(placement);

		int added = addXX.size() + addYY.size();
		// the new points have x coordinate between zero and xx. 
		// insert them at the start of the existing data
		// so that the sorting algorithm does not have to do a full sort
		// rather only sort points with x coordinates from 0 to xx.
		values.ensureAdditionalCapacity(added);

		// insert xx last, because it has the highest x coordinate
		values.move(added);
		values.setAll(addYY, 0);
		values.setAll(addXX, addYY.size());

		removeEclipsed(added);

		// removes both constraint-flagged originals and eclipse-flagged new items
		endIndex += added - values.removeFlagged();

		// make sure to capture all point <= xx
		while (endIndex < values.size() && values.get(endIndex).getMinX() <= xx) {
			endIndex++;
		}

		values.sort(Point2D.COMPARATOR_X_THEN_Y, endIndex);

		moveToXX.clear();
		moveToYY.clear();

		addXX.clear();
		addYY.clear();
		
		updateIndexes(values);

		return !values.isEmpty();
	}

	private void constrainMaxXWithCopy(Placement placement, int pointIndex, int endIndex) {
		// the copies come after the moved points: room for one per point
		addXX.ensureAdditionalCapacity(endIndex - pointIndex);
		for (int i = pointIndex; i < endIndex; i++) {
			if(values.isFlag(i)) {
				continue;
			}

			SimplePoint2D point = values.get(i);
			if(point.getMinX() < placement.getAbsoluteX() && withinY(point.getMinY(), placement)) {
				if(point.getMaxX() >= placement.getAbsoluteX()) {
					int limitX = placement.getAbsoluteX() - 1;
					if(!isConstrainedAtMaxX(point, limitX)) {
						SimplePoint2D copy = point.copy(limitX, point.getMaxY());

						addXX.add(copy);
					}

					values.flag(i);
				}
			}
		}
	}

	private void constrainMaxYWithCopy(Placement placement, int pointIndex, int endIndex) {
		// the copies come after the moved points: room for one per point
		addXX.ensureAdditionalCapacity(endIndex - pointIndex);
		for (int i = pointIndex; i < endIndex; i++) {
			if(values.isFlag(i)) {
				continue;
			}

			SimplePoint2D point = values.get(i);
			if(point.getMinY() < placement.getAbsoluteY() && withinX(point.getMinX(), placement)) {
				if(point.getMaxY() >= placement.getAbsoluteY()) {
					int limitY = placement.getAbsoluteY() - 1;
					if(!isConstrainedAtMaxY(point, limitY)) {
						SimplePoint2D copy = point.copy(point.getMaxX(), limitY);

						addXX.add(copy);
					}
					values.flag(i);
				}
			}
		}
	}

	/**
	 * Cut the points beside the placement in place. A cut point is removed when another point contains it, as its copy is (see
	 * {@linkplain #constrainMaxXWithCopy(Placement, int, int)} and {@linkplain #removeEclipsed(int)}).
	 */
	private void constrainMaxX(Placement placement, int pointIndex, int endIndex) {
		int round = prepareCut();
		int limitX = placement.getAbsoluteX() - 1;
		for (int i = pointIndex; i < endIndex; i++) {
			if(values.isFlag(i)) {
				continue;
			}

			SimplePoint2D point = values.get(i);
			if(point.getMinX() < placement.getAbsoluteX() && withinY(point.getMinY(), placement)) {
				if(point.getMaxX() >= placement.getAbsoluteX()) {
					point.setMaxX(limitX);
					if(point.getArea() < minAreaLimit || isEclipsedAtMaxX(i, point, limitX, round)) {
						values.flag(i);
					} else {
						cutRound[i] = round;
					}
				}
			}
		}
	}

	/**
	 * Cut the points in front of the placement in place. A cut point is removed when another point contains it, as its copy is (see
	 * {@linkplain #constrainMaxYWithCopy(Placement, int, int)} and {@linkplain #removeEclipsed(int)}).
	 */
	private void constrainMaxY(Placement placement, int pointIndex, int endIndex) {
		int round = prepareCut();
		int limitY = placement.getAbsoluteY() - 1;
		for (int i = pointIndex; i < endIndex; i++) {
			if(values.isFlag(i)) {
				continue;
			}

			SimplePoint2D point = values.get(i);
			if(point.getMinY() < placement.getAbsoluteY() && withinX(point.getMinX(), placement)) {
				if(point.getMaxY() >= placement.getAbsoluteY()) {
					point.setMaxY(limitY);
					if(point.getArea() < minAreaLimit || isEclipsedAtMaxY(i, point, limitY, round)) {
						values.flag(i);
					} else {
						cutRound[i] = round;
					}
				}
			}
		}
	}

	/**
	 * Whether a point which is not cut contains a point cut to the max x. Only a point which ends at the same x can: a point which ends further
	 * to the right would be cut too, or overlap the placement or the support below it. Such a point is before the cut point, or right after it,
	 * with the same minimum.
	 */
	private boolean isEclipsedAtMaxX(int index, SimplePoint2D point, int maxX, int round) {
		Point2DFlagList values = this.values;
		int[] cutRound = this.cutRound;
		for (int j = 0; j < index; j++) {
			SimplePoint2D other = values.get(j);
			if(other.getMinX() > point.getMinX()) {
				break;
			}
			if(other.getMaxX() == maxX && !values.isFlag(j) && cutRound[j] != round && other.eclipses(point)) {
				return true;
			}
		}
		for (int j = index + 1; j < values.size(); j++) {
			SimplePoint2D other = values.get(j);
			if(other.getMinX() != point.getMinX() || other.getMinY() != point.getMinY()) {
				break;
			}
			// not cut yet, and with this max x it will not be
			if(other.getMaxX() == maxX && !values.isFlag(j) && other.eclipses(point)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * As {@linkplain #isEclipsedAtMaxX(int, SimplePoint2D, int, int)}, for a point cut to the max y.
	 */
	private boolean isEclipsedAtMaxY(int index, SimplePoint2D point, int maxY, int round) {
		Point2DFlagList values = this.values;
		int[] cutRound = this.cutRound;
		for (int j = 0; j < index; j++) {
			SimplePoint2D other = values.get(j);
			if(other.getMinX() > point.getMinX()) {
				break;
			}
			if(other.getMaxY() == maxY && !values.isFlag(j) && cutRound[j] != round && other.eclipses(point)) {
				return true;
			}
		}
		for (int j = index + 1; j < values.size(); j++) {
			SimplePoint2D other = values.get(j);
			if(other.getMinX() != point.getMinX() || other.getMinY() != point.getMinY()) {
				break;
			}
			// not cut yet, and with this max y it will not be
			if(other.getMaxY() == maxY && !values.isFlag(j) && other.eclipses(point)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Start cutting points in place.
	 *
	 * @return the round, which marks the points cut in this add
	 */
	private int prepareCut() {
		if(cutRound.length < values.size()) {
			cutRound = new int[values.size() + 32];
		}
		if(++round == 0) {
			Arrays.fill(cutRound, 0);
			round = 1;
		}
		return round;
	}

	private boolean isEclipsedAt(int minX, int minY, int maxX, int maxY, int searchFrom) {
		// Only searches values[searchFrom..] — these are outside the placement X range and
		// will not be constrained, so using their current bounds is safe.
		final long area = (long)(maxX - minX + 1) * (maxY - minY + 1);
		final Point2DFlagList values = this.values;
		for (int i = searchFrom; i < values.size(); i++) {
			SimplePoint2D o = values.get(i);
			if (o.getMinX() > minX) break;
			if (values.isFlag(i)) continue;
			if (area <= o.getArea()) {
				if (o.getMinX() <= minX && o.getMinY() <= minY
						&& o.getMaxX() >= maxX && o.getMaxY() >= maxY) {
					return true;
				}
			}
		}
		return false;
	}

	protected void removeEclipsed(int limit) {

		//   unsorted        sorted
		// |   new    |   existing / current |
		// |----------|----------------------|--> x
		// |         limit
		//
		// Existing items (index >= limit) may be flagged (first removeFlagged is deferred
		// to end of add() to avoid two O(n) scans). The isFlag check in the inner loop
		// skips flagged originals so they cannot falsely eclipse new items.

		Point2DFlagList values = this.values;

		int size = values.size();

		added: for (int i = 0; i < limit; i++) {
			if(values.isFlag(i)) {
				continue;
			}
			SimplePoint2D unsorted = values.get(i);
			final int unsortedMinX = unsorted.getMinX();
			final long unsortedArea = unsorted.getArea();

			for (int index = limit; index < size; index++) {
				if(values.isFlag(index)) {
					continue;
				}
				SimplePoint2D sorted = values.get(index);
				if(sorted.getMinX() > unsortedMinX) {
					// so sorted cannot contain unsorted
					// at this index or later
					break;
				}
				if(unsortedArea <= sorted.getArea()) {
					if(sorted.eclipses(unsorted)) {
						values.flag(i);
						continue added;
					}
				}
			}

			// all new points are the result of moving or constraining
			// existing points, so none of the new points 
			// can contain the old, less the previous points would
			// already have contained them.			
		}
	}

	protected void constrainFloatingMaxWithCopy(Placement placement, int limit) {

		Point2DFlagList values = this.values;
		Point2DList addXX = this.addXX;
		Point2DList addYY = this.addYY;

		addXX.ensureAdditionalCapacity(limit);
		addYY.ensureAdditionalCapacity(limit);

		for (int i = 0; i < limit; i++) {
			if(values.isFlag(i)) {
				continue;
			}

			SimplePoint2D point = values.get(i);

			if(
				placement.getAbsoluteEndY() < point.getMinY() ||
						placement.getAbsoluteEndX() < point.getMinX() ||
						placement.getAbsoluteX() > point.getMaxX() ||
						placement.getAbsoluteY() > point.getMaxY()
			) {
				continue;
			}

			// Points eclipsed by others:
			// before add
			//    
			//    |
			//    |--------|
			//    |        |
			//    |--------| 
			//    |
			//    |
			//    |
			// a  *        *      |---------|
			//    |               |         |
			//    |               |         |
			//    *--------*------|---------|-----
			//    c        b

			//  after add
			//             
			//    |        |---------|
			//    |--------|         | 
			//    |        |         |
			//    |--------|         |
			//    |        |         |
			//    |        |         |
			// a  *        |------|--|------|
			//    |               |         |
			//    |               |         |
			//    *--------*------|---------|-----
			//    c        b

			//
			// Point c is split in two, each of which eclipse a or b
			//
			// So that we end up with
			//             
			//    |        |---------|
			//    |--------|         | 
			//    |        |         |
			//    |--------|         |
			//    |        |         |
			//    |        |         |
			//    |        |------|--|------|
			//    |               |         |
			//    |               |         |
			//    *---------------|---------|-----
			//    c         

			addX: if(point.getMinX() < placement.getAbsoluteX()) {
				int limitX = placement.getAbsoluteX() - 1;
				if(!isConstrainedAtMaxX(point, limitX)) {
					SimplePoint2D copy = point.copy(limitX, point.getMaxY());

					// is the point now eclipsed by current points?
					for (int j = 0; j < i; j++) {
						if(values.isFlag(j)) {
							continue;
						}
						SimplePoint2D point3d = values.get(j);
						if(point3d.getMinX() > copy.getMinX()) {
							break;
						}

						if(point3d.getArea() >= copy.getArea()) {
							if(point3d.eclipses(copy)) {
								break addX;
							}
						}
					}

					// is the point now eclipsed by new points?
					for (int j = 0; j < addXX.size(); j++) {
						SimplePoint2D point3d = addXX.get(j);

						if(point3d.getArea() >= copy.getArea()) {
							if(point3d.eclipses(copy)) {
								break addX;
							}
						}
					}

					addXX.add(copy);
				}
			}

			addY: if(point.getMinY() < placement.getAbsoluteY()) {
				int limitY = placement.getAbsoluteY() - 1;
				if(!isConstrainedAtMaxY(point, limitY)) {
					SimplePoint2D copy = point.copy(point.getMaxX(), limitY);

					// is the point now eclipsed by current points?
					for (int j = 0; j < i; j++) {
						if(values.isFlag(j)) {
							continue;
						}
						SimplePoint2D point3d = values.get(j);
						if(point3d.getMinX() > copy.getMinX()) {
							break;
						}

						if(point3d.getArea() >= copy.getArea()) {
							if(point3d.eclipses(copy)) {
								break addY;
							}
						}
					}

					// is the point now eclipsed by new points?
					for (int j = 0; j < addYY.size(); j++) {
						SimplePoint2D point3d = addYY.get(j);

						if(point3d.getArea() >= copy.getArea()) {
							if(point3d.eclipses(copy)) {
								break addY;
							}
						}
					}

					addYY.add(copy);
				}
			}

			values.flag(i);
		}
	}

	protected void constrainFloatingMax(Placement placement, int limit) {

		Point2DFlagList values = this.values;
		Point2DList addXX = this.addXX;
		Point2DList addYY = this.addYY;
		long minAreaLimit = this.minAreaLimit;

		addXX.ensureAdditionalCapacity(limit);
		addYY.ensureAdditionalCapacity(limit);

		int startAddXX = addXX.size();
		int startAddYY = addYY.size();

		boolean splitXX = false;
		boolean splitYY = false;

		limitLoop: for (int i = 0; i < limit; i++) {
			if(values.isFlag(i)) {
				continue;
			}

			SimplePoint2D point = values.get(i);

			if(
				placement.getAbsoluteEndY() < point.getMinY() ||
						placement.getAbsoluteEndX() < point.getMinX() ||
						placement.getAbsoluteX() > point.getMaxX() ||
						placement.getAbsoluteY() > point.getMaxY()
			) {
				continue;
			}

			if(point.getMinY() >= placement.getAbsoluteY()) {
				// point is to the left of placement
				// adjusting max x is sufficient
				if(point.getMinX() < placement.getAbsoluteX()) {
					point.setMaxX(placement.getAbsoluteX() - 1);
					if(point.getArea() < minAreaLimit) {
						values.flag(i);

						continue;
					}

					// is the point now eclipsed by current points?
					for (int j = 0; j < i; j++) {
						if(values.isFlag(j)) {
							continue;
						}
						SimplePoint2D point3d = values.get(j);
						if(point3d.getMinX() > point.getMinX()) {
							break;
						}

						if(point3d.getArea() >= point.getArea()) {
							if(point3d.eclipses(point)) {
								values.flag(i);

								continue limitLoop;
							}
						}
					}

					if(splitXX) {
						// is the point now eclipsed by new points?
						for (int j = startAddXX; j < addXX.size(); j++) {
							SimplePoint2D point3d = addXX.get(j);

							if(point3d.getArea() >= point.getArea()) {
								if(point3d.eclipses(point)) {
									values.flag(i);

									continue limitLoop;
								}
							}
						}
					}
					if(isEclipsedBySuccessorAtMaxX(i, point, placement.getAbsoluteX() - 1)) {
						values.flag(i);
					}
				} else {
					values.flag(i);
				}
				continue;
			}

			if(point.getMinX() >= placement.getAbsoluteX()) {
				// point is below placement
				// adjusting max y is sufficient
				if(point.getMinY() < placement.getAbsoluteY()) {
					point.setMaxY(placement.getAbsoluteY() - 1);

					if(point.getArea() < minAreaLimit) {
						values.flag(i);

						continue;
					}

					// is the point now eclipsed by current points?
					for (int j = 0; j < i; j++) {
						if(values.isFlag(j)) {
							continue;
						}
						SimplePoint2D point3d = values.get(j);
						if(point3d.getMinX() > point.getMinX()) {
							break;
						}

						if(point3d.getArea() >= point.getArea()) {
							if(point3d.eclipses(point)) {
								values.flag(i);

								continue limitLoop;
							}
						}
					}

					if(splitYY) {
						// is the point now eclipsed by new points?
						for (int j = startAddYY; j < addYY.size(); j++) {
							SimplePoint2D point3d = addYY.get(j);

							if(point3d.getArea() >= point.getArea()) {
								if(point3d.eclipses(point)) {
									values.flag(i);

									continue limitLoop;
								}
							}
						}
					}
					if(isEclipsedBySuccessorAtMaxY(i, point, placement.getAbsoluteY() - 1)) {
						values.flag(i);
					}

				} else {
					values.flag(i);
				}
				continue;
			}

			// before add
			//    
			//    |
			//    |--------|
			//    |        |
			//    |--------| 
			//    |
			//    |
			//    |
			// a  *        *      |---------|
			//    |               |         |
			//    |               |         |
			//    *--------*------|---------|-----
			//    c        b

			//  after add
			//             
			//    |        |---------|
			//    |--------|         | 
			//    |        |         |
			//    |--------|         |
			//    |        |         |
			//    |        |         |
			// a  *        |------|--|------|
			//    |               |         |
			//    |               |         |
			//    *--------*------|---------|-----
			//    c        b

			//
			// Point c is split in two, each of which eclipse a or b
			//
			// So that we end up with
			//             
			//    |        |---------|
			//    |--------|         | 
			//    |        |         |
			//    |--------|         |
			//    |        |         |
			//    |        |         |
			//    |        |------|--|------|
			//    |               |         |
			//    |               |         |
			//    *---------------|---------|-----
			//    c         
			//
			// i.e. with c
			//             
			//    |--------|         
			//    |        |         
			//    |        |         
			//    |        |
			//    |        |          
			//    |        |                
			//    *--------|----------------------
			//
			// and
			//
			//    |         
			//    |                 
			//    |                 
			//    |---------------|
			//    |               |         
			//    |               |         
			//    *---------------|--------------
			//             

			// as in the copying variant, a copy is compared with the earlier copies in its direction (the other new points, the moved
			// points and the points cut in one direction, cannot contain it)
			if(!isConstrainedAtMaxX(point, placement.getAbsoluteX() - 1)) {
				SimplePoint2D copy = point.copy(placement.getAbsoluteX() - 1, point.getMaxY());
				if(!isEclipsed(copy, addXX, startAddXX)) {
					addXX.add(copy);

					splitXX = true;
				}
			}
			if(!isConstrainedAtMaxY(point, placement.getAbsoluteY() - 1)) {
				SimplePoint2D copy = point.copy(point.getMaxX(), placement.getAbsoluteY() - 1);
				if(!isEclipsed(copy, addYY, startAddYY)) {
					addYY.add(copy);

					splitYY = true;
				}
			}

			values.flag(i);
		}
	}

	/**
	 * @return true if one of the points from the start index contains the point
	 */
	private static boolean isEclipsed(SimplePoint2D point, Point2DList points, int start) {
		long area = point.getArea();
		for (int j = start; j < points.size(); j++) {
			SimplePoint2D other = points.get(j);
			if(other.getArea() >= area && other.eclipses(point)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether a point right after a point cut to the max x, with the same minimum, contains it. The points before it are compared already, and
	 * a point after it which is cut does not count, as the copy of a point is only compared with the points before it; such a point does
	 * not end at the max x yet.
	 */
	private boolean isEclipsedBySuccessorAtMaxX(int index, SimplePoint2D point, int maxX) {
		Point2DFlagList values = this.values;
		for (int j = index + 1; j < values.size(); j++) {
			SimplePoint2D other = values.get(j);
			if(other.getMinX() != point.getMinX() || other.getMinY() != point.getMinY()) {
				return false;
			}
			if(other.getMaxX() == maxX && !values.isFlag(j) && other.eclipses(point)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * As {@linkplain #isEclipsedBySuccessorAtMaxX(int, SimplePoint2D, int)}, for a point cut to the max y.
	 */
	private boolean isEclipsedBySuccessorAtMaxY(int index, SimplePoint2D point, int maxY) {
		Point2DFlagList values = this.values;
		for (int j = index + 1; j < values.size(); j++) {
			SimplePoint2D other = values.get(j);
			if(other.getMinX() != point.getMinX() || other.getMinY() != point.getMinY()) {
				return false;
			}
			if(other.getMaxY() == maxY && !values.isFlag(j) && other.eclipses(point)) {
				return true;
			}
		}
		return false;
	}

	private boolean isConstrainedAtMaxX(Point2D p, int maxX) {
		return p.getAreaAtMaxX(maxX) < minAreaLimit;
	}

	private boolean isConstrainedAtMaxY(Point2D p, int maxY) {
		return p.getAreaAtMaxY(maxY) < minAreaLimit;
	}

	protected boolean withinX(int x, Placement placement) {
		return placement.getAbsoluteX() <= x && x <= placement.getAbsoluteEndX();
	}

	protected boolean withinY(int y, Placement placement) {
		return placement.getAbsoluteY() <= y && y <= placement.getAbsoluteEndY();
	}

	public int getDepth() {
		return containerMaxY + 1;
	}

	public int getWidth() {
		return containerMaxX + 1;
	}

	@Override
	public String toString() {
		return "DefaultPointCalculator2D [" + containerMaxX + "x" + containerMaxY + ": " + values + "]";
	}

	public List<Placement> getPlacements() {
		return placements.toList();
	}

	public SimplePoint2D get(int i) {
		return values.get(i);
	}

	public List<Point> getAll() {
		return values.toList();
	}

	public int size() {
		return values.size();
	}

	public int getMinY() {
		int min = 0;
		for (int i = 1; i < values.size(); i++) {
			SimplePoint2D point = values.get(i);

			if(point.getMinY() < values.get(min).getMinY()) {
				min = i;
			}
		}
		return min;
	}

	public int getMinX() {
		int min = 0;
		for (int i = 1; i < values.size(); i++) {
			SimplePoint2D point = values.get(i);

			if(point.getMinX() < values.get(min).getMinX()) {
				min = i;
			}
		}
		return min;
	}

	public boolean isEmpty() {
		return values.isEmpty();
	}

	public long getMaxArea() {
		long maxPointArea = -1L;
		for (int i = 0; i < values.size(); i++) {
			SimplePoint2D point = values.get(i);
			if(maxPointArea < point.getArea()) {
				maxPointArea = point.getArea();
			}
		}
		return maxPointArea;
	}

	public void redo() {
		values.clear();
		placements.clear();
	}

	public void reset(int dx, int dy, int dz) {
		setSize(dx, dy, dz);

		redo();
	}

	public int findPoint(int x, int y) {
		for (int i = 0; i < values.size(); i++) {
			SimplePoint2D point2d = values.get(i);
			if(point2d.getMinX() == x && point2d.getMinY() == y) {
				return i;
			}
		}
		return -1;
	}

	public void setMinimumAreaLimit(long minArea) {
		if(minAreaLimit != minArea) {
			this.minAreaLimit = minArea;
			filterMinimums();
		}
	}

	private void filterMinimums() {
		for (int i = 0; i < values.size(); i++) {
			SimplePoint2D p = values.get(i);

			if(p.getArea() < minAreaLimit) {
				values.flag(i);
			}
		}
		if(values.removeFlagged() > 0) {
			// keep point indexes in sync: placements refer to points by index
			updateIndexes(values);
		}
	}

	private boolean canMoveX(Point2D p, int xx) {
		if(p.getMaxX() < xx) {
			return false;
		}
		return p.getAreaAtX(xx) >= minAreaLimit;
	}

	private boolean canMoveY(Point2D p, int yy) {
		if(p.getMaxY() < yy) {
			return false;
		}
		return p.getAreaAtY(yy) >= minAreaLimit;
	}

	public long getMinAreaLimit() {
		return minAreaLimit;
	}

	public void remove(int index) {
		values.flag(index);
		values.removeFlagged();
		updateIndexes(values);
	}

	@Override
	public Iterator<Point> iterator() {
		return values.iterator();
	}
	@Override
	public void clearToSize(int dx, int dy, int dz) {
		setSize(dx, dy, dz);

		clear();
	}

	@Override
	public void clear() {
		values.clear();
		placements.clear();
		
		Point2DList initialPoints = this.initialPoints;
		if(initialPoints == null || initialPoints.isEmpty()) {
			SimplePoint2D origin = createContainerPoint();
			values.add(origin);
		} else {
			values.ensureCapacity(initialPoints.size());
			for (int i = 0; i < initialPoints.size(); i++) {
				SimplePoint2D simplePoint3D = initialPoints.get(i);
				SimplePoint2D copy = simplePoint3D.copy();
				copy.setIndex(values.size());
				values.add(copy);
			}
		}
		minAreaLimit = 0;
	}

	public long calculateUsedVolume() {
		long used = 0;
		for(int i = 0; i < placements.size(); i++) {
			Placement stackPlacement = placements.get(i);
			used += stackPlacement.getStackValue().getBox().getVolume();
		}
		return used;
	}
	
	public long calculateUsedWeight() {
		long used = 0;
		for(int i = 0; i < placements.size(); i++) {
			Placement stackPlacement = placements.get(i);
			used += stackPlacement.getStackValue().getBox().getWeight();
		}
		return used;
	}

	
	public void setPoints(List<Point> points) {
		// transform coordinates to internal representation, i.e. with support etc
		Point2DList initialPoints = prepareInitialPoints(points.size());
		
		for(Point p: points) {
			boolean yzPlane = p.getMinX() == 0; // ySupport
			boolean xzPlane = p.getMinY() == 0; // xSupport
			
			if(p.getMaxX() > containerMaxX) {
				throw new IllegalArgumentException();
			}
			if(p.getMaxY() > containerMaxY) {
				throw new IllegalArgumentException();
			}
			if(yzPlane && xzPlane) {
				initialPoints.add(new DefaultPoint2D(p.getMinX(), p.getMinY(), p.getMinZ(), p.getMaxX(), p.getMaxY(), p.getMaxZ(), containerPlacement, containerPlacement));
			} else if(xzPlane) {
				initialPoints.add(new DefaultPoint2D(p.getMinX(), p.getMinY(), p.getMinZ(), p.getMaxX(), p.getMaxY(), p.getMaxZ(), containerPlacement, null));
			} else if(yzPlane) {
				initialPoints.add(new DefaultPoint2D(p.getMinX(), p.getMinY(), p.getMinZ(), p.getMaxX(), p.getMaxY(), p.getMaxZ(), null, containerPlacement));
			} else {
				initialPoints.add(new DefaultPoint2D(p.getMinX(), p.getMinY(), p.getMinZ(), p.getMaxX(), p.getMaxY(), p.getMaxZ()));
			}
		}
		
		for(int i = 0; i < initialPoints.size(); i++) {
			initialPoints.get(i).setIndex(i);
		}
	}
	

	// set points, but limit to a specific box
	public boolean setPoints(List<Point> points, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
		// transform coordinates to internal representation, i.e. with support etc
		Point2DList initialPoints = prepareInitialPoints(points.size());
		
		for(Point p: points) {
			
			// fully above current level?
			if(p.getMinZ() > maxZ) {
				continue;
			}
			// fully below current level?
			if(p.getMaxZ() < minZ) {
				continue;
			}

			// fully to the right? 
			if(p.getMinX() > maxX) {
				continue;
			}
			// fully to the left? 
			if(p.getMaxX() < minX) {
				continue;
			}

			// fully to the rear? 
			if(p.getMinY() > maxY) {
				continue;
			}
			// fully to the front?
			if(p.getMaxY() < minY) {
				continue;
			}
			
			// TODO support calculation could be better, but it fairly good for most cases
			boolean yzPlane = p.getMinX() == 0;
			boolean xzPlane = p.getMinY() == 0;
			
			int limitedMinX = Math.max(p.getMinX(), minX);
			int limitedMinY = Math.max(p.getMinY(), minY);
			int limitedMinZ = Math.max(p.getMinZ(), minZ);
			int limitedMaxX = Math.min(p.getMaxX(), maxX);
			int limitedMaxY = Math.min(p.getMaxY(), maxY);
			int limitedMaxZ = Math.min(p.getMaxZ(), maxZ);
			
			if(yzPlane && xzPlane) {
				initialPoints.add(new DefaultPoint2D(limitedMinX, limitedMinY, limitedMinZ, limitedMaxX, limitedMaxY, limitedMaxZ, containerPlacement, containerPlacement));
			} else if(xzPlane) {
				initialPoints.add(new DefaultPoint2D(limitedMinX, limitedMinY, limitedMinZ, limitedMaxX, limitedMaxY, limitedMaxZ, containerPlacement, null));
			} else if(yzPlane) {
				initialPoints.add(new DefaultPoint2D(limitedMinX, limitedMinY, limitedMinZ, limitedMaxX, limitedMaxY, limitedMaxZ, null, containerPlacement));
			} else {
				initialPoints.add(new DefaultPoint2D(limitedMinX, limitedMinY, limitedMinZ, limitedMaxX, limitedMaxY, limitedMaxZ));
			}
		}
		
		for(int i = 0; i < initialPoints.size(); i++) {
			initialPoints.get(i).setIndex(i);
		}
		
		return !initialPoints.isEmpty();
	}

	private Point2DList prepareInitialPoints(int size) {
		if(initialPoints == null) {
			initialPoints = new Point2DList(size);
		} else {
			initialPoints.reset();
			initialPoints.ensureCapacity(size);
		}
		return initialPoints;
	}

	protected void updateIndexes(Point2DFlagList values) {
		for(int i = 0; i < values.size(); i++) {
			SimplePoint2D p = values.get(i);
			if(p.getIndex() != i) {
				p.setIndex(i);
			}
		}
	}

	public void updateMinimums(BoxStackValue stackValue, BoxItemSource filteredBoxItems) {
		boolean minArea = stackValue.getArea() == minAreaLimit;
		if(minArea) {
			setMinimumAreaLimit(filteredBoxItems.getMinArea());
		}
	}
	
	
	public void updateMinimums(BoxStackValue stackValue, BoxItemGroupSource filteredBoxItemGroups) {
		boolean minArea = stackValue.getArea() == minAreaLimit;
		if(minArea) {
			setMinimumAreaLimit(filteredBoxItemGroups.getMinArea());
		}
	}

	@Override
	public void setMinimumAreaAndVolumeLimit(long area, long volume) {
		setMinimumAreaLimit(area);
	}
}
