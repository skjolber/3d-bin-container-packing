package com.github.skjolber.packing.packer.bruteforce.tree;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptSupplier;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptedException;
import com.github.skjolber.packing.ep.points3d.DefaultPoint3D;
import com.github.skjolber.packing.ep.points3d.SimplePoint3D;
import com.github.skjolber.packing.packer.bruteforce.StepLimitPackagerInterruptSupplier;
import com.github.skjolber.packing.packer.bruteforce.tree.BruteForceTreeRelationBox.Rotation;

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
 * The work is divided between {@link BruteForceTreeRelationBox}, the boxes and their rotations, {@link BruteForceTreeRelationAxis}, the rows and the
 * order along an axis, and {@link BruteForceTreeRelationBound}, which refuses rotations by volume. An instance is for one search.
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

	enum Answer {
		FITS, DOES_NOT_FIT,
		/** the search has given up */
		UNKNOWN
	}

	/** @param rotation the index of the rotation among those the box was given with */
	record Position(int rotation, SimplePoint3D point) {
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
	/** the boxes, the largest first */
	private final List<BruteForceTreeRelationBox> boxes = new ArrayList<>();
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
	 * @param rotations per box, the rotations it can have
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
		this.choices = new ChoiceCounter(maxChoices, interrupt);
		this.boundAfter = boundAfter;
		for (int axis = 0; axis < axes.length; axis++) {
			axes[axis] = new BruteForceTreeRelationAxis(container[axis], rotations.length, choices);
		}
		for (int i = 0; i < rotations.length; i++) {
			boxes.add(new BruteForceTreeRelationBox(i, rotations[i], containerDx, containerDy, containerDz));
		}
		boxes.sort(Comparator.comparing((BruteForceTreeRelationBox box) -> box.volume).reversed());
		linkIdentical();
		if(!boxes.isEmpty()) {
			skipMirrored();
		}
	}

	/** Identical boxes can change places, so they are only tried with their rotations in ascending order. */
	private void linkIdentical() {
		// the first box is left out, since it does not try its mirrored rotations
		for (int i = 2; i < boxes.size(); i++) {
			for (int j = 1; j < i; j++) {
				if(boxes.get(i).isIdentical(boxes.get(j))) {
					boxes.get(i).previousIdentical = boxes.get(j);
				}
			}
		}
	}

	/** Leave out the rotations of the first box which only mirror the arrangements with another one. */
	private void skipMirrored() {
		int[] counts = new int[boxes.size()];
		Arrays.fill(counts, 1);
		BoxStackValue[][] rotations = boxes.stream().map(box -> box.rotations.stream().map(Rotation::value).toArray(BoxStackValue[]::new)).toArray(BoxStackValue[][]::new);
		boolean[][] mirrored = BruteForceTreeSymmetry.mirrored(counts, rotations, container[0], container[1], container[2], true);
		if(mirrored != null) {
			List<Rotation> ofFirst = boxes.get(0).rotations;
			for (int i = ofFirst.size() - 1; i >= 0; i--) {
				if(mirrored[0][i]) {
					ofFirst.remove(i);
				}
			}
		}
	}

	/** @return whether all the boxes fit; if they do, their positions are available */
	Answer search() throws PackagerInterruptedException {
		if(!isRoomForVolume()) {
			return Answer.DOES_NOT_FIT;
		}
		try {
			if(!chooseRotation(0)) {
				return Answer.DOES_NOT_FIT;
			}
		} catch (ChoiceLimitReachedException e) {
			return Answer.UNKNOWN;
		}
		return Answer.FITS;
	}

	private boolean isRoomForVolume() {
		BigInteger volume = BigInteger.ZERO;
		for (BruteForceTreeRelationBox box : boxes) {
			if(box.rotations.isEmpty()) {
				return false;
			}
			volume = volume.add(box.volume);
		}
		return volume.compareTo(BruteForceTreeRelationBox.volume(container[0], container[1], container[2])) <= 0;
	}

	/**
	 * Choose the rotation of the box, then its relations to the boxes before it, then go on with the next box.
	 *
	 * @return whether that leads to an arrangement of all boxes
	 */
	private boolean chooseRotation(int index) throws PackagerInterruptedException {
		if(index == boxes.size()) {
			return true;
		}
		BruteForceTreeRelationBox box = boxes.get(index);
		int first = box.previousIdentical == null ? 0 : box.previousIdentical.rotation;
		for (int rotation = first; rotation < box.rotations.size(); rotation++) {
			choices.count();
			if(bound == null && choices.count > boundAfter) {
				startBound(index);
			}
			if(isHopeless()) {
				return false;
			}
			if(bound != null && !bound.choose(index, rotation)) {
				continue;
			}
			box.rotation = rotation;
			for (int axis = 0; axis < axes.length; axis++) {
				axes[axis].add(index, box.length(axis));
			}
			if(chooseAxis(index, 0)) {
				return true;
			}
		}
		return false;
	}

	private void startBound(int index) {
		bound = new BruteForceTreeRelationBound(container, boxes);
		// the boxes before this one have their rotations
		for (int i = 0; i < index; i++) {
			bound.choose(i, boxes.get(i).rotation);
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
	private boolean chooseAxis(int index, int earlier) throws PackagerInterruptedException {
		if(earlier == index) {
			return putInOrder(index) && chooseRotation(index + 1);
		}
		for (BruteForceTreeRelationAxis axis : axes) {
			if(isHopeless()) {
				return false;
			}
			if(axis.isRoomFor(index, earlier)) {
				choices.count();
				if(axis.putBeside(index, earlier) && chooseAxis(index, earlier + 1)) {
					return true;
				}
				axis.separate(index, earlier);
			}
		}
		return false;
	}

	/** @return whether the boxes up to this one can be put in order along each axis; after the last box, that gives the positions */
	private boolean putInOrder(int index) throws PackagerInterruptedException {
		boolean last = index == boxes.size() - 1;
		if(!last && index < ALWAYS_IN_ORDER) {
			return true;
		}
		for (BruteForceTreeRelationAxis axis : axes) {
			// if the box is beside no other along the axis, the order found before still holds
			if((last || axis.isBesideAny(index)) && !axis.putInOrder(index + 1)) {
				return false;
			}
		}
		return true;
	}

	/** @return the position of the box, by its index in the order the boxes were given */
	Position getPosition(int box) {
		for (int i = 0; i < boxes.size(); i++) {
			BruteForceTreeRelationBox candidate = boxes.get(i);
			if(candidate.index == box) {
				DefaultPoint3D point = new DefaultPoint3D(axes[0].getStart(i), axes[1].getStart(i), axes[2].getStart(i), axes[0].getEnd(i) - 1, axes[1].getEnd(i) - 1, axes[2].getEnd(i) - 1);
				return new Position(candidate.rotations.get(candidate.rotation).index(), point);
			}
		}
		throw new IllegalArgumentException("No box " + box);
	}

	/** @return the choices made: rotations, axes, and boxes put in order */
	long getChoices() {
		return choices.count;
	}
}
