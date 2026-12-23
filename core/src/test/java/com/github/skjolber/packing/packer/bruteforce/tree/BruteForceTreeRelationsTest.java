package com.github.skjolber.packing.packer.bruteforce.tree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptSupplier;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptedException;
import com.github.skjolber.packing.ep.points3d.DefaultPoint3D;
import com.github.skjolber.packing.packer.bruteforce.tree.BruteForceTreeRelations.FitResult;

/**
 * The search by relations answers as a search of every position does, and its arrangements are valid.
 */
class BruteForceTreeRelationsTest {

	private static final PackagerInterruptSupplier NEVER = () -> false;
	private static final long MAX_POSITIONS = 100_000L;
	private static final long MAX_CHOICES = 2_000_000L;

	/** bound the rotations by volume from the start, and not at all */
	private static final long[] BOUND_AFTER = { 0L, Long.MAX_VALUE };

	private record Size(int dx, int dy, int dz) {

		int volume() {
			return dx * dy * dz;
		}

		boolean contains(BoxStackValue box, int x, int y, int z) {
			return x >= 0 && y >= 0 && z >= 0 && x + box.getDx() <= dx && y + box.getDy() <= dy && z + box.getDz() <= dz;
		}
	}

	/** the positions left to try */
	private long positionsLeft;

	@Test
	void answersAsASearchOfEveryPosition() throws PackagerInterruptedException {
		int doNotFit = compare(4_000, 1, 7, 1);
		assertThat(doNotFit).isGreaterThan(200);
	}

	@Test
	void answersAsASearchOfEveryPositionForManyBoxes() throws PackagerInterruptedException {
		compare(150, 8, BruteForceTreeRelations.MAX_BOXES, 2);

		// few random problems with so many boxes do not fit, so here are some which do not
		assertDoesNotFit(new Size(4, 4, 4), box(2, 2, 3), box(2, 2, 2), box(1, 3, 3), box(1, 1, 2), box(2, 2, 3), box(2, 2, 3), box(1, 1, 2), box(1, 2, 3));
		assertDoesNotFit(new Size(3, 3, 3), box(1, 2, 2), box(1, 2, 2), box(1, 2, 2), box(1, 2, 2), box(1, 2, 2), box(1, 2, 2), box(1, 1, 2), box(1, 1, 1));
		// the search of every position takes about 20 seconds to confirm this one
		assertAnswer(FitResult.DOES_NOT_FIT, new Size(4, 4, 4), box(1, 1, 1), box(1, 2, 3), box(2, 2, 3), box(1, 2, 2), box(1, 3, 3), box(2, 2, 2), box(1, 2, 2), box(2, 2, 2), box(2, 2, 3));
	}

