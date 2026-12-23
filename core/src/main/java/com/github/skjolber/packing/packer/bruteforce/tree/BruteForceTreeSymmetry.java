package com.github.skjolber.packing.packer.bruteforce.tree;

import com.github.skjolber.packing.api.BoxStackValue;

/**
 * The rotations of the first box which only mirror another one. In a container with equal sides an arrangement can be mirrored by exchanging
 * the axes of those sides, which gives an arrangement of the same boxes:
 *
 * <pre>
 *   +--------+          +--------+
 *   |        |          |        |
 *   |b b     |          |a       |      a container with equal sides: what starts with a in one rotation
 *   |b b     |          |a b b   |      mirrors what starts with a in the other, so only one of the two has
 *   |a a a   |          |a b b   |      to be searched
 *   +--------+          +--------+
 * </pre>
 *
 * This holds only where every box can be mirrored too, so an exchange is used only if the rotations of every box are closed under it.
 */
final class BruteForceTreeSymmetry {

	private BruteForceTreeSymmetry() {
	}

	/**
	 * @param counts per type, the number of boxes
	 * @param stackValues per type, the rotations which fit the container
	 * @param height whether the height can be exchanged with the width or the depth
	 * @return per type and rotation, whether a rotation before it is the same one mirrored, or null if there is none
	 */
	static boolean[][] mirrored(int[] counts, BoxStackValue[][] stackValues, int loadDx, int loadDy, int loadDz, boolean height) {
		boolean xy = loadDx == loadDy && isClosed(counts, stackValues, 0, 1);
		boolean xz = height && loadDx == loadDz && isClosed(counts, stackValues, 0, 2);
		boolean yz = height && loadDy == loadDz && isClosed(counts, stackValues, 1, 2);
		if(!xy && !xz && !yz) {
			return null;
		}
		boolean[][] mirrored = new boolean[stackValues.length][];
		boolean any = false;
		for (int t = 0; t < stackValues.length; t++) {
			if(counts[t] == 0) {
				continue;
			}
			mirrored[t] = new boolean[stackValues[t].length];
			for (int r = 1; r < stackValues[t].length; r++) {
				for (int k = 0; k < r && !mirrored[t][r]; k++) {
					BoxStackValue from = stackValues[t][k];
					BoxStackValue to = stackValues[t][r];
					mirrored[t][r] = (xy && isExchanged(from, to, 0, 1)) || (xz && isExchanged(from, to, 0, 2)) || (yz && isExchanged(from, to, 1, 2));
				}
				any |= mirrored[t][r];
			}
		}
		return any ? mirrored : null;
	}

	/** whether every rotation of every type has its mirror image among the rotations of the type */
	private static boolean isClosed(int[] counts, BoxStackValue[][] stackValues, int a, int b) {
		for (int t = 0; t < stackValues.length; t++) {
			if(counts[t] == 0) {
				continue;
			}
			for (BoxStackValue rotation : stackValues[t]) {
				boolean found = false;
				for (int k = 0; k < stackValues[t].length && !found; k++) {
					found = isExchanged(rotation, stackValues[t][k], a, b);
				}
				if(!found) {
					return false;
				}
			}
		}
		return true;
	}

	private static boolean isExchanged(BoxStackValue from, BoxStackValue to, int a, int b) {
		int other = 3 - a - b;
		return side(from, a) == side(to, b) && side(from, b) == side(to, a) && side(from, other) == side(to, other);
	}

	private static int side(BoxStackValue stackValue, int axis) {
		return axis == 0 ? stackValue.getDx() : axis == 1 ? stackValue.getDy() : stackValue.getDz();
	}
}
