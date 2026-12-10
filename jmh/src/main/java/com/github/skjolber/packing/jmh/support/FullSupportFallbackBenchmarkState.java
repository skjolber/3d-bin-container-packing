package com.github.skjolber.packing.jmh.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.packer.laff.LargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.plain.PlainPackager;

/**
 * JMH state for {@link FullSupportFallbackBenchmark}: 20 random box types (200-599 × 200-599 × 100-499, rotatable), 25 of each, in
 * containers of 6000 × 2400 × 2400, packed with full support required.
 */
@State(Scope.Benchmark)
public class FullSupportFallbackBenchmarkState {

	private PlainPackager plainPackager;
	private LargestAreaFitFirstPackager laffPackager;
	private List<ContainerItem> containers;
	private List<BoxItem> items;

	@Setup(Level.Trial)
	public void init() {
		plainPackager = PlainPackager.newBuilder().withRequireFullSupport(true).build();
		laffPackager = LargestAreaFitFirstPackager.newBuilder().withRequireFullSupport(true).build();
		containers = ContainerItem.newListBuilder()
				.withContainer(Container.newBuilder()
						.withDescription("container")
						.withEmptyWeight(25)
						.withSize(6000, 2400, 2400)
						.withMaxLoadWeight(10_000_000)
						.build(), 4)
				.build();
		items = createItems();
	}

	public static List<BoxItem> createItems() {
		Random random = new Random(2);
		List<BoxItem> items = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			Box box = Box.newBuilder()
					.withId("t" + i)
					.withSize(200 + random.nextInt(400), 200 + random.nextInt(400), 100 + random.nextInt(400))
					.withWeight(1 + random.nextInt(20))
					.withRotate3D()
					.build();
			items.add(new BoxItem(box, 25));
		}
		return items;
	}

	@TearDown(Level.Trial)
	public void shutdown() {
		plainPackager.close();
		laffPackager.close();
	}

	public PlainPackager getPlainPackager() {
		return plainPackager;
	}

	public LargestAreaFitFirstPackager getLaffPackager() {
		return laffPackager;
	}

	public List<ContainerItem> getContainers() {
		return containers;
	}

	public List<BoxItem> getItems() {
		return items;
	}
}
