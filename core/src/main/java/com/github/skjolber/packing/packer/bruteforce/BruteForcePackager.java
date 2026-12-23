package com.github.skjolber.packing.packer.bruteforce;

import java.util.ArrayList;
import java.util.List;
import com.github.skjolber.packing.api.Placement;
import java.util.Objects;

import org.eclipse.collections.api.iterator.IntIterator;

import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxItemGroup;
import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.Order;
import com.github.skjolber.packing.api.Stack;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptSupplier;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptedException;
import com.github.skjolber.packing.api.packager.BoxItemGroupComparator;
import com.github.skjolber.packing.api.packager.IntermediatePackagerResult;
import com.github.skjolber.packing.api.packager.IntermediatePackagerResultComparator;
import com.github.skjolber.packing.api.packager.strategy.ContainerPackingStrategyFactory;
import com.github.skjolber.packing.api.point.Point;
import com.github.skjolber.packing.ep.points3d.DefaultPointCalculator3D;
import com.github.skjolber.packing.iterator.BoxItemGroupPermutationRotationIterator;
import com.github.skjolber.packing.iterator.BoxItemPermutationRotationIterator;
import com.github.skjolber.packing.iterator.DefaultBoxItemGroupPermutationRotationIterator;
import com.github.skjolber.packing.iterator.DefaultBoxItemPermutationRotationIterator;
import com.github.skjolber.packing.iterator.FilteredReversedBoxItemPermutationRotationIterator;
import com.github.skjolber.packing.packer.bruteforce.FastBruteForcePackager.FastBruteForceBoxStackValuePointComparator;
import com.github.skjolber.packing.packer.bruteforce.tree.BruteForceTreeSearch;
import com.github.skjolber.packing.packer.bruteforce.tree.BruteForceTreeTables;
import com.github.skjolber.packing.packer.util.LoadPlacementUtility;

/**
 * Packs each container by trying every box permutation, rotation and point exhaustively.
 * <br>
 * <br>
 * Note: the search is exhaustive, so the feasible number of boxes of different sizes is limited (roughly 10 per container);
 * many identical boxes are fine, as the search is iterative and skips equivalent permutations and rotations.
 * <br>
 * <br>
 * Thread-safe implementation. Packing works on copies of the input boxes and containers; it only assigns global indexes
 * to box items which have none (see {@code BoxItem.getGlobalIndex()}), so assign them before packing the same box items concurrently.
 */

public class BruteForcePackager extends AbstractBruteForcePackager {

	protected final BruteForcePointIteratorFilter pointFilter;
	
	// assumes packaging of a reversed permutation is the same as the permutation. Not recommended if using a pointFilter.
	protected final boolean filterReversePermutations;

	@FunctionalInterface
	public interface BruteForcePointIteratorFilter {

		/**
		 * Get points for the stack value.Intended to guide the brute force search for a solution.
		 *
		 * Implementations must return only indexes to points which can hold the target {@linkplain BoxStackValue}.
		 *
		 * @param points the available points
		 * @param stackValue the value to place
		 * @return an iterator over point indexes
		 */
		IntIterator getPoints(DefaultPointCalculator3D points, BoxStackValue stackValue);
	}

	@FunctionalInterface
	public interface BruteForcePointLimit {

		/**
		 * Return the number of promising fitting points to explore for this
		 * placement step. Returning zero prunes the step.
		 */
		int getPointLimit(DefaultPointCalculator3D points, BoxStackValue stackValue);
	}

	/** A point limit which always returns the same positive number. */
	public static record FixedPointLimit(int pointLimit) implements BruteForcePointLimit {

		public FixedPointLimit {
			if(pointLimit < 1) {
				throw new IllegalArgumentException("Expected a positive point limit");
			}
		}

		@Override
		public int getPointLimit(DefaultPointCalculator3D points, BoxStackValue stackValue) {
			return pointLimit;
		}
	}

	/** A point limit which retains every current point. */
	public static class AllPointLimit implements BruteForcePointLimit {

		@Override
		public int getPointLimit(DefaultPointCalculator3D points, BoxStackValue stackValue) {
			return points.size();
		}
	}

	public static class DefaultPointFilter implements BruteForcePointIteratorFilter {

