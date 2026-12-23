package com.github.skjolber.packing.packer.bruteforce.tree;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.interrupt.PackagerInterruptSupplier;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptedException;
import com.github.skjolber.packing.packer.bruteforce.tree.BruteForceTreeRelations.Answer;

/**
 * The search by relations answers as a search of every position does, and its arrangements are valid.
 */
class BruteForceTreeRelationsTest {

	private static final PackagerInterruptSupplier NEVER = () -> false;
	private static final long POSITIONS = 100_000L;
	private static final long CHOICES = 300_000L;

	/** the positions left to try */
	private long left;

	@Test
	void answersAsASearchOfEveryPosition() throws PackagerInterruptedException {
		int[] answers = compare(4_000, 1, 7, 1);
		assertThat(answers[Answer.DOES_NOT_FIT.ordinal()]).isGreaterThan(200);
	}

	@Test
	void answersAsASearchOfEveryPositionForManyBoxes() throws PackagerInterruptedException {
		compare(150, 8, BruteForceTreeRelations.MAX_BOXES, 2);

		// few random ones of so many boxes do not fit
		assertDoesNotFit(new int[] { 4, 4, 4 }, new int[][] { { 2, 2, 3 }, { 2, 2, 2 }, { 1, 3, 3 }, { 1, 1, 2 }, { 2, 2, 3 }, { 2, 2, 3 }, { 1, 1, 2 }, { 1, 2, 3 } });
		assertDoesNotFit(new int[] { 3, 3, 3 }, new int[][] { { 1, 2, 2 }, { 1, 2, 2 }, { 1, 2, 2 }, { 1, 2, 2 }, { 1, 2, 2 }, { 1, 2, 2 }, { 1, 1, 2 }, { 1, 1, 1 } });
		// the search of every position takes about 20 seconds to confirm this one
		assertAnswer(Answer.DOES_NOT_FIT, new int[] { 4, 4, 4 }, new int[][] { { 1, 1, 1 }, { 1, 2, 3 }, { 2, 2, 3 }, { 1, 2, 2 }, { 1, 3, 3 }, { 2, 2, 2 }, { 1, 2, 2 }, { 2, 2, 2 }, { 2, 2, 3 } });
	}

	private void assertDoesNotFit(int[] container, int[][] sizes) throws PackagerInterruptedException {
		left = Long.MAX_VALUE;
		assertThat(everyPosition(container, turned(sizes))).isEqualTo(Answer.DOES_NOT_FIT);
		assertAnswer(Answer.DOES_NOT_FIT, container, sizes);
	}

	private static void assertAnswer(Answer answer, int[] container, int[][] sizes) throws PackagerInterruptedException {
		for (long boundAfter : new long[] { 0L, -1L }) {
			assertThat(new BruteForceTreeRelations(container, turned(sizes), Long.MAX_VALUE, boundAfter, NEVER).search()).isEqualTo(answer);
		}
	}

	private static int[][][] turned(int[][] sizes) {
		int[][][] boxes = new int[sizes.length][][];
		for (int i = 0; i < sizes.length; i++) {
			boxes[i] = turned(sizes[i][0], sizes[i][1], sizes[i][2]);
		}
		return boxes;
	}

	private static int[][] turned(int x, int y, int z) {
		return new int[][] { { x, y, z }, { y, x, z }, { x, z, y }, { z, x, y }, { y, z, x }, { z, y, x } };
	}

	/** @return the number of problems by answer */
	private int[] compare(int problems, int minBoxes, int maxBoxes, long seed) throws PackagerInterruptedException {
		Random random = new Random(seed);
		int[] answers = new int[3];
		int unknown = 0;
		for (int problem = 0; problem < problems; problem++) {
			int[] container = { 2 + random.nextInt(3), 2 + random.nextInt(3), 2 + random.nextInt(3) };
			// at least a cell for each box
			int count = Math.min(minBoxes + random.nextInt(maxBoxes - minBoxes + 1), container[0] * container[1] * container[2]);
			int[][][] boxes = boxes(random, container, count);

			left = POSITIONS;
			Answer expected = everyPosition(container, boxes);
			answers[expected.ordinal()]++;
			if(expected == Answer.UNKNOWN) {
				continue;
			}
			// bounded by volume from the start, and not at all
			for (long boundAfter : new long[] { 0L, -1L }) {
				BruteForceTreeRelations search = new BruteForceTreeRelations(container, boxes, CHOICES, boundAfter, NEVER);
				String description = Arrays.toString(container) + " " + Arrays.deepToString(boxes) + ", bound after " + boundAfter;
				Answer answer = search.search();
				if(answer == Answer.UNKNOWN) {
					unknown++;
					continue;
				}
				assertThat(answer).as(description).isEqualTo(expected);
				if(expected == Answer.FITS) {
					assertValid(container, boxes, search.getPlacements(), description);
				}
			}
		}
		assertThat(answers[Answer.FITS.ordinal()]).isGreaterThan(problems / 5);
		assertThat(unknown).isLessThan(problems / 10);
		return answers;
	}

	/** boxes of about the volume of the container, some identical, some of which only turn around the height, or not at all */
	private static int[][][] boxes(Random random, int[] container, int count) {
		double side = Math.cbrt((0.75 + 0.3 * random.nextDouble()) * container[0] * container[1] * container[2] / count);
		int[][][] boxes = new int[count][][];
		int volume;
		do {
			volume = 0;
			for (int i = 0; i < count; i++) {
				if(i > 0 && random.nextInt(3) == 0) {
					boxes[i] = boxes[i - 1];
				} else {
					int x = side(random, side);
					int y = side(random, side);
					int z = side(random, side);
					int turns = random.nextInt(6);
					boxes[i] = turns == 0 ? new int[][] { { x, y, z } }
							: turns == 1 ? new int[][] { { x, y, z }, { y, x, z } }
									: turned(x, y, z);
				}
				volume += boxes[i][0][0] * boxes[i][0][1] * boxes[i][0][2];
			}
			side *= 0.95;
		} while (volume > container[0] * container[1] * container[2]);
		return boxes;
	}

