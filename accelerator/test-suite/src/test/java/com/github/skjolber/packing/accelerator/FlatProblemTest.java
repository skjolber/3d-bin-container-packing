package com.github.skjolber.packing.accelerator;

import com.github.skjolber.packing.accelerator.test.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.accelerator.test.FlatTestInstances.Instance;
import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.iterator.BoxItemPermutationRotationIterator;
import com.github.skjolber.packing.iterator.DefaultBoxItemPermutationRotationIterator;

class FlatProblemTest {

	@Test
	void gridBoundsTheAdditionalLoadEvenWhenBothBoxesFitByVolume() {
		// 4x4 and 3x3 in a 6x6 square. Both need the centre.
		// AAAA..
		// AAAA..
		// AAAA..
		// AAAXBB
		// ...BBB
		// ...BBB
		Box large = Box.newBuilder()
				.withSize(4, 4, 1)
				.withWeight(2)
				.build();
		Box small = Box.newBuilder()
				.withSize(3, 3, 1)
				.withWeight(1)
				.build();
		BoxItemPermutationRotationIterator iterator = DefaultBoxItemPermutationRotationIterator.newBuilder()
				.withLoadSize(6, 6, 1)
				.withBoxItems(List.of(new BoxItem(large, 1), new BoxItem(small, 1)))
				.withMaxLoadWeight(3)
				.build();
		FlatProblem problem = FlatProblem.of(iterator, 6, 6, 1, 36, 3, 2);
		assertThat(problem.ints()[FlatProblem.ALL_FIT]).isOne();
		// Neither box can follow the other. From the empty container, the larger one wins.
		assertThat(problem.longs()).endsWith(
				0L, 0L, 0L,
				0L, 0L, 0L,
				0L, 0L, 0L,
				16L, 2L, 1L);
	}

	/** A search places the leading boxes up to the limit; an accelerator in native code has no array bounds to stop it at a negative one. */
	@Test
	void aProblemWithANegativeLimitCannotBeBuilt() {
		Instance instance = FlatTestInstances.random(1, 5, 5);
		Container container = instance.container;
		BoxItemPermutationRotationIterator iterator = DefaultBoxItemPermutationRotationIterator.newBuilder()
				.withLoadSize(container.getLoadDx(), container.getLoadDy(), container.getLoadDz())
				.withBoxItems(instance.copyBoxItems())
				.withMaxLoadWeight(container.getMaxLoadWeight())
				.build();
		assertThatThrownBy(() -> FlatProblem.of(iterator, container.getLoadDx(), container.getLoadDy(), container.getLoadDz(), container.getMaxLoadVolume(), container.getMaxLoadWeight(), -1))
				.isInstanceOf(IllegalArgumentException.class);
		assertThat(FlatProblem.of(iterator, container.getLoadDx(), container.getLoadDy(), container.getLoadDz(), container.getMaxLoadVolume(), container.getMaxLoadWeight(), 0).ints()[FlatProblem.LIMIT])
				.isZero();
	}
}
