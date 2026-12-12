package com.github.skjolber.packing.jmh.support;

import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.Warmup;

import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.packer.AbstractPackager;

/**
 * Full support required, where the placement controls often find no box fully supported at a free point and try the positions on top
 * of a single box below (the fallback of {@code FullSupportPlacementControls}): 500 boxes in two containers, of which the plain packager
 * places 364 with the fallback.
 *
 * @see FullSupportFallbackBenchmarkState
 */
@Fork(value = 1, warmups = 1)
@Warmup(iterations = 1, time = 15, timeUnit = TimeUnit.SECONDS)
@BenchmarkMode(Mode.Throughput)
@Measurement(iterations = 1, time = 30, timeUnit = TimeUnit.SECONDS)
public class FullSupportFallbackBenchmark {

	@Benchmark
	public int plainPackager(FullSupportFallbackBenchmarkState state) {
		return pack(state.getPlainPackager(), state);
	}

	@Benchmark
	public int laffPackager(FullSupportFallbackBenchmarkState state) {
		return pack(state.getLaffPackager(), state);
	}

	private static int pack(AbstractPackager<?> packager, FullSupportFallbackBenchmarkState state) {
		PackagerResult result = packager.newResultBuilder()
				.withContainerItems(state.getContainers())
				.withMaxContainerCount(4)
				.withBoxItems(state.getItems())
				.build();
		int count = 0;
		for (int i = 0; i < result.size(); i++) {
			count += result.get(i).getStack().size();
		}
		return count;
	}
}