		@Override
		public IntIterator getPoints(DefaultPointCalculator3D pointCalculator, BoxStackValue stackValue) {
			return new IntIterator() {
				private int index;
				private int next = -1;

				@Override
				public boolean hasNext() {
					while(next == -1 && index < pointCalculator.size()) {
						int candidate = index++;
						if(pointCalculator.get(candidate).fits3D(stackValue)) {
							next = candidate;
						}
					}
					return next != -1;
				}

				@Override
				public int next() {
					if(!hasNext()) {
						return -1;
					}
					int result = next;
					next = -1;
					return result;
				}
			};
		}
	}

	/**
	 * Returns fitting points ordered by how closely their available volume and,
	 * then, footprint area match the box being placed. This is a search-order
	 * heuristic only: it does not discard any fitting points.
	 */
	public static class ClosestVolumeAndAreaPointFilter implements BruteForcePointIteratorFilter {

		@Override
		public IntIterator getPoints(DefaultPointCalculator3D pointCalculator, BoxStackValue stackValue) {
			int[] indexes = new int[pointCalculator.size()];
			int count = 0;
			for(int i = 0; i < pointCalculator.size(); i++) {
				if(pointCalculator.get(i).fits3D(stackValue)) {
					indexes[count++] = i;
				}
			}

			sort(pointCalculator, stackValue, indexes, 0, count - 1);
			int resultCount = count;
			return new IntIterator() {
				private int offset;

				@Override
				public boolean hasNext() {
					return offset < resultCount;
				}

				@Override
				public int next() {
					return hasNext() ? indexes[offset++] : -1;
				}
			};
		}

		private void sort(DefaultPointCalculator3D pointCalculator, BoxStackValue stackValue, int[] indexes, int low, int high) {
			while(low < high) {
				int pivot = indexes[(low + high) >>> 1];
				int left = low;
				int right = high;
				while(left <= right) {
					while(compare(pointCalculator, stackValue, indexes[left], pivot) < 0) {
						left++;
					}
					while(compare(pointCalculator, stackValue, indexes[right], pivot) > 0) {
						right--;
					}
					if(left <= right) {
						int value = indexes[left];
						indexes[left++] = indexes[right];
						indexes[right--] = value;
					}
				}
				if(right - low < high - left) {
					if(low < right) {
						sort(pointCalculator, stackValue, indexes, low, right);
					}
					low = left;
				} else {
					if(left < high) {
						sort(pointCalculator, stackValue, indexes, left, high);
					}
					high = right;
				}
			}
		}

		private int compare(DefaultPointCalculator3D pointCalculator, BoxStackValue stackValue, int leftIndex, int rightIndex) {
			Point left = pointCalculator.get(leftIndex);
			Point right = pointCalculator.get(rightIndex);

			int result = Long.compare(distance(left.getVolume(), stackValue.getVolume()), distance(right.getVolume(), stackValue.getVolume()));
			if(result != 0) {
				return result;
			}
			result = Long.compare(distance(left.getArea(), stackValue.getArea()), distance(right.getArea(), stackValue.getArea()));
			if(result != 0) {
				return result;
			}
			return Integer.compare(leftIndex, rightIndex);
		}

		private long distance(long left, long right) {
			return left >= right ? left - right : right - left;
		}
	}

	/**
	 * Selects and orders the best fitting point indexes without changing the
	 * point calculator. A supplied candidate filter is applied before ranking.
	 */
	public static class MostPromisingPointFilter implements BruteForcePointIteratorFilter {

		private static final IntIterator EMPTY = new IntIterator() {
			@Override
			public boolean hasNext() {
				return false;
			}

			@Override
			public int next() {
				return -1;
			}
		};

		private final BruteForcePointLimit pointLimit;
		private final FastBruteForceBoxStackValuePointComparator pointComparator;
		private final BruteForcePointIteratorFilter candidateFilter;

		/** Select fitting points using the standard fast brute-force ranking. */
		public MostPromisingPointFilter(BruteForcePointLimit pointLimit) {
			this(pointLimit, FastBruteForcePackager.DEFAULT_POINT_COMPARATOR, null);
		}

		public MostPromisingPointFilter(int pointLimit, FastBruteForceBoxStackValuePointComparator pointComparator) {
			this(new FixedPointLimit(pointLimit), pointComparator, null);
		}

