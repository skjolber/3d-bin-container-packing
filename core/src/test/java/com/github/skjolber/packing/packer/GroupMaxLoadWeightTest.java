package com.github.skjolber.packing.packer;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.github.skjolber.packing.api.packager.IntermediatePackagerResult;
import com.github.skjolber.packing.api.packager.strategy.PackagerSession;
import com.github.skjolber.packing.packer.laff.FastLargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.laff.LargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.plain.PlainPackager;

/**
 * A box item group which is heavier than the max load weight of a container does not fit the container, in any order,
 * also when it is the only group left: the container is attempted by a container packing strategy, and nothing is placed.
 *
 * <pre>
 *   group: [H] (weight 200)     container: max load weight 100     result: empty
 * </pre>
 */
public class GroupMaxLoadWeightTest {

	static Stream<Arguments> packagers() {
		Stream.Builder<Arguments> arguments = Stream.builder();
		for (Order order : Order.values()) {
			arguments.add(Arguments.of("plain", order, (Supplier<AbstractPackager<?>>) () -> PlainPackager.newBuilder().build()));
			arguments.add(Arguments.of("laff", order, (Supplier<AbstractPackager<?>>) () -> LargestAreaFitFirstPackager.newBuilder().build()));
			arguments.add(Arguments.of("fastLaff", order, (Supplier<AbstractPackager<?>>) () -> FastLargestAreaFitFirstPackager.newBuilder().build()));
		}
		return arguments.build();
	}

	@ParameterizedTest(name = "{0} {1}")
	@MethodSource("packagers")
	void groupHeavierThanTheContainerDoesNotFit(String name, Order order, Supplier<AbstractPackager<?>> supplier) throws Exception {
		List<BoxItemGroup> groups = List.of(new BoxItemGroup("heavy", List.of(new BoxItem(Box.newBuilder().withId("H").withSize(1, 1, 1).withWeight(200).build(), 1))));
		Container container = Container.newBuilder().withId("light").withSize(5, 5, 5).withMaxLoadWeight(100).build();

		try (AbstractPackager<?> packager = supplier.get()) {
			PackagerSession session = packager.createSession(new PackagerInput(null, groups, List.of(new ContainerItem(container, 1)), 1, order), () -> false);

			IntermediatePackagerResult result = session.attempt(0, null, false);

			assertThat(result == null || result.isEmpty()).as("result %s", result).isTrue();
			assertThat(session.countRemainingBoxes()).isEqualTo(1);
		}
	}
}
