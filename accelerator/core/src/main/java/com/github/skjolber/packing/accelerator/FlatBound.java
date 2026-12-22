package com.github.skjolber.packing.accelerator;

import java.util.Arrays;

import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.packer.bruteforce.tree.BruteForceTreeGrid;

/**
 * The bound table of a {@linkplain FlatProblem}: for each multiset of remaining boxes, the most they can add by volume, weight and count.
 * The host computes bounds on the final load with {@link BruteForceTreeGrid}. Subtracting the placed boxes gives the device its usual
 * table of additional loads, including when the volume and weight limits alone would allow all boxes.
 * <p>
 * A multiset is keyed in a mixed radix: the sum over the types of the remaining count times the radix of the type ({@link FlatProblem#radix}). The
 * table is left out when there are more than {@link FlatProblem#MAX_KEYS} multisets ({@link FlatProblem#KEYS} is then 0), and the search bounds a
 * node by the whole of the remaining boxes within the load left instead, which is looser.
 */
public final class FlatBound {

	private FlatBound() {
	}

	/**
	 * Fill the radix of each type in the ints, the number of keys, and the bound table in the longs.
	 *
	 * @param ints the ints of the problem, with the header and the counts filled
	 * @param rotationsByType all allowed rotations of the types
	 * @param longs the longs of the problem, with the volumes, weights and max loads filled, of the length without the table
	 * @return the longs, with the table appended when it is computed
	 */
	static long[] fill(int[] ints, long[] longs, BoxStackValue[][] rotationsByType) {
		int types = ints[FlatProblem.TYPES];
		int rotations = ints[FlatProblem.ROTATIONS];
		int radix = FlatProblem.radix(types, rotations);
		long keys = 1L;
		for (int t = 0; t < types; t++) {
			ints[radix + t] = (int)keys;
			keys *= ints[FlatProblem.HEADER + t] + 1;
			if(keys > FlatProblem.MAX_KEYS) {
				ints[FlatProblem.KEYS] = 0;
				return longs;
			}
		}
		ints[FlatProblem.KEYS] = (int)keys;
		int weights = FlatProblem.weights(types);
		long maxLoadVolume = longs[FlatProblem.maxLoad(types)];
		long maxLoadWeight = longs[FlatProblem.maxLoad(types) + 1];
		int[] counts = Arrays.copyOfRange(ints, FlatProblem.HEADER, FlatProblem.HEADER + types);
		int bounds = FlatProblem.bounds(types);
		long[] result = Arrays.copyOf(longs, bounds + 3 * (int)keys);
		BruteForceTreeGrid grid = new BruteForceTreeGrid(counts, rotationsByType, ints[FlatProblem.CX], ints[FlatProblem.CY], ints[FlatProblem.CZ], maxLoadVolume, maxLoadWeight);
		// An impossible prefix adds nothing. A search trying its last box must still be able to score the parent.
		for (int key = 0; key < keys; key++) {
			long v = grid.getVolume(key);
			if(v < 0) {
				continue;
			}
			long w = grid.getWeight(key);
			long n = grid.getCount(key);
			for (int t = 0; t < types; t++) {
				int placed = counts[t] - (key / ints[radix + t]) % (counts[t] + 1);
				v -= placed * longs[t];
				w -= placed * longs[weights + t];
				n -= placed;
			}
			result[bounds + 3 * key] = v;
			result[bounds + 3 * key + 1] = w;
			result[bounds + 3 * key + 2] = n;
		}
		return result;
	}
}
