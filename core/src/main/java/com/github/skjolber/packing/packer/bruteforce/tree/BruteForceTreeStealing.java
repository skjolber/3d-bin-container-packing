package com.github.skjolber.packing.packer.bruteforce.tree;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.UnaryOperator;

import com.github.skjolber.packing.api.PackagerException;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptSupplier;
import com.github.skjolber.packing.api.interrupt.PackagerInterruptedException;
import com.github.skjolber.packing.api.packager.IntermediatePackagerResultComparator;
import com.github.skjolber.packing.iterator.AbstractBoxItemPermutationRotationIterator;
import com.github.skjolber.packing.iterator.DefaultBoxItemGroupPermutationRotationIterator;
import com.github.skjolber.packing.iterator.DefaultBoxItemPermutationRotationIterator;
import com.github.skjolber.packing.packer.bruteforce.BruteForceIntermediatePackagerResult;
import com.github.skjolber.packing.packer.bruteforce.StepLimitPackagerInterruptSupplier;

/**
 * The search of a container's orders as one tree on several threads, with work stealing: the calling thread searches the whole tree, and once it
 * has searched a while the others steal the shallowest subtree a thread has still to search (see {@link BruteForceTreeStealableState}), and
 * so on until no thread has work. The threads share their best arrangement for pruning; a complete result stops the others. The results compare by the result comparator,
 * then by their orders. The packagers supply the search of a part on a thread's own state ({@link Part}).
 */
public final class BruteForceTreeStealing {

	/** the search of a part of the tree on a thread's own point calculator and placements */
	public interface Part {

		BruteForceIntermediatePackagerResult search(int task, AbstractBoxItemPermutationRotationIterator threadIterator, PackagerInterruptSupplier interrupt,
				BruteForceTreeWork work, BruteForceTreeSharedBest shared, BruteForceTreeTables[] tables, BruteForceTreeStealableState state)
				throws PackagerInterruptedException;
	}

	private BruteForceTreeStealing() {
	}

	/**
	 * @param tasks the number of threads to search on
	 * @param iterator the container's iterator, which the threads fork
	 * @param completeBoxCount the number of boxes of a result which no other result can beat
	 * @param truncate the truncation of a result, or null
	 * @param holders per task, a holder of the tables of the thread's parts, kept over searches (see {@link BruteForceTreeTables#of}), or null
	 * @param wrap wraps a thread's task, for example to set a thread priority, or the identity
	 */
	@SuppressWarnings("unchecked")
	public static BruteForceIntermediatePackagerResult search(ExecutorService executorService, int tasks, AbstractBoxItemPermutationRotationIterator iterator, int[] insertAfterCounts,
			PackagerInterruptSupplier sourceInterrupt, int completeBoxCount, UnaryOperator<BruteForceIntermediatePackagerResult> truncate,
			IntermediatePackagerResultComparator comparator, Part part, BruteForceTreeTables[][] holders, UnaryOperator<Callable<BruteForceIntermediatePackagerResult>> wrap)
			throws PackagerInterruptedException {
		int[] counts = new int[iterator.getBoxItemStackValues().length];
		for (int value : iterator.getPermutations()) {
			counts[value]++;
		}
		int[] groupEnd = BruteForceTreeSearch.groupEnds(iterator.getPermutations(), insertAfterCounts, counts.length);
		BruteForceTreeStealableState[] states = new BruteForceTreeStealableState[tasks];
		for (int j = 0; j < tasks; j++) {
			states[j] = new BruteForceTreeStealableState();
		}
		// the parts being searched, or stolen and about to be: the search is done when there are none
		AtomicInteger active = new AtomicInteger(1);
		AtomicBoolean complete = new AtomicBoolean();
		AtomicBoolean failed = new AtomicBoolean();
		BruteForceTreeSharedBest shared = new BruteForceTreeSharedBest();
		PackagerInterruptSupplier interrupt = StepLimitPackagerInterruptSupplier.or(() -> failed.get() || complete.get(), sourceInterrupt);

		// the whole tree on the calling thread; the thieves on the executor service, once the search has gone on for a while (see
		// StealableState.STEAL_AFTER): a short search, as of a container whose first arrangements place every box, runs alone, without the
		// executor service's hand-off
		List<Future<BruteForceIntermediatePackagerResult>> futures = new ArrayList<>(0);
		ExecutorCompletionService<BruteForceIntermediatePackagerResult>[] completion = new ExecutorCompletionService[1];
		if(tasks > 1) {
			states[0].thieves = () -> {
				ExecutorCompletionService<BruteForceIntermediatePackagerResult> executorCompletionService = new ExecutorCompletionService<>(executorService);
				completion[0] = executorCompletionService;
				// an executor service which runs a task on the submitting thread (as a saturated pool with a caller-runs policy) would run the thief
				// inside the root search's submit: it could never finish, as the root part stays active; such a thief leaves its work to the others
				Thread caller = Thread.currentThread();
				for (int j = 1; j < tasks; j++) {
					int task = j;
					futures.add(executorCompletionService.submit(wrap.apply(() -> Thread.currentThread() == caller ? null
							: run(task, null, iterator, holders, states, counts, groupEnd, active, interrupt, complete, shared, truncate, comparator, completeBoxCount, part))));
				}
			};
		}
		BruteForceIntermediatePackagerResult best = null;
		try {
			best = run(0, BruteForceTreeWork.ROOT, iterator, holders, states, counts, groupEnd, active, interrupt, complete, shared, truncate, comparator, completeBoxCount, part);
		} catch (RuntimeException | Error e) {
			failed.set(true);
			throw e;
		} finally {
			// the thieves are started by the calling thread only, so the futures are all there
			try {
				for (int j = 0; j < futures.size(); j++) {
					try {
						BruteForceIntermediatePackagerResult result = completion[0].take().get();
						if(result != null && (best == null || compare(comparator, best, result) < 0)) {
							best = result;
						}
					} catch (ExecutionException e) {
						failed.set(true);
						Throwable cause = e.getCause();
						if(cause instanceof PackagerInterruptedException) {
							if(complete.get()) {
								// another thread placed all the boxes after this one was stopped
								continue;
							}
							throw (PackagerInterruptedException)cause;
						}
						throw new PackagerException(cause);
					} catch (InterruptedException e) {
						failed.set(true);
						throw new PackagerInterruptedException();
					}
				}
			} finally {
				for (Future<BruteForceIntermediatePackagerResult> future : futures) {
					future.cancel(true);
				}
			}
		}
		// all the boxes placed is a result, also when a thread was stopped meanwhile
		if(!complete.get() && sourceInterrupt.getAsBoolean()) {
			throw new PackagerInterruptedException();
		}
		return best;
	}

