package com.github.skjolber.packing.packer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxItemGroup;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResultBuilder;
import com.github.skjolber.packing.packer.bruteforce.BruteForcePackager;
import com.github.skjolber.packing.packer.bruteforce.FastBruteForcePackager;
import com.github.skjolber.packing.packer.laff.FastLargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.laff.LargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.plain.PlainPackager;

/**
 * A box item with a count of zero (or less) is refused by the result builder, as a container item with a count of zero is, both as a box item and
 * within a box item group. Before, the plain and LAFF packagers placed a box of it, and failed with an {@code ArrayIndexOutOfBoundsException}
 * (all packagers with a negative count).
 */
public class ZeroCountBoxItemTest {

	@Test
	public void boxItemWithoutBoxesIsRefused() {
		List<String> names = List.of("plain", "laff", "fastLaff", "bruteForce", "fastBruteForce");
		List<Supplier<AbstractPackager<?>>> packagers = List.of(
				() -> PlainPackager.newBuilder().build(),
				() -> LargestAreaFitFirstPackager.newBuilder().build(),
				() -> FastLargestAreaFitFirstPackager.newBuilder().build(),
				() -> BruteForcePackager.newBuilder().build(),
				() -> FastBruteForcePackager.newBuilder().build());

		for (int p = 0; p < packagers.size(); p++) {
			for (int count : new int[] {0, -1}) {
				for (boolean groups : new boolean[] {false, true}) {
					Container container = Container.newBuilder().withId("c").withSize(5, 1, 1).withMaxLoadWeight(100).build();

					BoxItem a = new BoxItem(Box.newBuilder().withId("A").withSize(2, 1, 1).withWeight(1).build(), 1);
					BoxItem z = new BoxItem(Box.newBuilder().withId("Z").withSize(1, 1, 1).withWeight(1).build(), count);
					BoxItem b = new BoxItem(Box.newBuilder().withId("B").withSize(2, 1, 1).withWeight(1).build(), 1);

					try (AbstractPackager<?> packager = packagers.get(p).get()) {
						PackagerResultBuilder builder = packager.newResultBuilder()
								.withContainerItems(List.of(new ContainerItem(container, 1)))
								.withMaxContainerCount(1);
						if(groups) {
							builder.withBoxItemGroups(List.of(new BoxItemGroup("AZ", new ArrayList<>(List.of(a, z))), new BoxItemGroup("B", new ArrayList<>(List.of(b)))));
						} else {
							builder.withBoxItems(new ArrayList<>(List.of(a, z, b)));
						}
						assertThatThrownBy(builder::build)
								.as(names.get(p) + " count=" + count + " groups=" + groups)
								.isInstanceOf(IllegalStateException.class)
								.hasMessageContaining("Expected one or more count for every box item")
								.hasMessageContaining("box Z");
					}
				}
			}
		}
	}
}