		/**
		 * Select fitting points using the standard fast brute-force ranking after
		 * applying the supplied candidate filter.
		 */
		public MostPromisingPointFilter(BruteForcePointLimit pointLimit, BruteForcePointIteratorFilter candidateFilter) {
			this(pointLimit, FastBruteForcePackager.DEFAULT_POINT_COMPARATOR, candidateFilter);
		}

		public MostPromisingPointFilter(BruteForcePointLimit pointLimit, FastBruteForceBoxStackValuePointComparator pointComparator,
				BruteForcePointIteratorFilter candidateFilter) {
			this.pointLimit = Objects.requireNonNull(pointLimit);
			this.pointComparator = Objects.requireNonNull(pointComparator);
			this.candidateFilter = candidateFilter;
		}

		@Override
		public IntIterator getPoints(DefaultPointCalculator3D pointCalculator, BoxStackValue stackValue) {
			int pointLimit = this.pointLimit.getPointLimit(pointCalculator, stackValue);
			if(pointLimit <= 0) {
				return EMPTY;
			}
			if(pointLimit >= pointCalculator.size()) {
				return candidateFilter != null ? candidateFilter.getPoints(pointCalculator, stackValue)
						: DEFAULT_POINT_FILTER.getPoints(pointCalculator, stackValue);
			}

			int[] indexes = new int[pointLimit];
			int count = candidateFilter == null
					? selectAllFittingPoints(pointCalculator, stackValue, indexes, pointLimit)
					: selectFilteredPoints(pointCalculator, stackValue, indexes, pointLimit);
			return new SelectedPointIterator(indexes, count);
		}

		private int selectAllFittingPoints(DefaultPointCalculator3D pointCalculator, BoxStackValue stackValue, int[] indexes, int pointLimit) {
			int count = 0;
			for(int i = 0; i < pointCalculator.size(); i++) {
				if(pointCalculator.get(i).fits3D(stackValue)) {
					count = insert(pointCalculator, stackValue, indexes, count, i, pointLimit);
				}
			}
			return count;
		}

		private int selectFilteredPoints(DefaultPointCalculator3D pointCalculator, BoxStackValue stackValue, int[] indexes, int pointLimit) {
			int count = 0;
			IntIterator iterator = candidateFilter.getPoints(pointCalculator, stackValue);
			while(iterator.hasNext()) {
				int index = iterator.next();
				if(index >= 0 && index < pointCalculator.size() && pointCalculator.get(index).fits3D(stackValue)) {
					count = insert(pointCalculator, stackValue, indexes, count, index, pointLimit);
				}
			}
			return count;
		}

		private int insert(DefaultPointCalculator3D pointCalculator, BoxStackValue stackValue, int[] indexes, int count, int candidateIndex, int pointLimit) {
			for(int i = 0; i < count; i++) {
				if(indexes[i] == candidateIndex) {
					return count;
				}
			}

			Point candidate = pointCalculator.get(candidateIndex);
			int insertionIndex = count;
			while(insertionIndex > 0 && pointComparator.compare(stackValue, pointCalculator.get(indexes[insertionIndex - 1]), candidate) > 0) {
				insertionIndex--;
			}
			if(insertionIndex == pointLimit) {
				return count;
			}

			int newCount = Math.min(count + 1, pointLimit);
			int moveCount = newCount - insertionIndex - 1;
			if(moveCount > 0) {
				System.arraycopy(indexes, insertionIndex, indexes, insertionIndex + 1, moveCount);
			}
			indexes[insertionIndex] = candidateIndex;
			return newCount;
		}
	}

	private static class SelectedPointIterator implements IntIterator {

		private final int[] indexes;
		private final int count;
		private int offset;

		private SelectedPointIterator(int[] indexes, int count) {
			this.indexes = indexes;
			this.count = count;
		}

		@Override
		public boolean hasNext() {
			return offset < count;
		}

		@Override
		public int next() {
			return hasNext() ? indexes[offset++] : -1;
		}
	}

	protected static final BruteForcePointIteratorFilter DEFAULT_POINT_FILTER = new DefaultPointFilter();

	public static Builder newBuilder() {
		return new Builder();
	}

	public static class Builder {

