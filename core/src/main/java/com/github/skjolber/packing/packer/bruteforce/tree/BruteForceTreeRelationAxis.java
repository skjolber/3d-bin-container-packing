package com.github.skjolber.packing.packer.bruteforce.tree;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.github.skjolber.packing.api.interrupt.PackagerInterruptedException;

/**
 * One axis of {@link BruteForceTreeRelations}: which boxes are beside each other along it, and where each box starts.
 * <p>
 * Boxes which are all beside each other are a row, and their lengths together must fit the container. The rows are kept up to date as pairs of
 * boxes are put beside each other, so a pair which makes a row too long is refused at once.
 * <p>
 * Boxes are numbers from 0, added and removed as on a stack. A set of boxes is an int, with a bit per box.
 */
final class BruteForceTreeRelationAxis {

	/** Boxes which are all beside each other. */
	private record BoxRow(int boxes, int length) {
	}

	private final int containerLength;
	private final BruteForceTreeRelations.ChoiceCounter choices;

	/** per box, its length along the axis */
	private final int[] length;
	/** per box, where it starts, once the boxes are put in order */
	private final int[] start;
	/** by the number of boxes left to put in order, the starts before the next one had its turn */
	private final int[][] savedStarts;
	/** per box, the set of boxes beside it */
	private final int[] beside;
	/** per box, the rows it is the last box of: first the box alone */
	private final List<List<BoxRow>> rows = new ArrayList<>();

	BruteForceTreeRelationAxis(int containerLength, int boxCount, BruteForceTreeRelations.ChoiceCounter choices) {
		this.containerLength = containerLength;
		this.choices = choices;
		this.length = new int[boxCount];
		this.start = new int[boxCount];
		this.savedStarts = new int[boxCount + 1][boxCount];
		this.beside = new int[boxCount];
		for (int i = 0; i < boxCount; i++) {
			rows.add(new ArrayList<>());
		}
	}

	private static int setOf(int box) {
		return 1 << box;
	}

	private static boolean contains(int boxes, int box) {
		return (boxes & setOf(box)) != 0;
	}

	/** @return a box in the set, for a loop over them: {@code for (int left = boxes; left != 0; left = withoutFirst(left))} */
	private static int first(int boxes) {
		return Integer.numberOfTrailingZeros(boxes);
	}

	private static int withoutFirst(int boxes) {
		return boxes & (boxes - 1);
	}

	/** Add the box after those before it, not beside any of them yet. */
	void add(int box, int boxLength) {
		length[box] = boxLength;
		beside[box] = 0;
		rows.get(box).clear();
		rows.get(box).add(new BoxRow(setOf(box), boxLength));
	}

	/** @return whether the two boxes fit beside each other, whatever the other boxes */
	boolean isRoomFor(int box, int other) {
		return length[other] <= containerLength - length[box];
	}

	/**
	 * Put the last box beside one before it. For each box, those before it must be tried in order.
	 *
	 * @return false if that makes a row which is too long; {@link #separate(int, int)} is to be called in any case
	 */
	boolean putBeside(int box, int earlier) {
		beside[box] |= setOf(earlier);
		beside[earlier] |= setOf(box);

		// a row gets longer if all the boxes in it are beside the earlier box, too
		List<BoxRow> rowsOfBox = rows.get(box);
		int count = rowsOfBox.size();
		for (int i = 0; i < count; i++) {
			BoxRow row = rowsOfBox.get(i);
			if((row.boxes & ~beside[earlier]) == 0) {
				if(row.length > containerLength - length[earlier]) {
					return false;
				}
				rowsOfBox.add(new BoxRow(row.boxes | setOf(earlier), row.length + length[earlier]));
			}
		}
		return true;
	}

	/** Undo the last {@link #putBeside(int, int)}. */
	void separate(int box, int earlier) {
		beside[box] &= ~setOf(earlier);
		beside[earlier] &= ~setOf(box);

		List<BoxRow> rowsOfBox = rows.get(box);
		while (contains(rowsOfBox.get(rowsOfBox.size() - 1).boxes, earlier)) {
			rowsOfBox.remove(rowsOfBox.size() - 1);
		}
	}

	boolean isBesideAny(int box) {
		return beside[box] != 0;
	}

	/**
	 * Find a start for each of the first boxes, so that those which must be beside each other are, within the container.
	 *
	 * @return false if there is none
	 */
	boolean putInOrder(int count) throws PackagerInterruptedException {
		Arrays.fill(start, 0, count, 0);
		return putInOrder(setOf(count) - 1, 0, -1);
	}

	/**
	 * Each box starts at the wall or at the end of a box beside it. So choose which box comes next, in the order of their starts (and of their
	 * numbers, for equal starts), and move those beside it to its end or further.
	 *
	 * @param left the boxes which have not had their turn
	 * @param previousStart where the box before starts
	 * @param previous the box before, or -1
	 */
	private boolean putInOrder(int left, int previousStart, int previous) throws PackagerInterruptedException {
		left = withoutIndependent(left);
		if(left == 0) {
			return true;
		}
		// fewer boxes are left in each call within this one, so they do not share the array
		int[] saved = savedStarts[Integer.bitCount(left)];
		int untried = left;
		while (true) {
			int box = findNext(untried, previousStart, previous);
			if(box == -1) {
				return false;
			}
			untried &= ~setOf(box);
			choices.count();

			int after = beside[box] & left;
			int end = start[box] + length[box];
			if(isRoomAfter(end, after)) {
				System.arraycopy(start, 0, saved, 0, start.length);
				for (int moved = after; moved != 0; moved = withoutFirst(moved)) {
					start[first(moved)] = Math.max(end, start[first(moved)]);
				}
				if(putInOrder(left & ~setOf(box), start[box], box)) {
					return true;
				}
				System.arraycopy(saved, 0, start, 0, saved.length);
			}
		}
	}

	/** @return the boxes which are beside another one of them: the start of any other affects none of them, so there is nothing to choose */
	private int withoutIndependent(int boxes) {
		int dependent = 0;
		for (int left = boxes; left != 0; left = withoutFirst(left)) {
			int box = first(left);
			if((beside[box] & boxes) != 0) {
				dependent |= setOf(box);
			}
		}
		return dependent;
	}

	/** @return the box which starts first, of those which come after the previous one, or -1 */
	private int findNext(int boxes, int previousStart, int previous) {
		int next = -1;
		for (int left = boxes; left != 0; left = withoutFirst(left)) {
			int box = first(left);
			boolean comesAfter = start[box] > previousStart || start[box] == previousStart && box > previous;
			if(comesAfter && (next == -1 || start[box] < start[next])) {
				next = box;
			}
		}
		return next;
	}

	private boolean isRoomAfter(int end, int boxes) {
		for (int left = boxes; left != 0; left = withoutFirst(left)) {
			int box = first(left);
			if(Math.max(end, start[box]) > containerLength - length[box]) {
				return false;
			}
		}
		return true;
	}

	int getStart(int box) {
		return start[box];
	}

	/** @return the end of the box, exclusive */
	int getEnd(int box) {
		return start[box] + length[box];
	}
}
