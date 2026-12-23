package com.github.skjolber.packing.packer.bruteforce.tree;

import java.util.Arrays;

import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptSupplier;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptedException;
import com.github.skjolber.packing.ep.points3d.DefaultPoint3D;
import com.github.skjolber.packing.packer.bruteforce.StepLimitPackagerInterruptSupplier;

/**
 * Finds out whether all the boxes fit in the container, and where. Two boxes which do not overlap are beside each other along at least one axis.
 * This search does not try positions, but chooses a rotation for each box, and for each pair of boxes the axis along which they are beside each
 * other:
 *
 * <pre>
 *   +--------+
 *   |b b c c |     a and b: beside each other along y
 *   |b b c c |     a and c: along y
 *   |a a a   |     b and c: along x, so their widths must fit together
 *   +--------+
 * </pre>
 *
 * Boxes which are all beside each other along the same axis are a row, and a choice which makes a row longer than the container is refused. When
 * every pair has an axis, the axes no longer depend on each other: along each, the boxes are put in an order, which gives their positions.
 * <p>
 * One choice stands for all the positions with the same relations. That is why this search shows quickly that boxes do not fit, where the search of
 * the positions ({@link BruteForceTreeSearch}) must try them all. The other one often finds an arrangement sooner, so it runs first, and continues
 * if this one gives up.
 * <p>
 * Only the sizes and rotations of the boxes are considered: not support, load limits, obstacles, initial points, groups or orders. If the boxes do
 * not all fit, there is no arrangement of some of them. In an arrangement every box stands on the floor or on another box.
 * <p>
 * {@link BruteForceTreeRelationAxis} has the rows and the order along an axis, and {@link BruteForceTreeRelationBound} refuses rotations by volume.
 * An instance is for one search.
 */
final class BruteForceTreeRelations {

	/** The pairs, and with them the possible choices, grow too fast for more boxes. */
	static final int MAX_BOXES = 10;

	/** The choices which count as one step of the search limit: a choice is much less work than a node of the tree. */
	static final int CHOICES_PER_STEP = 64;

	/** The choices after which the rotations are bounded by volume: most searches end sooner, and the bound takes some time to make. */
	static final long BOUND_AFTER = 2_000L;

	/** Boxes in rows which fit can always be put in order when they are this few. */
	private static final int ALWAYS_IN_ORDER = 4;

	enum FitResult {
		FITS, DOES_NOT_FIT,
		/** the search has given up */
		UNKNOWN
	}

	/** Ends a search which has made as many choices as it may. */
	private static final class ChoiceLimitReachedException extends RuntimeException {

		private static final long serialVersionUID = 1L;

		private ChoiceLimitReachedException() {
			// without a stack trace
			super(null, null, false, false);
		}
	}

	/** Counts the choices, and ends the search at its limit or when it is interrupted. */
	static final class ChoiceCounter {

		private final long limit;
		private final PackagerInterruptSupplier interrupt;
		private long count;

		ChoiceCounter(long limit, PackagerInterruptSupplier interrupt) {
			this.limit = limit;
			this.interrupt = interrupt;
		}

		void count() throws PackagerInterruptedException {
			if(count == limit) {
				throw new ChoiceLimitReachedException();
			}
			if(count % CHOICES_PER_STEP == 0 && StepLimitPackagerInterruptSupplier.step(interrupt)) {
				throw new PackagerInterruptedException();
			}
			count++;
		}
	}

	private final int[] container;
	/** per box, the rotations it can have */
	private final BoxStackValue[][] rotations;
	/** per box, the index of its current rotation */
	private final int[] chosen;
	/** per box, the closest box before it with the same rotations, or -1 */
	private final int[] previousIdentical;
	/** per box and rotation, whether a rotation before it is the same one mirrored, or null if there is none */
	private final boolean[][] mirrored;
	/**
	 * In the order they are tried. The height is last, so that every box stands on the floor or on another box: a box starts at the end of one below
	 * it, and if the two did not overlap seen from above, they would have been put beside each other along the width or the depth.
	 */
	private final BruteForceTreeRelationAxis[] axes = new BruteForceTreeRelationAxis[3];
	private final ChoiceCounter choices;

	private final long boundAfter;
	/** null until so many choices have been made */
	private BruteForceTreeRelationBound bound;

	/**
	 * @param rotations per box, the rotations which fit the container, at least one; the search is quickest with the largest box first
	 * @param maxChoices the choices after which to give up
	 */
	BruteForceTreeRelations(int containerDx, int containerDy, int containerDz, BoxStackValue[][] rotations, long maxChoices, PackagerInterruptSupplier interrupt) {
		this(containerDx, containerDy, containerDz, rotations, maxChoices, BOUND_AFTER, interrupt);
	}

	/** @param boundAfter the choices after which to bound the rotations by volume, {@link Long#MAX_VALUE} for never */
	BruteForceTreeRelations(int containerDx, int containerDy, int containerDz, BoxStackValue[][] rotations, long maxChoices, long boundAfter,
			PackagerInterruptSupplier interrupt) {
		if(rotations.length > MAX_BOXES) {
			throw new IllegalArgumentException("Expected at most " + MAX_BOXES + " boxes, found " + rotations.length);
		}
		this.container = new int[] { containerDx, containerDy, containerDz };
		this.rotations = rotations;
		this.chosen = new int[rotations.length];
		this.choices = new ChoiceCounter(maxChoices, interrupt);
		this.boundAfter = boundAfter;
		for (int axis = 0; axis < axes.length; axis++) {
			axes[axis] = new BruteForceTreeRelationAxis(container[axis], rotations.length, choices);
		}
		this.previousIdentical = new int[rotations.length];
		for (int box = 0; box < rotations.length; box++) {
			previousIdentical[box] = findPreviousIdentical(box);
		}
		int[] counts = new int[rotations.length];
		Arrays.fill(counts, 1);
		this.mirrored = BruteForceTreeSymmetry.mirrored(counts, rotations, containerDx, containerDy, containerDz, true);
	}