		protected IntermediatePackagerResultComparator comparator;
		protected BruteForcePointIteratorFilter pointFilter;
		protected boolean filterReversePermutations = false;
		protected boolean treeSearch = true;
		protected int treeSearchMinBoxes = DEFAULT_TREE_SEARCH_MIN_BOXES;

		/**
		 * Search the box orders of a container as one tree where that gives the result of the loop over the permutations: every prefix of boxes is placed
		 * once and the tree prunes with bounds, see {@link BruteForceTreeSearch}. On by default.
		 *
		 * @param treeSearch false to search with the loop only
		 * @return this builder
		 */
		public Builder withTreeSearch(boolean treeSearch) {
			this.treeSearch = treeSearch;
			return this;
		}

		/**
		 * @param minBoxes the fewest boxes of a container for the tree search (default {@value AbstractBruteForcePackager#DEFAULT_TREE_SEARCH_MIN_BOXES})
		 * @return this builder
		 */
		public Builder withTreeSearchMinBoxes(int minBoxes) {
			this.treeSearchMinBoxes = minBoxes;
			return this;
		}

		protected long maxSteps = Long.MAX_VALUE;

		/**
		 * Limit the work of each packaging operation, as a deadline which does not depend on the speed of the machine. See
		 * {@link AbstractBruteForcePackager#setMaxSteps(long)}.
		 *
		 * @param maxSteps the most steps, at least one (default no limit)
		 * @return this builder
		 */
		public Builder withMaxSteps(long maxSteps) {
			if(maxSteps < 1L) {
				throw new IllegalArgumentException("Expected one or more steps, got " + maxSteps);
			}
			this.maxSteps = maxSteps;
			return this;
		}

		protected boolean treeSearchAnyBest = true;

		/**
		 * Let the tree search return any arrangement of the best value (load volume, then weight, then boxes), not the one the loop over the
		 * permutations returns among equally good ones: the search ends at the first arrangement which places all boxes, tries the largest boxes first
		 * even when all boxes fit, and does not expand prefixes which can at most tie the best. On by default; false for the loop's arrangement among
		 * equally good ones (the first order's, its first rotations and positions).
		 *
		 * @param anyBest true for any arrangement of the best value
		 * @return this builder
		 */
		public Builder withTreeSearchAnyBest(boolean anyBest) {
			this.treeSearchAnyBest = anyBest;
			return this;
		}

		protected boolean relationSearch = true;

		/**
		 * Let the tree search decide whether all boxes fit from which boxes are beside each other along which axis, rather than from their positions,
		 * where an arrangement of some of the boxes is of no use (a single container, or the last one): this shows much sooner that boxes do not
		 * fit. It applies to up to 10 boxes, and only where nothing but their sizes and rotations matters. On by default, for any arrangement of the best value
		 * (see {@link #withTreeSearchAnyBest(boolean)}).
		 *
		 * @param relationSearch false to search the positions only
		 * @return this builder
		 */
		public Builder withRelationSearch(boolean relationSearch) {
			this.relationSearch = relationSearch;
			return this;
		}

		protected ContainerPackingStrategyFactory containerPackingStrategyFactory;
		
		public Builder withIntermediatePackagerResultComparator(IntermediatePackagerResultComparator comparator) {
			this.comparator = comparator;
			return this;
		}
		
		protected BoxItemGroupComparator boxItemGroupComparator;
		protected boolean requireFullSupport;

		/**
		 * Place boxes only where they rest completely on the floor or on the boxes below: at the free points, and
		 * shifted from a free point onto the corner of a box below (as the plain packager's full support). Boxes do not
		 * rest on obstacles.
		 *
		 * @param requireFullSupport true to require full support
		 * @return this builder
		 */
		public Builder withRequireFullSupport(boolean requireFullSupport) {
			this.requireFullSupport = requireFullSupport;
			return this;
		}

		/**
		 * Set the comparator which picks the order of box item groups with the same container priority and extraction
		 * order (by default the largest group first, like the plain packager).
		 *
		 * @param comparator box item group comparator
		 * @return this builder
		 */
		public Builder withBoxItemGroupComparator(BoxItemGroupComparator comparator) {
			this.boxItemGroupComparator = comparator;
			return this;
		}

