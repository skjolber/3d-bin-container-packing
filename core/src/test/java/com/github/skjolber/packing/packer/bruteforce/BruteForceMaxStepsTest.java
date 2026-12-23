package com.github.skjolber.packing.packer.bruteforce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptSupplier;

/** The limit on the steps of a packaging operation: the same end every time, reported as a deadline is. */
class BruteForceMaxStepsTest {

	private interface Factory {

		AbstractBruteForcePackager create(long maxSteps);
	}

	private static BoxItem box(int dx, int dy, int dz, int count) {
		return new BoxItem(Box.newBuilder().withId(dx + "x" + dy + "x" + dz).withSize(dx, dy, dz).withRotate3D().withWeight(1).build(), count);
	}

	/** seven boxes which fill the container but for a few cells, and do not fit on the first try */
	private static PackagerResult pack(AbstractBruteForcePackager packager) {
		Container container = Container.newBuilder().withId("c").withEmptyWeight(1).withSize(5, 5, 5).withMaxLoadWeight(100).build();
		return packager.newResultBuilder()
				.withContainerItems(ContainerItem.newListBuilder().withContainer(container, 1).build())
				.withBoxItems(List.of(box(3, 2, 2, 6), box(1, 1, 1, 3)))
				.withMaxContainerCount(1)
				.build();
	}

	/** @return the fewest steps which are enough */
	private static long endsAtTheLimit(Factory factory) {
		// find the fewest steps which are enough
		long low = 1;
		long high = 1L << 22;
		PackagerResult unlimited = pack(factory.create(Long.MAX_VALUE));
		assertThat(unlimited.isTimeout()).isFalse();
		assertThat(pack(factory.create(high)).isTimeout()).isFalse();
		while (low < high) {
			long middle = (low + high) / 2;
			if(pack(factory.create(middle)).isTimeout()) {
				low = middle + 1;
			} else {
				high = middle;
			}
		}
		assertThat(low).isGreaterThan(1);
		for (int i = 0; i < 3; i++) {
			PackagerResult enough = pack(factory.create(low));
			assertThat(enough.isTimeout()).isFalse();
			assertThat(enough.isSuccess()).isEqualTo(unlimited.isSuccess());
			PackagerResult tooFew = pack(factory.create(low - 1));
			assertThat(tooFew.isTimeout()).isTrue();
			assertThat(tooFew.isSuccess()).isFalse();
		}
		return low;
	}

	@Test
	void treeSearch() {
		endsAtTheLimit(steps -> BruteForcePackager.newBuilder().withMaxSteps(steps).build());
		endsAtTheLimit(steps -> BruteForcePackager.newBuilder().withTreeSearchAnyBest(false).withMaxSteps(steps).build());
		endsAtTheLimit(steps -> FastBruteForcePackager.newBuilder().withMaxSteps(steps).build());
	}

	@Test
	void loopOverTheOrders() {
		endsAtTheLimit(steps -> BruteForcePackager.newBuilder().withTreeSearch(false).withMaxSteps(steps).build());
		endsAtTheLimit(steps -> FastBruteForcePackager.newBuilder().withTreeSearch(false).withMaxSteps(steps).build());
	}

	@Test
	void eachPackagingOperationHasItsOwnSteps() {
		BruteForcePackager packager = BruteForcePackager.newBuilder().withMaxSteps(1L << 22).build();
		for (int i = 0; i < 3; i++) {
			assertThat(pack(packager).isTimeout()).isFalse();
		}
		packager.close();
	}

	@Test
	void threadsShareTheSteps() {
		ParallelBruteForcePackager few = ParallelBruteForcePackager.newBuilder().withThreads(2).withMaxSteps(1).build();
		ParallelBruteForcePackager many = ParallelBruteForcePackager.newBuilder().withThreads(2).withMaxSteps(1L << 40).build();
		assertThat(pack(few).isTimeout()).isTrue();
		assertThat(pack(many).isTimeout()).isFalse();
		few.close();
		many.close();
	}

	@Test
	void allowsAsManyStepsAsTheLimit() {
		StepLimitPackagerInterruptSupplier interrupt = new StepLimitPackagerInterruptSupplier(() -> false, 3);
		for (int i = 0; i < 3; i++) {
			assertThat(StepLimitPackagerInterruptSupplier.step(interrupt)).isFalse();
		}
		// asking takes no step, and the last step does not interrupt
		assertThat(interrupt.getAsBoolean()).isFalse();
		assertThat(StepLimitPackagerInterruptSupplier.step(interrupt)).isTrue();
		assertThat(interrupt.getAsBoolean()).isTrue();
		// and the deadline still counts
		assertThat(new StepLimitPackagerInterruptSupplier(() -> true, 3).getAsBoolean()).isTrue();
		assertThat(StepLimitPackagerInterruptSupplier.step(new StepLimitPackagerInterruptSupplier(() -> true, 3))).isTrue();
	}