	private int findPreviousIdentical(int box) {
		// the first box is left out, since it does not try its mirrored rotations
		for (int previous = box - 1; previous > 0; previous--) {
			if(isIdentical(rotations[box], rotations[previous])) {
				return previous;
			}
		}
		return -1;
	}

	/** @return whether the boxes have rotations of the same sizes, in any order: they can be of different box items */
	private static boolean isIdentical(BoxStackValue[] box, BoxStackValue[] other) {
		return box == other || containsAll(box, other) && containsAll(other, box);
	}

	private static boolean containsAll(BoxStackValue[] rotations, BoxStackValue[] others) {
		return Arrays.stream(others).allMatch(other -> Arrays.stream(rotations)
				.anyMatch(rotation -> rotation.getDx() == other.getDx() && rotation.getDy() == other.getDy() && rotation.getDz() == other.getDz()));
	}

	/** @return whether all the boxes fit; if they do, their positions are available */
	FitResult search() throws PackagerInterruptedException {
		try {
			return chooseRotation(0) ? FitResult.FITS : FitResult.DOES_NOT_FIT;
		} catch (ChoiceLimitReachedException e) {
			return FitResult.UNKNOWN;
		}
	}

	/**
	 * Choose the rotation of the box, then its relations to the boxes before it, then go on with the next box.
	 *
	 * @return whether that leads to an arrangement of all boxes
	 */
	private boolean chooseRotation(int box) throws PackagerInterruptedException {
		if(box == rotations.length) {
			return true;
		}
		for (int rotation = 0; rotation < rotations[box].length; rotation++) {
			if(isRepeated(box, rotation)) {
				continue;
			}
			choices.count();
			if(bound == null && choices.count > boundAfter) {
				startBound(box);
			}
			if(isHopeless()) {
				return false;
			}
			if(bound != null && !bound.choose(box, rotation)) {
				continue;
			}
			chosen[box] = rotation;
			for (int axis = 0; axis < axes.length; axis++) {
				axes[axis].add(box, BruteForceTreeSymmetry.side(rotations[box][rotation], axis));
			}
			if(chooseAxis(box, 0)) {
				return true;
			}
		}
		return false;
	}

	/** @return whether the arrangements with this rotation are those with another one, mirrored or with identical boxes exchanged */
	private boolean isRepeated(int box, int rotation) {
		if(box == 0) {
			return mirrored != null && mirrored[0][rotation];
		}
		// identical boxes can change places, so their rotations are only tried in ascending order
		int previous = previousIdentical[box];
		if(previous == -1) {
			return false;
		}
		BoxStackValue size = rotations[box][rotation];
		BoxStackValue previousSize = rotations[previous][chosen[previous]];
		if(size.getDx() != previousSize.getDx()) {
			return size.getDx() < previousSize.getDx();
		}
		if(size.getDy() != previousSize.getDy()) {
			return size.getDy() < previousSize.getDy();
		}
		return size.getDz() < previousSize.getDz();
	}

	private void startBound(int box) {
		bound = new BruteForceTreeRelationBound(container, rotations);
		for (int before = 0; before < box; before++) {
			bound.choose(before, chosen[before]);
		}
	}

	/** @return whether the bound has shown that the boxes do not fit in any rotations, so the search can end */
	private boolean isHopeless() {
		return bound != null && bound.isExceeded();
	}

	/**
	 * Choose the axis along which the box is beside the earlier one, then go on with the next earlier box.
	 *
	 * @return whether that leads to an arrangement of all boxes
	 */
	private boolean chooseAxis(int box, int earlier) throws PackagerInterruptedException {
		if(earlier == box) {
			return putInOrder(box) && chooseRotation(box + 1);
		}
		for (BruteForceTreeRelationAxis axis : axes) {
			if(isHopeless()) {
				return false;
			}
			if(axis.isRoomFor(box, earlier)) {
				choices.count();
				if(axis.putBeside(box, earlier) && chooseAxis(box, earlier + 1)) {
					return true;
				}
				axis.separate(box, earlier);
			}
		}
		return false;
	}

	/** @return whether the boxes up to this one can be put in order along each axis; after the last box, that gives the positions */
	private boolean putInOrder(int box) throws PackagerInterruptedException {
		boolean last = box == rotations.length - 1;
		if(!last && box < ALWAYS_IN_ORDER) {
			return true;
		}
		for (BruteForceTreeRelationAxis axis : axes) {
			// if the box is beside no other along the axis, the order found before still holds
			if((last || axis.isBesideAny(box)) && !axis.putInOrder(box + 1)) {
				return false;
			}
		}
		return true;
	}

	/** @return the index of the rotation of the box, if all the boxes fit */
	int getRotation(int box) {
		return chosen[box];
	}

	/** @return where the box is, if all the boxes fit */
	DefaultPoint3D getPoint(int box) {
		return new DefaultPoint3D(axes[0].getStart(box), axes[1].getStart(box), axes[2].getStart(box),
				axes[0].getEnd(box) - 1, axes[1].getEnd(box) - 1, axes[2].getEnd(box) - 1);
	}

	/** @return the choices made: rotations, axes, and boxes put in order */
	long getChoices() {
		return choices.count;
	}
}