		/**
		 * Set the factory which selects the container packing strategy: which containers to use, and in which order.
		 * By default, cost-aware packing is used when the containers have costs, otherwise the first container
		 * (in preference order) which holds the boxes.
		 *
		 * @param factory container packing strategy factory
		 * @return this builder
		 */
		public Builder withContainerPackingStrategyFactory(ContainerPackingStrategyFactory factory) {
			this.containerPackingStrategyFactory = Objects.requireNonNull(factory);
			return this;
		}

		public Builder withPointFilter(BruteForcePointIteratorFilter pointFilter) {
			this.pointFilter = pointFilter;
			return this;
		}

		/** @return the packager to configure: a subclass's builder makes its own */
		protected BruteForcePackager newPackager(IntermediatePackagerResultComparator comparator, BruteForcePointIteratorFilter pointFilter, boolean filterReversePermutations) {
			return new BruteForcePackager(comparator, pointFilter, filterReversePermutations);
		}

		public BruteForcePackager build() {
			if(comparator == null) {
				comparator = new BruteForceIntermediatePackagerResultComparator();
			}
			BruteForcePackager packager = newPackager(comparator, pointFilter, filterReversePermutations);
			packager.setTreeSearch(treeSearch);
			packager.setTreeSearchMinBoxes(treeSearchMinBoxes);
			packager.setTreeSearchAnyBest(treeSearchAnyBest);
			packager.setMaxSteps(maxSteps);
			packager.setRelationSearch(relationSearch);
			if(containerPackingStrategyFactory != null) {
				packager.setContainerPackingStrategyFactory(containerPackingStrategyFactory);
			}
			if(boxItemGroupComparator != null) {
				packager.setBoxItemGroupComparator(boxItemGroupComparator);
			}
			packager.setRequireFullSupport(requireFullSupport);
			return packager;
		}
		
		/**
		 * Whether to skip permutations whose reverse has already been searched. A permutation and its reverse produce
		 * equally good complete packings, but possibly different partial packings (a permutation places a prefix of its
		 * boxes), so the skip is only applied when an unplaceable box aborts the attempt, i.e. when packing into a
		 * single container.
		 *
		 * @param filterReversePermutations true to skip reverse-equivalent permutations
		 * @return this builder
		 */
		public Builder withSkipReversePermutations(boolean filterReversePermutations) {
			this.filterReversePermutations = filterReversePermutations;
			return this;
		}
	}
	
	private class BruteForceSession extends AbstractSingleThreadedBruteForceBoxItemSession {

		protected final PointCalculator3DStack pointCalculator;
		
		public BruteForceSession(List<BoxItem> boxItems, List<ContainerItem> containers,
				int containerCount, BoxItemPermutationRotationIterator[] containerIterators, PackagerInterruptSupplier interrupt) {
			super(boxItems, containers, containerCount, containerIterators, interrupt, hasLoadLimits(boxItems));
			
			this.pointCalculator =  new PointCalculator3DStack(getMaxIteratorLength() + 1);
			this.pointCalculator.reset(1, 1, 1);
		}

		private BruteForceSession(BruteForceSession source) {
			super(source, source.load);
			this.pointCalculator = new PointCalculator3DStack(getMaxIteratorLength() + 1);
			this.pointCalculator.reset(1, 1, 1);
		}

		@Override
		protected BruteForceSession fresh(List<ContainerItem> containers, int containerCount) {
			return createBoxItemSession(copyInitialBoxItems(), containers, containerCount, interrupt);
		}

		@Override
		public BruteForceSession fork() {
			return new BruteForceSession(this);
		}

