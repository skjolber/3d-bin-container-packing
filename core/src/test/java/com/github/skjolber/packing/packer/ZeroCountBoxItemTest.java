package com.github.skjolber.packing.packer;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.github.skjolber.packing.api.Order;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.packer.bruteforce.BruteForcePackager;
import com.github.skjolber.packing.packer.bruteforce.FastBruteForcePackager;
import com.github.skjolber.packing.packer.laff.FastLargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.laff.LargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.plain.PlainPackager;
import com.github.skjolber.packing.test.assertj.PackagerResultAssert;

/**
 * A box item with a count of zero places no boxes, in any order, also in a box item group: A (2x1x1), Z (1x1x1, count 0)
 * and B (2x1x1).
 *
 * <pre>
 *   one container (5x1x1):       [A A B B .]
 *   two containers (2x1x1 each): [A A]  [B B]
 * </pre>
 */
public class ZeroCountBoxItemTest {

	static Stream<Arguments> packagers() {
		List<Arguments> arguments = new ArrayList<>();
		for (Order order : Order.values()) {
			for (boolean groups : new boolean[] {false, true}) {
				arguments.add(Arguments.of("plain", order, groups, (Supplier<AbstractPackager<?>>) () -> PlainPackager.newBuilder().build()));
				arguments.add(Arguments.of("laff", order, groups, (Supplier<AbstractPackager<?>>) () -> LargestAreaFitFirstPackager.newBuilder().build()));
				arguments.add(Arguments.of("fastLaff", order, groups, (Supplier<AbstractPackager<?>>) () -> FastLargestAreaFitFirstPackager.newBuilder().build()));
				arguments.add(Arguments.of("bruteForce", order, groups, (Supplier<AbstractPackager<?>>) () -> BruteForcePackager.newBuilder().build()));
				arguments.add(Arguments.of("fastBruteForce", order, groups, (Supplier<AbstractPackager<?>>) () -> FastBruteForcePackager.newBuilder().build()));
			}
		}
		return arguments.stream();
	}

	@ParameterizedTest(name = "{0} {1} groups={2}")
	@MethodSource("packagers")
	void zeroCountBoxItemPlacesNothingInOneContainer(String name, Order order, boolean groups, Supplier<AbstractPackager<?>> supplier) {
		Container container = Container.newBuilder().withId("c").withSize(5, 1, 1).withMaxLoadWeight(100).build();

		PackagerResult result = pack(supplier, order, groups, container, 1);

		PackagerResultAssert.assertThat(result).isSuccess().hasContainerCount(1);
		assertThat(ids(result.get(0))).containsExactlyInAnyOrder("A", "B");
	}

	@ParameterizedTest(name = "{0} {1} groups={2}")
	@MethodSource("packagers")
	void zeroCountBoxItemPlacesNothingInTwoContainers(String name, Order order, boolean groups, Supplier<AbstractPackager<?>> supplier) {
		Container container = Container.newBuilder().withId("c").withSize(2, 1, 1).withMaxLoadWeight(100).build();

		PackagerResult result = pack(supplier, order, groups, container, 2);

		PackagerResultAssert.assertThat(result).isSuccess().hasContainerCount(2);
		assertThat(List.of(ids(result.get(0)), ids(result.get(1)))).containsExactlyInAnyOrder(List.of("A"), List.of("B"));
	}

	private static PackagerResult pack(Supplier<AbstractPackager<?>> supplier, Order order, boolean groups, Container container, int containerCount) {
		BoxItem a = new BoxItem(Box.newBuilder().withId("A").withSize(2, 1, 1).withWeight(1).build(), 1);
		BoxItem z = new BoxItem(Box.newBuilder().withId("Z").withSize(1, 1, 1).withWeight(1).build(), 0);
		BoxItem b = new BoxItem(Box.newBuilder().withId("B").withSize(2, 1, 1).withWeight(1).build(), 1);

		try (AbstractPackager<?> packager = supplier.get()) {
			var builder = packager.newResultBuilder()
					.withContainerItems(List.of(new ContainerItem(container, containerCount)))
					.withMaxContainerCount(containerCount)
					.withOrder(order)
					.withInterruptDuration(10000);
			if(groups) {
				builder.withBoxItemGroups(List.of(new BoxItemGroup("AZ", new ArrayList<>(List.of(a, z))), new BoxItemGroup("B", new ArrayList<>(List.of(b)))));
			} else {
				builder.withBoxItems(new ArrayList<>(List.of(a, z, b)));
			}
			return builder.build();
		}
	}

	private static List<String> ids(Container container) {
		List<String> ids = new ArrayList<>();
		for (Placement placement : container.getStack().getPlacements()) {
			ids.add(placement.getBoxItem().getBox().getId());
		}
		return ids;
	}
}
