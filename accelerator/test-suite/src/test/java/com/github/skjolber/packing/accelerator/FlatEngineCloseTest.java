package com.github.skjolber.packing.accelerator;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.github.skjolber.packing.accelerator.test.FlatTestInstances;
import com.github.skjolber.packing.accelerator.test.FlatTestInstances.Instance;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.iterator.BoxItemPermutationRotationIterator;
import com.github.skjolber.packing.iterator.DefaultBoxItemPermutationRotationIterator;

/** {@link FlatEngine} closed by another thread while it searches: the search ends with an exception, and does not wait for work which will not run. */
class FlatEngineCloseTest {

	@Test
	@Timeout(60)
	void closedByAnotherThreadDuringASearch() throws Exception {
		// a search which takes long: the loop over the orders of 11 to 12 boxes
		Instance instance = FlatTestInstances.random(5, 11, 12);
		Container container = instance.container;
		BoxItemPermutationRotationIterator iterator = DefaultBoxItemPermutationRotationIterator.newBuilder()
				.withLoadSize(container.getLoadDx(), container.getLoadDy(), container.getLoadDz())
				.withBoxItems(instance.copyBoxItems())
				.withMaxLoadWeight(container.getMaxLoadWeight())
				.build();
		FlatProblem problem = FlatProblem.of(iterator, container.getLoadDx(), container.getLoadDy(), container.getLoadDz(), container.getMaxLoadVolume(), container.getMaxLoadWeight(),
				iterator.length());
		for (int threads : new int[] { 1, 3 }) {
			FlatEngine engine = FlatEngine.newBuilder().withThreads(threads).withMinBoxes(1).withNodeBudget(50).build();
			CountDownLatch searching = new CountDownLatch(1);
			Thread closer = new Thread(() -> {
				try {
					searching.await();
					Thread.sleep(20);
				} catch (InterruptedException e) {
					// close all the same
				}
				engine.close();
			});
			closer.start();
			try {
				assertThatThrownBy(() -> engine.search(problem, 0L, () -> {
					searching.countDown();
					return false;
				})).as("threads " + threads).isInstanceOf(IllegalStateException.class);
			} finally {
				closer.join();
				engine.close();
			}
		}
	}
}