	private static int side(Random random, double side) {
		return Math.max(1, (int)Math.round(side * (0.5 + random.nextDouble())));
	}

	/**
	 * Fill the container cell by cell: the lowest cell not decided yet is the lowest one of some box, or stays empty. The cells of a container of at
	 * most 64 are the bits of a long.
	 */
	private Answer everyPosition(int[] container, int[][][] boxes) {
		int empty = container[0] * container[1] * container[2];
		for (int[][] box : boxes) {
			empty -= box[0][0] * box[0][1] * box[0][2];
		}
		return everyPosition(container, boxes, 0, 0L, 0, empty);
	}

	private Answer everyPosition(int[] container, int[][][] boxes, int placed, long decided, int cell, int empty) {
		if(placed == (1 << boxes.length) - 1) {
			return Answer.FITS;
		}
		while ((decided >>> cell & 1L) != 0L) {
			cell++;
		}
		int x = cell % container[0];
		int y = cell / container[0] % container[1];
		int z = cell / container[0] / container[1];
		for (int i = 0; i < boxes.length; i++) {
			if((placed & (1 << i)) != 0) {
				continue;
			}
			for (int[] size : boxes[i]) {
				if(x + size[0] > container[0] || y + size[1] > container[1] || z + size[2] > container[2]) {
					continue;
				}
				long taken = 0L;
				for (int c = 0; c < size[0] * size[1] * size[2]; c++) {
					taken |= 1L << (x + c % size[0] + container[0] * (y + c / size[0] % size[1] + container[1] * (z + c / size[0] / size[1])));
				}
				if((decided & taken) == 0L) {
					if(--left < 0L) {
						return Answer.UNKNOWN;
					}
					Answer answer = everyPosition(container, boxes, placed | 1 << i, decided | taken, cell, empty);
					if(answer != Answer.DOES_NOT_FIT) {
						return answer;
					}
				}
			}
		}
		return empty == 0 ? Answer.DOES_NOT_FIT : everyPosition(container, boxes, placed, decided | 1L << cell, cell, empty - 1);
	}

	private static void assertValid(int[] container, int[][][] boxes, int[][] placements, String description) {
		assertThat(placements).as(description).hasNumberOfRows(boxes.length);
		for (int i = 0; i < boxes.length; i++) {
			int[] size = boxes[i][placements[i][0]];
			boolean stands = placements[i][3] == 0;
			for (int a = 0; a < 3; a++) {
				assertThat(placements[i][a + 1]).as(description).isBetween(0, container[a] - size[a]);
			}
			for (int j = 0; j < boxes.length; j++) {
				if(i != j) {
					int[] other = boxes[j][placements[j][0]];
					boolean above = overlaps(placements[i], size, placements[j], other, 0) && overlaps(placements[i], size, placements[j], other, 1);
					assertThat(above && overlaps(placements[i], size, placements[j], other, 2)).as(description).isFalse();
					stands |= above && placements[j][3] + other[2] == placements[i][3];
				}
			}
			assertThat(stands).as(description).isTrue();
		}
	}

	private static boolean overlaps(int[] a, int[] sizeOfA, int[] b, int[] sizeOfB, int axis) {
		return a[axis + 1] < b[axis + 1] + sizeOfB[axis] && b[axis + 1] < a[axis + 1] + sizeOfA[axis];
	}

	@Test
	void sizesUpToTheLargest() throws PackagerInterruptedException {
		int max = Integer.MAX_VALUE;
		int half = max / 2;
		int[][][] eight = new int[8][][];
		Arrays.fill(eight, new int[][] { { half, half, half } });
		int[][][] nine = new int[9][][];
		Arrays.fill(nine, new int[][] { { half, half, half } });
		for (long boundAfter : new long[] { 0L, -1L }) {
			assertThat(new BruteForceTreeRelations(new int[] { max, max, max }, eight, Long.MAX_VALUE, boundAfter, NEVER).search()).isEqualTo(Answer.FITS);
			assertThat(new BruteForceTreeRelations(new int[] { max, max, max }, nine, Long.MAX_VALUE, boundAfter, NEVER).search()).isEqualTo(Answer.DOES_NOT_FIT);
		}
	}

	@Test
	void givesUpAtTheLimit() throws PackagerInterruptedException {
		int[][][] boxes = new int[6][][];
		Arrays.fill(boxes, new int[][] { { 1, 1, 1 } });
		BruteForceTreeRelations enough = new BruteForceTreeRelations(new int[] { 3, 2, 1 }, boxes, Long.MAX_VALUE, NEVER);
		assertThat(enough.search()).isEqualTo(Answer.FITS);
		assertThat(new BruteForceTreeRelations(new int[] { 3, 2, 1 }, boxes, enough.getNodes(), NEVER).search()).isEqualTo(Answer.FITS);
		assertThat(new BruteForceTreeRelations(new int[] { 3, 2, 1 }, boxes, enough.getNodes() - 1, NEVER).search()).isEqualTo(Answer.UNKNOWN);
	}

	@Test
	void isInterrupted() {
		int[][][] boxes = { { { 1, 1, 1 } } };
		assertThrows(PackagerInterruptedException.class, () -> new BruteForceTreeRelations(new int[] { 1, 1, 1 }, boxes, Long.MAX_VALUE, () -> true).search());
	}
}
