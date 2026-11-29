package com.github.skjolber.packing.accelerator;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.accelerator.test.FlatTestInstances;
import com.github.skjolber.packing.accelerator.test.FlatTestInstances.Instance;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.iterator.BoxItemPermutationRotationIterator;
import com.github.skjolber.packing.iterator.DefaultBoxItemPermutationRotationIterator;

/**
 * What a state without the placements of the planes of its free points rests on ({@link FlatStateCache}, which is the default): two nodes with the
 * same boxes remaining and the same free points have the same best below them, whatever the planes of their points are. That is measured here and
 * not proven, so this test is the claim.
 * <p>
 * The test walks the tree of {@link FlatTree} itself, with the same steps ({@link FlatSearch#bestPoint}, {@link FlatPoints#add} and so on) and
 * without any bound, so that the best below every node is known; a bound would cut what cannot beat the best so far, and then the best below a node
 * depends on what was searched before it. That the walk is the tree of the engine is checked too: its best is the value of the engine's winner.
 */
class FlatStateWithoutPlanesTest {

	/** an int array as a key */
	private static final class Key {
		private final int[] values;
		private final int hash;

		Key(int[] values) {
			this.values = values;
			this.hash = Arrays.hashCode(values);
		}

		@Override
		public int hashCode() {
			return hash;
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof Key && Arrays.equals(values, ((Key)other).values);
		}
	}

	/** the first node seen with some remaining boxes and free points: its planes and the best below it */
	private static final class Seen {
		int[] planes;
		long volume;
		long weight;
		int count;
	}

	/** the walk of one problem, and what all the walks counted */
	private static final class Walk {
		// what is counted over all the problems
		long nodes;
		long pairs;
		long differences;
		String firstDifference;
		/** the number of last points which the key of a node leaves out: zero for the claim, one to see that the test can fail */
		int dropPoints;

		FlatLayout layout;
		int[] problem;
		long[] problemLongs;
		int[] s;
		int n;
		int types;
		boolean allPoints;
		int rotationOffsets;
		int rotationValues;
		int minAreas;
		int weights;
		long maxLoadVolume;
		long maxLoadWeight;
		long[] minArea;
		long[] minVolume;
		boolean overflow;
		String message;
		final Map<Key, Seen> seen = new HashMap<>();
		// the best below the node of each level
		long[] bestVolume;
		long[] bestWeight;
		int[] bestCount;

		void start(FlatProblem flatProblem, int maxPoints, String message) {
			this.message = message;
			problem = flatProblem.ints();
			problemLongs = flatProblem.longs();
			n = problem[FlatProblem.N];
			types = problem[FlatProblem.TYPES];
			allPoints = problem[FlatProblem.ALL_POINTS] != 0;
			rotationOffsets = FlatProblem.rotationOffsets(types);
			rotationValues = FlatProblem.rotationValues(types);
			minAreas = FlatProblem.minAreas(types);
			weights = FlatProblem.weights(types);
			maxLoadVolume = problemLongs[FlatProblem.maxLoad(types)];
			maxLoadWeight = problemLongs[FlatProblem.maxLoad(types) + 1];
			layout = new FlatLayout(n, maxPoints, types);
			s = layout.newScratch();
			minArea = new long[n + 1];
			minVolume = new long[n + 1];
			bestVolume = new long[n + 1];
			bestWeight = new long[n + 1];
			bestCount = new int[n + 1];
			overflow = false;
			seen.clear();
			layout.reset(s, 0);
			for (int t = 0; t < types; t++) {
				s[layout.remaining + t] = problem[FlatProblem.HEADER + t];
			}
			FlatPoints.clear(layout, s, 0, problem[FlatProblem.CX], problem[FlatProblem.CY], problem[FlatProblem.CZ]);
			minimums(0);
			if(minArea[0] != 0L || minVolume[0] != 0L) {
				FlatPoints.filterMinimums(layout, s, 0, 0, minArea[0], minVolume[0]);
			}
		}

		/** as FlatTree: the smallest area and volume of the remaining boxes */
		private void minimums(int level) {
			long area = Long.MAX_VALUE;
			long volume = Long.MAX_VALUE;
			for (int t = 0; t < types; t++) {
				if(s[layout.remaining + t] > 0) {
					area = Math.min(area, problemLongs[minAreas + t]);
					volume = Math.min(volume, problemLongs[t]);
				}
			}
			minArea[level] = area;
			minVolume[level] = volume;
		}

		/** as FlatTree: whether a remaining box is within the load left */
		private boolean canPlaceAny(long volumeLeft, long weightLeft) {
			for (int t = 0; t < types; t++) {
				if(s[layout.remaining + t] > 0 && problemLongs[t] <= volumeLeft && problemLongs[weights + t] <= weightLeft) {
					return true;
				}
			}
			return false;
		}

