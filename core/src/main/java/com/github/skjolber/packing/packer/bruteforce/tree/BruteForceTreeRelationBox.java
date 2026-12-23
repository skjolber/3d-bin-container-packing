package com.github.skjolber.packing.packer.bruteforce.tree;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.github.skjolber.packing.api.BoxStackValue;

/**
 * A box in {@link BruteForceTreeRelations}: the rotations it can have, and the one it has now.
 */
final class BruteForceTreeRelationBox {

	/** @param index the index of the rotation among those the box was given with */
	record Rotation(int index, BoxStackValue value) {

		int length(int axis) {
			return BruteForceTreeSymmetry.side(value, axis);
		}

		boolean isSameSize(Rotation other) {
			return value.getDx() == other.value.getDx() && value.getDy() == other.value.getDy() && value.getDz() == other.value.getDz();
		}
	}

	private static final Comparator<Rotation> BY_SIZE = Comparator.<Rotation>comparingInt(r -> r.value.getDx()).thenComparingInt(r -> r.value.getDy())
			.thenComparingInt(r -> r.value.getDz());

	/** the index of the box in the order the boxes were given */
	final int index;
	/** the volume, which can be more than a long holds */
	final BigInteger volume;
	/** the rotations which fit the container, each size once, sorted by size so that identical boxes have them in the same order */
	final List<Rotation> rotations = new ArrayList<>();

	/** the closest box before this one with the same rotations, or null */
	BruteForceTreeRelationBox previousIdentical;
	/** the index of the current rotation in the list */
	int rotation;

	BruteForceTreeRelationBox(int index, BoxStackValue[] values, int containerDx, int containerDy, int containerDz) {
		this.index = index;
		for (int i = 0; i < values.length; i++) {
			BoxStackValue value = values[i];
			Rotation candidate = new Rotation(i, value);
			if(value.getDx() <= containerDx && value.getDy() <= containerDy && value.getDz() <= containerDz && rotations.stream().noneMatch(candidate::isSameSize)) {
				rotations.add(candidate);
			}
		}
		rotations.sort(BY_SIZE);
		this.volume = rotations.isEmpty() ? BigInteger.ZERO : volume(values[0].getDx(), values[0].getDy(), values[0].getDz());
	}

	static BigInteger volume(int dx, int dy, int dz) {
		return BigInteger.valueOf(dx).multiply(BigInteger.valueOf(dy)).multiply(BigInteger.valueOf(dz));
	}

	boolean isIdentical(BruteForceTreeRelationBox other) {
		if(rotations.size() != other.rotations.size()) {
			return false;
		}
		for (int i = 0; i < rotations.size(); i++) {
			if(!rotations.get(i).isSameSize(other.rotations.get(i))) {
				return false;
			}
		}
		return true;
	}

	/** @return the length of the box along the axis, in the current rotation */
	int length(int axis) {
		return rotations.get(rotation).length(axis);
	}

	/** @return the least length of the box along the axis, in any rotation */
	int shortest(int axis) {
		return rotations.stream().mapToInt(r -> r.length(axis)).min().orElseThrow();
	}
}
