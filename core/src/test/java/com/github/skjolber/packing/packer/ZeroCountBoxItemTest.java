package com.github.skjolber.packing.packer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxItemGroup;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.packer.bruteforce.BruteForcePackager;
import com.github.skjolber.packing.packer.bruteforce.FastBruteForcePackager;
import com.github.skjolber.packing.packer.laff.FastLargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.laff.LargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.plain.PlainPackager;

/**
 * A box item with a count of zero (or less) is refused by the result builder, as a container item with a count of zero is, both as a box item and
 * within a box item group. Before, the plain and LAFF packagers placed a box of it (most often failing with an
 * {@code ArrayIndexOutOfBoundsException}), and a group with such an item could make the packagers reject their own result.
 */
public class ZeroCountBoxItemTest {

	static Stream<Arguments> packagers() {
		List<Arguments> arguments = new ArrayList<>();
		for (int count : new int[] {0, -1}) {
			for (boolean groups : new boolean[] {false, true}) {
				arguments.add(Arguments.of("plain", count, groups, (Supplier<AbstractPackager<?>>) () -> PlainPackager.newBuilder().build()));
				arguments.add(Arguments.of("laff", count, groups, (Supplier<AbstractPackager<?>>) () -> LargestAreaFitFirstPackager.newBuilder().build()));
				arguments.add(Arguments.of("fastLaff", count, groups, (Supplier<AbstractPackager<?>>) () -> FastLargestAreaFitFirstPackager.newBuilder().build()));
				arguments.add(Arguments.of("bruteForce", count, groups, (Supplier<AbstractPackager<?>>) () -> BruteForcePackager.newBuilder().build()));
				arguments.add(Arguments.of("fastBruteForce", count, groups, (Supplier<AbstractPackager<?>>) () -> FastBruteForcePackager.newBuilder().build()));
			}
		}
		return arguments.stream();
	}

	@ParameterizedTest(name = "{0} count={1} groups={2}")
	@MethodSource("packagers")
	void boxItemWithoutBoxesIsRefused(String name, int count, boolean groups, Supplier<AbstractPackager<?>> supplier) {
		Container container = Container.newBuilder().withId("c").withSize(5, 1, 1).withMaxLoadWeight(100).build();

		BoxItem a = new BoxItem(Box.newBuilder().withId("A").withSize(2, 1, 1).withWeight(1).build(), 1);
		BoxItem z = new BoxItem(Box.newBuilder().withId("Z").withSize(1, 1, 1).withWeight(1).build(), count);
		BoxItem b = new BoxItem(Box.newBuilder().withId("B").withSize(2, 1, 1).withWeight(1).build(), 1);

		try (AbstractPackager<?> packager = supplier.get()) {
			var builder = packager.newResultBuilder()
					.withContainerItems(List.of(new ContainerItem(container, 1)))
					.withMaxContainerCount(1)
					.withInterruptDuration(10000);
			if(groups) {
				builder.withBoxItemGroups(List.of(new BoxItemGroup("AZ", new ArrayList<>(List.of(a, z))), new BoxItemGroup("B", new ArrayList<>(List.of(b)))));
			} else {
				builder.withBoxItems(new ArrayList<>(List.of(a, z, b)));
			}
			assertThatThrownBy(builder::build)
					.isInstanceOf(IllegalStateException.class)
					.hasMessageContaining("Expected one or more count for every box item")
					.hasMessageContaining("box Z");
		}
	}
}