		/** The node of a level, with its boxes placed: the best below it is left in the arrays of the level. */
		void node(int level, long volume, long weight) {
			nodes++;
			bestVolume[level] = volume;
			bestWeight[level] = weight;
			bestCount[level] = level;
			boolean expand = level < n && canPlaceAny(maxLoadVolume - volume, maxLoadWeight - weight);
			if(!expand) {
				return;
			}
			final int frame = layout.frameOffset(level);
			Key key = null;
			int[] planes = null;
			if(level > 0) {
				// the node as a state without planes, and its planes: the placements of the three planes of each point
				final int size = s[frame];
				final int kept = Math.max(0, size - dropPoints);
				int[] values = new int[types + 1 + 6 * kept];
				planes = new int[18 * size];
				System.arraycopy(s, layout.remaining, values, 0, types);
				values[types] = kept;
				for (int k = 0; k < size; k++) {
					int point = frame + 1 + k * FlatLayout.POINT_INTS;
					if(k < kept) {
						System.arraycopy(s, point, values, types + 1 + 6 * k, 6);
					}
					int ids = s[point + 6];
					int[] id = { FlatLayout.yz(ids), FlatLayout.xz(ids), FlatLayout.xy(ids) };
					for (int i = 0; i < 3; i++) {
						if(id[i] == FlatLayout.PLANE_NONE) {
							Arrays.fill(planes, 18 * k + 6 * i, 18 * k + 6 * i + 6, -1);
						} else {
							System.arraycopy(s, layout.placements + id[i] * FlatLayout.PLACEMENT_INTS, planes, 18 * k + 6 * i, 6);
						}
					}
				}
				key = new Key(values);
			}

			for (int t = 0; t < types && !overflow; t++) {
				if(s[layout.remaining + t] == 0 || problemLongs[t] > maxLoadVolume - volume || problemLongs[weights + t] > maxLoadWeight - weight) {
					// none left, or over the load limits: the arrangement ends at this box, with the value of the node
					continue;
				}
				final int firstRotation = problem[rotationOffsets + t];
				final int rotationCount = problem[rotationOffsets + t + 1] - firstRotation;
				for (int r = 0; r < rotationCount && !overflow; r++) {
					int rotation = rotationValues + 3 * (firstRotation + r);
					int dx = problem[rotation];
					int dy = problem[rotation + 1];
					int dz = problem[rotation + 2];
					if(allPoints) {
						// the frame of the level is not changed by the levels above it
						final int size = s[frame];
						for (int k = 0; k < size && !overflow; k++) {
							if(FlatGeometry.fits3D(s, frame + 1 + k * FlatLayout.POINT_INTS, dx, dy, dz)) {
								place(level, t, k, dx, dy, dz, volume, weight);
							}
						}
					} else {
						int k = FlatSearch.bestPoint(s, frame, dx, dy, dz);
						if(k != -1) {
							place(level, t, k, dx, dy, dz, volume, weight);
						}
					}
				}
			}

			if(key != null && !overflow) {
				Seen first = seen.get(key);
				if(first == null) {
					first = new Seen();
					first.planes = planes;
					first.volume = bestVolume[level];
					first.weight = bestWeight[level];
					first.count = bestCount[level];
					seen.put(key, first);
				} else if(!Arrays.equals(first.planes, planes)) {
					pairs++;
					if(first.volume != bestVolume[level] || first.weight != bestWeight[level] || first.count != bestCount[level]) {
						differences++;
						if(firstDifference == null) {
							firstDifference = message + ", level " + level + ": the remaining boxes and free points " + Arrays.toString(key.values) + " with the planes " + Arrays.toString(first.planes)
									+ " have " + first.volume + "/" + first.weight + "/" + first.count + " below, and with the planes " + Arrays.toString(planes) + " " + bestVolume[level] + "/"
									+ bestWeight[level] + "/" + bestCount[level];
						}
					}
				}
			}
		}