		@Override
		public BruteForceIntermediatePackagerResult attempt(int i, IntermediatePackagerResult best, boolean abortOnAnyBoxTooBig) throws PackagerInterruptedException {
			if(containerIterators[i].length() == 0) {
				return null;
			}
			BoxItemPermutationRotationIterator iterator = containerIterators[i];
			// a previous attempt left the iterator at its last permutation and rotations
			iterator.reset();
			
			if(filterReversePermutations && reverseSymmetric && abortOnAnyBoxTooBig && !isOrdered()) {
				iterator = new FilteredReversedBoxItemPermutationRotationIterator(iterator);
			}
			if(order == Order.CHRONOLOGICAL_ALLOW_SKIPPING) {
				return packInOrderSkipping(pointCalculator, stackPlacements, stackPlacementCount, packagerContainerItems.getContainerItem(i), i, iterator, interrupt, pointFilter, null, getMaxContainerPriority(iterator), best);
			}
			if(order != Order.NONE) {
				return packInOrder(pointCalculator, stackPlacements, stackPlacementCount, packagerContainerItems.getContainerItem(i), i, iterator, interrupt, pointFilter, best, getLimit(containerIterators[i]));
			}
			// a caller which gives up on a box which does not fit has no use for an arrangement of the others
			pointCalculator.getSearchFrames().allOrNothing = relationSearch && abortOnAnyBoxTooBig;
			return packContainer(pointCalculator, stackPlacements, stackPlacementCount, packagerContainerItems.getContainerItem(i), i, iterator, interrupt, best, getLimit(containerIterators[i]));
		}
		
	}
	
	private class BruteForceGroupSession extends AbstractSingleThreadedBruteForceBoxItemGroupSession {

		protected final PointCalculator3DStack pointCalculator;
		/** the tree search's tables, reused over the group orders */
		private final BruteForceTreeTables[] tables = new BruteForceTreeTables[1];

		public BruteForceGroupSession(List<BoxItem> boxItems, List<BoxItemGroup> boxItemGroups, 
				List<ContainerItem> containers, int containerCount,
				BoxItemGroupPermutationRotationIterator[] containerIterators, PackagerInterruptSupplier interrupt) {
			super(boxItems, boxItemGroups, containers, containerCount, containerIterators, interrupt, hasLoadLimits(boxItems));
			
			this.pointCalculator =  new PointCalculator3DStack(getMaxIteratorLength() + 1);
			this.pointCalculator.reset(1, 1, 1);
		}

		private BruteForceGroupSession(BruteForceGroupSession source) {
			super(source, source.load);
			this.pointCalculator = new PointCalculator3DStack(getMaxIteratorLength() + 1);
			this.pointCalculator.reset(1, 1, 1);
		}

		@Override
		protected BruteForceGroupSession fresh(List<ContainerItem> containers, int containerCount) {
			return createBoxItemGroupSession(copyBoxItemGroups(initialBoxItemGroups), containers, containerCount, interrupt);
		}

		@Override
		public BruteForceGroupSession fork() {
			return new BruteForceGroupSession(this);
		}

		
		@Override
		protected BruteForceIntermediatePackagerResult packGroupOrder(int containerIndex, DefaultBoxItemGroupPermutationRotationIterator iterator, int[] groupOrder,
				IntermediatePackagerResult best) throws PackagerInterruptedException {
			return BruteForcePackager.this.pack(pointCalculator, stackPlacements, stackPlacementCount, packagerContainerItems.getContainerItem(containerIndex), containerIndex, iterator, interrupt, pointFilter, best,
					Integer.MAX_VALUE, tables);
		}

		@Override
		protected IntermediatePackagerResultComparator getIntermediatePackagerResultComparator() {
			return intermediatePackagerResultComparator;
		}

		@Override
		public BruteForceIntermediatePackagerResult attempt(int i, IntermediatePackagerResult best, boolean abortOnAnyBoxTooBig) throws PackagerInterruptedException {
			if(containerIterators[i].length() == 0) {
				return null;
			}
			if(isGroupOrderSearch()) {
				return attemptGroupOrders(i, best);
			}
			BoxItemGroup[] iteratorGroups = containerIterators[i].getBoxItemGroups();
			// when skipping, the first group may be skipped
			if(order != Order.CHRONOLOGICAL_ALLOW_SKIPPING && !canLoadNextGroup(iteratorGroups)) {
				return null;
			}
			BoxItemPermutationRotationIterator iterator = containerIterators[i];
			// a previous attempt left the iterator at its last permutation and rotations
			iterator.reset();
			
			if(filterReversePermutations && reverseSymmetric && abortOnAnyBoxTooBig && order == Order.NONE) {
				iterator = new FilteredReversedBoxItemPermutationRotationIterator(iterator);
			}
			if(order == Order.CHRONOLOGICAL_ALLOW_SKIPPING) {
				// groups are skipped whole
				return packInOrderSkipping(pointCalculator, stackPlacements, stackPlacementCount, packagerContainerItems.getContainerItem(i), i, iterator, interrupt, pointFilter,
						getGroupSkipEnds(iteratorGroups, iterator.length()), getMaxContainerPriority(iterator), best);
			}
			if(order != Order.NONE) {
				return truncateToGroup(packInOrder(pointCalculator, stackPlacements, stackPlacementCount, packagerContainerItems.getContainerItem(i), i, iterator, interrupt, pointFilter, best, Integer.MAX_VALUE), iteratorGroups);
			}
			return truncateToGroup(BruteForcePackager.this.pack(pointCalculator, stackPlacements, stackPlacementCount, packagerContainerItems.getContainerItem(i), i, iterator, interrupt, pointFilter, best), iteratorGroups);
		}

	}