	@Test
	void sizesUpToTheLargest() throws PackagerInterruptedException {
		Size container = new Size(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
		int half = Integer.MAX_VALUE / 2;
		BoxStackValue[][] boxes = new BoxStackValue[9][];
		Arrays.fill(boxes, rotations(new Size(half, half, half)));

		assertAnswer(FitResult.FITS, container, Arrays.copyOf(boxes, 8));
		// by volume, in halves of the container: without the bound this takes long
		assertThat(relations(container, boxes, Long.MAX_VALUE, 0L).search()).isEqualTo(FitResult.DOES_NOT_FIT);
	}

	@Test
	void givesUpAtTheLimit() throws PackagerInterruptedException {
		Size container = new Size(3, 2, 1);
		BoxStackValue[][] boxes = new BoxStackValue[6][];
		Arrays.fill(boxes, rotations(new Size(1, 1, 1)));

		BruteForceTreeRelations unlimited = relations(container, boxes, Long.MAX_VALUE, 0L);
		assertThat(unlimited.search()).isEqualTo(FitResult.FITS);
		assertThat(relations(container, boxes, unlimited.getChoices(), 0L).search()).isEqualTo(FitResult.FITS);
		assertThat(relations(container, boxes, unlimited.getChoices() - 1, 0L).search()).isEqualTo(FitResult.UNKNOWN);
	}

	@Test
	void isInterrupted() {
		BoxStackValue[][] boxes = { box(1, 1, 1) };
		assertThrows(PackagerInterruptedException.class, () -> new BruteForceTreeRelations(1, 1, 1, boxes, Long.MAX_VALUE, () -> true).search());
	}

	private static BruteForceTreeRelations relations(Size container, BoxStackValue[][] boxes, long maxChoices, long boundAfter) {
		return new BruteForceTreeRelations(container.dx, container.dy, container.dz, boxes, maxChoices, boundAfter, NEVER);
	}

	private void assertDoesNotFit(Size container, BoxStackValue[]... boxes) throws PackagerInterruptedException {
		assertThat(everyPosition(container, boxes, Long.MAX_VALUE)).isEqualTo(FitResult.DOES_NOT_FIT);
		assertAnswer(FitResult.DOES_NOT_FIT, container, boxes);
	}

	private static void assertAnswer(FitResult answer, Size container, BoxStackValue[]... boxes) throws PackagerInterruptedException {
		for (long boundAfter : BOUND_AFTER) {
			assertThat(relations(container, largestFirst(boxes), Long.MAX_VALUE, boundAfter).search()).isEqualTo(answer);
		}
	}

	/** @return the box in all its rotations */
	private static BoxStackValue[] box(int x, int y, int z) {
		return rotations(new Size(x, y, z), new Size(y, x, z), new Size(x, z, y), new Size(z, x, y), new Size(y, z, x), new Size(z, y, x));
	}

	private static BoxStackValue[] rotations(Size... sizes) {
		BoxStackValue[] rotations = new BoxStackValue[sizes.length];
		for (int i = 0; i < sizes.length; i++) {
			rotations[i] = new BoxStackValue(sizes[i].dx, sizes[i].dy, sizes[i].dz, List.of(), i);
		}
		return rotations;
	}

	/** @return the number of problems whose boxes do not fit */
	private int compare(int problems, int minBoxes, int maxBoxes, long seed) throws PackagerInterruptedException {
		Random random = new Random(seed);
		int fit = 0;
		int doNotFit = 0;
		int unknown = 0;
		for (int problem = 0; problem < problems; problem++) {
			Size container = new Size(2 + random.nextInt(3), 2 + random.nextInt(3), 2 + random.nextInt(3));
			// at least a cell for each box
			int count = Math.min(minBoxes + random.nextInt(maxBoxes - minBoxes + 1), container.volume());
			BoxStackValue[][] boxes = boxes(random, container, count);

			FitResult expected = everyPosition(container, boxes, MAX_POSITIONS);
			if(expected == FitResult.UNKNOWN) {
				continue;
			}
			if(expected == FitResult.FITS) {
				fit++;
			} else {
				doNotFit++;
			}
			for (long boundAfter : BOUND_AFTER) {
				BruteForceTreeRelations relations = relations(container, boxes, MAX_CHOICES, boundAfter);
				FitResult answer = relations.search();
				if(answer == FitResult.UNKNOWN) {
					unknown++;
					continue;
				}
				String description = container + " " + Arrays.deepToString(boxes) + ", bound after " + boundAfter;
				assertThat(answer).as(description).isEqualTo(expected);
				if(answer == FitResult.FITS) {
					assertValid(container, boxes, relations, description);
				}
			}
		}
		assertThat(fit).isGreaterThan(problems / 5);
		assertThat(unknown).isLessThan(problems / 10);
		return doNotFit;
	}

	/**
	 * Boxes of about the volume of the container, some identical, some of which only turn around the height, or not at all. As in the tree search,
	 * the largest box is first, and only the rotations which fit the container are given.
	 */
	private static BoxStackValue[][] boxes(Random random, Size container, int count) {
		double side = Math.cbrt((0.75 + 0.3 * random.nextDouble()) * container.volume() / count);
		BoxStackValue[][] boxes = new BoxStackValue[count][];
		do {
			for (int i = 0; i < count; i++) {
				if(i > 0 && random.nextInt(3) == 0) {
					boxes[i] = boxes[i - 1];
				} else {
					BoxStackValue[] rotations = box(random, side(random, side), side(random, side), side(random, side));
					boxes[i] = Arrays.stream(rotations).filter(rotation -> container.contains(rotation, 0, 0, 0)).toArray(BoxStackValue[]::new);
				}
			}
			side *= 0.95;
		} while (Arrays.stream(boxes).anyMatch(rotations -> rotations.length == 0) || volume(boxes) > container.volume());
		return largestFirst(boxes);
	}

	private static BoxStackValue[][] largestFirst(BoxStackValue[][] boxes) {
		BoxStackValue[][] sorted = boxes.clone();
		Arrays.sort(sorted, Comparator.comparingLong((BoxStackValue[] rotations) -> rotations[0].getVolume()).reversed());
		return sorted;
	}

	private static BoxStackValue[] box(Random random, int x, int y, int z) {
		switch (random.nextInt(6)) {
			case 0:
				return rotations(new Size(x, y, z));
			case 1:
				return rotations(new Size(x, y, z), new Size(y, x, z));
			default:
				return box(x, y, z);
		}
	}

	private static int side(Random random, double side) {
		return Math.max(1, (int)Math.round(side * (0.5 + random.nextDouble())));
	}

	private static long volume(BoxStackValue[][] boxes) {
		return Arrays.stream(boxes).mapToLong(rotations -> rotations[0].getVolume()).sum();
	}

	/**
	 * Fill the container cell by cell: the lowest cell which is not decided yet is the lowest one of some box, or stays empty. The cells of a
	 * container of at most 64 are the bits of a long.
	 */
	private FitResult everyPosition(Size container, BoxStackValue[][] boxes, long maxPositions) {
		positionsLeft = maxPositions;
		return everyPosition(container, boxes, 0, 0L, 0, container.volume() - volume(boxes));
	}

	private FitResult everyPosition(Size container, BoxStackValue[][] boxes, int placed, long decided, int cell, long empty) {
		if(placed == (1 << boxes.length) - 1) {
			return FitResult.FITS;
		}
		while ((decided >>> cell & 1L) != 0L) {
			cell++;
		}
		int x = cell % container.dx;
		int y = cell / container.dx % container.dy;
		int z = cell / container.dx / container.dy;
		for (int i = 0; i < boxes.length; i++) {
			if((placed & (1 << i)) != 0) {
				continue;
			}
			for (BoxStackValue box : boxes[i]) {
				if(!container.contains(box, x, y, z)) {
					continue;
				}
				long taken = cells(container, box, x, y, z);
				if((decided & taken) == 0L) {
					if(--positionsLeft < 0L) {
						return FitResult.UNKNOWN;
					}
					FitResult answer = everyPosition(container, boxes, placed | 1 << i, decided | taken, cell, empty);
					if(answer != FitResult.DOES_NOT_FIT) {
						return answer;
					}
				}
			}
		}
		return empty == 0L ? FitResult.DOES_NOT_FIT : everyPosition(container, boxes, placed, decided | 1L << cell, cell, empty - 1L);
	}

	private static long cells(Size container, BoxStackValue box, int x, int y, int z) {
		long cells = 0L;
		for (int k = z; k < z + box.getDz(); k++) {
			for (int j = y; j < y + box.getDy(); j++) {
				for (int i = x; i < x + box.getDx(); i++) {
					cells |= 1L << (i + container.dx * (j + container.dy * k));
				}
			}
		}
		return cells;
	}

	/** Every box is inside the container, overlaps no other, and stands on the floor or on another box. */
	private static void assertValid(Size container, BoxStackValue[][] boxes, BruteForceTreeRelations relations, String description) {
		long taken = 0L;
		for (int i = 0; i < boxes.length; i++) {
			DefaultPoint3D point = relations.getPoint(i);
			BoxStackValue box = boxes[i][relations.getRotation(i)];
			int x = point.getMinX();
			int y = point.getMinY();
			int z = point.getMinZ();
			assertThat(container.contains(box, x, y, z)).as(description).isTrue();
			assertThat(point.getMaxX()).as(description).isEqualTo(x + box.getDx() - 1);
			assertThat(point.getMaxY()).as(description).isEqualTo(y + box.getDy() - 1);
			assertThat(point.getMaxZ()).as(description).isEqualTo(z + box.getDz() - 1);

			long cells = cells(container, box, x, y, z);
			assertThat(taken & cells).as(description).isZero();
			taken |= cells;
		}
		for (int i = 0; i < boxes.length; i++) {
			DefaultPoint3D point = relations.getPoint(i);
			int z = point.getMinZ();
			if(z > 0) {
				// the boxes do not overlap, so what is taken a cell further down, and is not of the box itself, is another box
				BoxStackValue box = boxes[i][relations.getRotation(i)];
				long cells = cells(container, box, point.getMinX(), point.getMinY(), z);
				long below = cells(container, box, point.getMinX(), point.getMinY(), z - 1) & ~cells;
				assertThat(taken & below).as(description).isNotZero();
			}
		}
	}
}