		/** as FlatTree: place a box of a type at a point of the frame of the level, and search the node of the next level */
		private void place(int level, int t, int pointIndex, int dx, int dy, int dz, long volume, long weight) {
			final int point = layout.frameOffset(level) + 1 + pointIndex * FlatLayout.POINT_INTS;
			final int x = s[point];
			final int y = s[point + 1];
			final int z = s[point + 2];
			final int nextLevel = level + 1;
			final long nextVolume = volume + problemLongs[t];
			final long nextWeight = weight + problemLongs[weights + t];
			s[layout.remaining + t]--;
			// when no box can follow, the free points after the box are never searched
			boolean last = nextLevel == n || !canPlaceAny(maxLoadVolume - nextVolume, maxLoadWeight - nextWeight);
			if(!last) {
				FlatPoints.setPlacement(layout, s, 0, level, x, y, z, x + dx - 1, y + dy - 1, z + dz - 1);
				if(FlatPoints.add(layout, s, 0, level, pointIndex, level, minArea[level], minVolume[level]) < 0) {
					overflow = true;
				} else {
					minimums(nextLevel);
					if(minArea[nextLevel] != minArea[level] || minVolume[nextLevel] != minVolume[level]) {
						FlatPoints.filterMinimums(layout, s, 0, nextLevel, minArea[nextLevel], minVolume[nextLevel]);
					}
				}
			}
			if(!overflow) {
				node(nextLevel, nextVolume, nextWeight);
				long v = bestVolume[nextLevel];
				long w = bestWeight[nextLevel];
				int c = bestCount[nextLevel];
				if(v > bestVolume[level] || (v == bestVolume[level] && (w > bestWeight[level] || (w == bestWeight[level] && c > bestCount[level])))) {
					bestVolume[level] = v;
					bestWeight[level] = w;
					bestCount[level] = c;
				}
			}
			s[layout.remaining + t]++;
		}
	}

	private static FlatProblem problem(Instance instance, boolean allPoints) {
		Container container = instance.container;
		BoxItemPermutationRotationIterator iterator = DefaultBoxItemPermutationRotationIterator.newBuilder()
				.withLoadSize(container.getLoadDx(), container.getLoadDy(), container.getLoadDz())
				.withBoxItems(instance.copyBoxItems())
				.withMaxLoadWeight(container.getMaxLoadWeight())
				.build();
		return FlatProblem.of(iterator, container.getLoadDx(), container.getLoadDy(), container.getLoadDz(), container.getMaxLoadVolume(), container.getMaxLoadWeight(), iterator.length(), true,
				allPoints);
	}

	/** Walk the trees of random problems; the best of each walk must be the value of the winner of the engine without a cache. */
	private static Walk walk(boolean allPoints, int dropPoints, int fromSeed, int toSeed, int minBoxes, int maxBoxes) throws Exception {
		Walk walk = new Walk();
		walk.dropPoints = dropPoints;
		try (FlatEngine engine = FlatEngine.newBuilder().withThreads(1).withMinBoxes(1).withTree(true).withStateCache(0).build()) {
			for (int seed = fromSeed; seed < toSeed; seed++) {
				FlatProblem problem = problem(FlatTestInstances.random(seed, minBoxes, maxBoxes), allPoints);
				String message = "seed " + seed + ", " + minBoxes + " to " + maxBoxes + " boxes, all points " + allPoints;
				walk.start(problem, FlatEngine.DEFAULT_MAX_POINTS, message);
				walk.node(0, 0L, 0L);
				assertThat(walk.overflow).as(message).isFalse();
				AcceleratorWinner winner = engine.search(problem, 0L, () -> false).get();
				assertThat(new long[] { walk.bestVolume[0], walk.bestWeight[0], walk.bestCount[0] }).as(message)
						.isEqualTo(new long[] { winner.getLoadVolume(), winner.getLoadWeight(), winner.getCount() });
			}
		}
		return walk;
	}

	@Test
	void theBestBelowANodeDoesNotDependOnThePlanesOfItsFreePoints() throws Exception {
		Walk walk = walk(false, 0, 0, 300, 6, 9);
		System.out.println("state without planes: " + walk.nodes + " nodes, " + walk.pairs + " with the free points of another and other planes, " + walk.differences + " with another best below");
		assertThat(walk.firstDifference).isNull();
		assertThat(walk.pairs).isGreaterThan(1_000_000L);
	}

	@Test
	void theBestBelowANodeDoesNotDependOnThePlanesOfItsFreePointsWithAllPoints() throws Exception {
		Walk walk = walk(true, 0, 0, 60, 5, 7);
		System.out.println("state without planes, all points: " + walk.nodes + " nodes, " + walk.pairs + " with the free points of another and other planes, " + walk.differences
				+ " with another best below");
		assertThat(walk.firstDifference).isNull();
		assertThat(walk.pairs).isGreaterThan(200_000L);
	}

	/** The test can fail: with a state which is too little, the free points without the last of them, nodes of the same state have another best below. */
	@Test
	void aStateWithoutAFreePointIsTooLittle() throws Exception {
		Walk walk = walk(false, 1, 0, 60, 6, 8);
		assertThat(walk.differences).isGreaterThan(100L);
	}
}