	/**
	 * Pack the boxes of the iterator into one container, box order {@link Order#NONE}: {@link #pack} with this packager's point filter. A subclass can
	 * search the container another way (as an accelerated packager does).
	 *
	 * @param best the best result so far, or null
	 * @param limit see {@link #pack}
	 */
	protected BruteForceIntermediatePackagerResult packContainer(PointCalculator3DStack pointCalculator, Placement[] stackPlacements, int stackPlacementCount, ContainerItem containerItem,
			int containerIndex, BoxItemPermutationRotationIterator iterator, PackagerInterruptSupplier interrupt, IntermediatePackagerResult best, int limit) throws PackagerInterruptedException {
		return pack(pointCalculator, stackPlacements, stackPlacementCount, containerItem, containerIndex, iterator, interrupt, pointFilter, best, limit);
	}

	private boolean relationSearch = true;

	/** @param relationSearch see {@link Builder#withRelationSearch(boolean)} */
	public void setRelationSearch(boolean relationSearch) {
		this.relationSearch = relationSearch;
	}

	public BruteForcePackager(IntermediatePackagerResultComparator comparator, boolean filterReversePermutations) {
		this(comparator, null, filterReversePermutations);
	}

	public BruteForcePackager(IntermediatePackagerResultComparator comparator, BruteForcePointIteratorFilter pointFilter, boolean filterReversePermutations) {
		super(comparator);
		this.pointFilter = pointFilter;
		this.filterReversePermutations = filterReversePermutations;
	}

	@Override
	protected BruteForceGroupSession createBoxItemGroupSession(List<BoxItemGroup> itemGroups, List<ContainerItem> containers,
			int containerCount, PackagerInterruptSupplier interrupt) {
		DefaultBoxItemGroupPermutationRotationIterator[] containerIterators = new DefaultBoxItemGroupPermutationRotationIterator[containers.size()];

		for (int i = 0; i < containers.size(); i++) {
			ContainerItem containerItem = containers.get(i);
			Container container = containerItem.getContainer();

			containerIterators[i] = DefaultBoxItemGroupPermutationRotationIterator
					.newBuilder()
					.withLoadSize(container.getLoadDx(), container.getLoadDy(), container.getLoadDz())
					.withBoxItemGroups(itemGroups)
					.withMaxLoadWeight(container.getMaxLoadWeight())
					.build();
		}
		
		List<BoxItem> boxItems = new ArrayList<>();
		for (BoxItemGroup boxItemGroup : itemGroups) {
			boxItems.addAll(boxItemGroup.getItems());
		}
		return new BruteForceGroupSession(boxItems, itemGroups, containers, containerCount, containerIterators, interrupt);
	}

	@Override
	protected BruteForceSession createBoxItemSession(List<BoxItem> boxItems, List<ContainerItem> containers,
			int containerCount, PackagerInterruptSupplier interrupt) {
		BoxItemPermutationRotationIterator[] containerIterators = new DefaultBoxItemPermutationRotationIterator[containers.size()];

		for (int i = 0; i < containers.size(); i++) {
			ContainerItem containerItem = containers.get(i);
			Container container = containerItem.getContainer();

			containerIterators[i] = DefaultBoxItemPermutationRotationIterator
					.newBuilder()
					.withLoadSize(container.getLoadDx(), container.getLoadDy(), container.getLoadDz())
					.withBoxItems(boxItems)
					.withMaxLoadWeight(container.getMaxLoadWeight())
					.build();
		}
		
		return new BruteForceSession(boxItems, containers, containerCount, containerIterators, interrupt);
	}


}
