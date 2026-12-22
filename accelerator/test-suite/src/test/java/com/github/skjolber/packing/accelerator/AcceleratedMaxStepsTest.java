package com.github.skjolber.packing.accelerator;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.packer.AbstractPackager;

/** The limit on the steps of the packager's own search, on the builders of the accelerated packagers and in the race with an accelerator. */
class AcceleratedMaxStepsTest {

	/** long enough that the accelerator does not join */
	private static final long GATE = 60_000L;

	private static PackagerResult pack(AbstractPackager<?> packager) {
		try (packager) {
			Container container = Container.newBuilder().withId("c").withEmptyWeight(1).withSize(5, 5, 5).withMaxLoadWeight(100).build();
			return packager.newResultBuilder()
					.withContainerItems(ContainerItem.newListBuilder().withContainer(container, 1).build())
					.withBoxItems(List.of(new BoxItem(Box.newBuilder().withId("a").withSize(3, 2, 2).withRotate3D().withWeight(1).build(), 6),
							new BoxItem(Box.newBuilder().withId("b").withSize(1, 1, 1).withRotate3D().withWeight(1).build(), 3)))
					.withMaxContainerCount(1)
					.build();
		}
	}

	private static AcceleratedBruteForcePackager all(long maxSteps) {
		return AcceleratedBruteForcePackager.newBuilder().withMaxSteps(maxSteps).withAccelerator(FlatEngine.newBuilder().withThreads(1).withTree(true).build()).withAcceleratorGate(GATE).build();
	}

	private static AcceleratedFastBruteForcePackager fast(long maxSteps) {
		return AcceleratedFastBruteForcePackager.newBuilder().withMaxSteps(maxSteps).withAccelerator(FlatEngine.newBuilder().withThreads(1).build()).withAcceleratorGate(GATE).build();
	}

	@Test
	void limitsThePackagersOwnSearch() {
		assertThat(pack(all(3)).isTimeout()).isTrue();
		assertThat(pack(all(1L << 30)).isTimeout()).isFalse();
		assertThat(pack(fast(3)).isTimeout()).isTrue();
		assertThat(pack(fast(1L << 30)).isTimeout()).isFalse();
	}
}
