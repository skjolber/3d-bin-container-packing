package com.github.skjolber.packing.packer.bruteforce;

import java.util.concurrent.atomic.AtomicLong;

import com.github.skjolber.packing.api.interrupt.PackagerInterruptSupplier;

/**
 * Interrupts a search after a number of steps, or when its delegate does. The searches ask once per step, so on a single thread the same input
 * always ends at the same step.
 */
final class StepLimitPackagerInterruptSupplier implements PackagerInterruptSupplier {

	private final PackagerInterruptSupplier delegate;
	/** the steps left; the threads of a parallel search share them */
	private final AtomicLong remaining;

	StepLimitPackagerInterruptSupplier(PackagerInterruptSupplier delegate, long maxSteps) {
		this.delegate = delegate;
		this.remaining = new AtomicLong(maxSteps);
	}

	@Override
	public boolean getAsBoolean() {
		return remaining.getAndDecrement() <= 0L || delegate.getAsBoolean();
	}
}