	/**
	 * A thread's search: its first part (the whole tree for the calling thread, none for a thief), then the parts it steals.
	 */
	private static BruteForceIntermediatePackagerResult run(int task, BruteForceTreeWork first, AbstractBoxItemPermutationRotationIterator iterator,
			BruteForceTreeTables[][] holders, BruteForceTreeStealableState[] states, int[] counts, int[] groupEnd, AtomicInteger active, PackagerInterruptSupplier interrupt,
			AtomicBoolean complete, BruteForceTreeSharedBest shared, UnaryOperator<BruteForceIntermediatePackagerResult> truncate, IntermediatePackagerResultComparator comparator,
			int completeBoxCount, Part part) throws PackagerInterruptedException {
		BruteForceTreeStealableState state = states[task];
		AbstractBoxItemPermutationRotationIterator threadIterator = iterator instanceof DefaultBoxItemPermutationRotationIterator defaultIterator ? defaultIterator.fork()
				: ((DefaultBoxItemGroupPermutationRotationIterator)iterator).fork();
		BruteForceTreeTables[] tables = holders != null ? holders[task] : new BruteForceTreeTables[1];
		BruteForceIntermediatePackagerResult best = null;
		BruteForceTreeWork work = first;
		while (true) {
			if(work == null) {
				if(interrupt.getAsBoolean()) {
					break;
				}
				// steal from the thread with the shallowest work, or wait for one to have some
				work = steal(states, state, counts, groupEnd, active);
				if(work == null) {
					if(active.get() == 0) {
						break;
					}
					LockSupport.parkNanos(50_000L);
					continue;
				}
			}
			int[] order = BruteForceTreeSearch.firstOrder(threadIterator, work.prefixTypes);
			if(threadIterator instanceof DefaultBoxItemPermutationRotationIterator defaultIterator) {
				defaultIterator.setPermutation(order);
			} else {
				((DefaultBoxItemGroupPermutationRotationIterator)threadIterator).setPermutation(order);
			}
			try {
				BruteForceIntermediatePackagerResult result = part.search(task, threadIterator, interrupt, work, shared, tables, state);
				if(truncate != null) {
					result = truncate.apply(result);
				}
				if(result != null && !result.isEmpty() && (best == null || compare(comparator, best, result) < 0)) {
					best = result;
				}
				if(result != null && result.getBoxCount() >= completeBoxCount) {
					complete.set(true);
				}
			} catch (PackagerInterruptedException e) {
				if(!complete.get()) {
					throw e;
				}
				// stopped: another thread is complete
			} finally {
				synchronized (state.lock) {
					state.active = false;
					state.depth = 0;
				}
				active.decrementAndGet();
			}
			work = null;
		}
		return best;
	}

	/** steal work from another thread: the shallowest work of any (the thief's own state is not active) */
	private static BruteForceTreeWork steal(BruteForceTreeStealableState[] states, BruteForceTreeStealableState own, int[] counts, int[] groupEnd,
			AtomicInteger active) {
		for (BruteForceTreeStealableState state : states) {
			if(state == own) {
				continue;
			}
			BruteForceTreeWork work = state.steal(counts, groupEnd, active);
			if(work != null) {
				return work;
			}
		}
		return null;
	}

	/**
	 * @return the comparison of two results of parts of a search, as on one thread: by the result comparator, then the first order
	 */
	private static int compare(IntermediatePackagerResultComparator comparator, BruteForceIntermediatePackagerResult a, BruteForceIntermediatePackagerResult b) {
		int compare = comparator.compare(a, b);
		if(compare != 0) {
			return compare;
		}
		// equal: the earlier order wins, i.e. compares as the better (greater)
		return -Arrays.compare(a.getPermutationRotationIteratorForState().getPermutations(), b.getPermutationRotationIteratorForState().getPermutations());
	}
}