	@Test
	void aConditionSharesTheSteps() {
		boolean[] stop = { false };
		StepLimitPackagerInterruptSupplier interrupt = new StepLimitPackagerInterruptSupplier(() -> false, 2);
		PackagerInterruptSupplier either = StepLimitPackagerInterruptSupplier.or(() -> stop[0], interrupt);
		assertThat(StepLimitPackagerInterruptSupplier.step(either)).isFalse();
		stop[0] = true;
		assertThat(either.getAsBoolean()).isTrue();
		// stopped, so it takes no step
		assertThat(StepLimitPackagerInterruptSupplier.step(either)).isTrue();
		assertThat(interrupt.getAsBoolean()).isFalse();
		stop[0] = false;
		assertThat(StepLimitPackagerInterruptSupplier.step(interrupt)).isFalse();
		assertThat(StepLimitPackagerInterruptSupplier.step(either)).isTrue();
		assertThat(interrupt.getAsBoolean()).isTrue();
	}

	@Test
	void onlyTheSearchTakesSteps() {
		// one box: the empty container, and the box placed
		for (AbstractBruteForcePackager packager : List.of(BruteForcePackager.newBuilder().withTreeSearch(false).withMaxSteps(2).build(),
				FastBruteForcePackager.newBuilder().withTreeSearch(false).withMaxSteps(2).build(), BruteForcePackager.newBuilder().withTreeSearchMinBoxes(1).withMaxSteps(2).build(),
				ParallelBruteForcePackager.newBuilder().withThreads(2).withMaxSteps(2).build())) {
			Container container = Container.newBuilder().withId("c").withEmptyWeight(1).withSize(5, 5, 5).withMaxLoadWeight(100).build();
			PackagerResult result = packager.newResultBuilder().withContainerItems(ContainerItem.newListBuilder().withContainer(container, 1).build()).withBoxItems(List.of(box(3, 2, 2, 1)))
					.withMaxContainerCount(1).build();
			assertThat(result.isSuccess()).as(packager.getClass().getSimpleName()).isTrue();
			packager.close();
		}
	}

	@Test
	void threadsTakeNoStepsWhileTheyWait() {
		// so short a search runs on the calling thread, with the steps of a search on one thread
		long one = endsAtTheLimit(steps -> BruteForcePackager.newBuilder().withMaxSteps(steps).build());
		long two = endsAtTheLimit(steps -> ParallelBruteForcePackager.newBuilder().withThreads(2).withParallelizationCount(2).withTreeSearchStealing(true).withMaxSteps(steps).build());
		assertThat(two).isEqualTo(one);
	}

	/** @return how many times the interrupt must let the packager go on for it to pack the boxes */
	private static int asked(AbstractBruteForcePackager packager) {
		try {
			for (int allowed = 0;; allowed++) {
				int[] left = { allowed };
				Container container = Container.newBuilder().withId("c").withEmptyWeight(1).withSize(5, 5, 5).withMaxLoadWeight(100).build();
				if(packager.newResultBuilder().withContainerItems(ContainerItem.newListBuilder().withContainer(container, 1).build()).withBoxItems(List.of(box(3, 2, 2, 6), box(1, 1, 1, 3)))
						.withMaxContainerCount(1).withInterrupt(() -> left[0]-- <= 0).build().isSuccess()) {
					return allowed;
				}
			}
		} finally {
			packager.close();
		}
	}

	@Test
	void anInterruptAfterAllBoxesArePlacedDoesNotDiscardThem() {
		assertThat(asked(ParallelBruteForcePackager.newBuilder().withThreads(2).withParallelizationCount(2).withTreeSearchStealing(true).build())).isEqualTo(asked(BruteForcePackager.newBuilder().build()));
	}

	@Test
	void refusesALimitBelowOne() {
		assertThatThrownBy(() -> BruteForcePackager.newBuilder().withMaxSteps(0)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> FastBruteForcePackager.newBuilder().withMaxSteps(-1)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> ParallelBruteForcePackager.newBuilder().withMaxSteps(0)).isInstanceOf(IllegalArgumentException.class);
	}
}
