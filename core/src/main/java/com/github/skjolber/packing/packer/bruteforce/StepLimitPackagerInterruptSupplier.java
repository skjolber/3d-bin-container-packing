package com.github.skjolber.packing.packer.bruteforce;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;

import com.github.skjolber.packing.api.interrupt.PackagerInterruptSupplier;

/**
 * Interrupts a search which needs more than a number of steps, or when its delegate does. Only the searches take steps ({@link #step}), where they
 * do their work, so on a single thread the same input always ends at the same step. Asking whether to stop ({@link #getAsBoolean()}) takes none, and
 * a search which ends with its last step is not interrupted.
 */
public final class StepLimitPackagerInterruptSupplier implements PackagerInterruptSupplier {

	private final PackagerInterruptSupplier delegate;
	/** the steps left, below zero once a step was refused; the threads of a parallel search share them */
	private final AtomicLong remaining;

	StepLimitPackagerInterruptSupplier(PackagerInterruptSupplier delegate, long maxSteps) {
		this(delegate, new AtomicLong(maxSteps));
	}

	private StepLimitPackagerInterruptSupplier(PackagerInterruptSupplier delegate, AtomicLong remaining) {
		this.delegate = delegate;
		this.remaining = remaining;
	}

	/**
	 * Take a step of a search.
	 *
	 * @return whether the search must stop instead: no step is left, or it is interrupted
	 */
	public static boolean step(PackagerInterruptSupplier interrupt) {
		if(interrupt instanceof StepLimitPackagerInterruptSupplier limit) {
			// a search which must stop anyway takes no step from the others
			return limit.delegate.getAsBoolean() || limit.remaining.getAndDecrement() <= 0L;
		}
		return interrupt.getAsBoolean();
	}

	/** @return an interrupt which also stops on the condition, and takes its steps from the same limit, if any */
	public static PackagerInterruptSupplier or(BooleanSupplier condition, PackagerInterruptSupplier interrupt) {
		if(interrupt instanceof StepLimitPackagerInterruptSupplier limit) {
			PackagerInterruptSupplier delegate = limit.delegate;
			return new StepLimitPackagerInterruptSupplier(() -> condition.getAsBoolean() || delegate.getAsBoolean(), limit.remaining);
		}
		return () -> condition.getAsBoolean() || interrupt.getAsBoolean();
	}

	@Override
	public boolean getAsBoolean() {
		return remaining.get() < 0L || delegate.getAsBoolean();
	}
}
