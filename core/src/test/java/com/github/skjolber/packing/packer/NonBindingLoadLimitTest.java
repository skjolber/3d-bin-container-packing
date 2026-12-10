package com.github.skjolber.packing.packer;

import static com.github.skjolber.packing.test.ascii.PackagerResultFigures.figure;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.packer.laff.FastLargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.laff.LargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.plain.PlainPackager;
import com.github.skjolber.packing.test.assertj.StackPlacementAssert;

/**
 * A load limit which never binds does not change where boxes are placed: with a limit on one box, the plain and LAFF packagers place
 * every box as without it. A limit on any box switches to the load aware placement controls, which must then try the positions in
 * the same order as the others, as ties keep the position found first.
 */
public class NonBindingLoadLimitTest {

	private static final int SEEDS = 200;

	/**
	 * Two boxes of 3×5×5 in a 9×8×9 container. The second box ties at (3,0,0) as 3×5×5 and at (0,5,0) as 5×3×5 (same volume, weight,
	 * footprint and z), so the position tried first wins: the first rotation at each point, before the other rotations, both without
	 * and with a load limit (before, the load aware controls tried every rotation at the first point, and placed it at (0,5,0)).
	 */
	@Test
	public void tieBetweenRotations() {
		try (PlainPackager packager = PlainPackager.newBuilder().build()) {
			PackagerResult without = packTwoBoxes(packager, false);
			PackagerResult with = packTwoBoxes(packager, true);
			// <figure>
			//        /-----------/-----------|       z                                 y                                 z
			//   z   /           /           /|       5 +-----------+-----------+       5 +-----------+-----------+       5 +-------------------+
			//      /           /           / |         |           |           |         |           |           |         |                   |
			//   | /           /           /  |         |           |           |         |           |           |         |                   |
			//   |/           /           /   |         |           |           |         |           |           |         |                   |
			// 5 |-----------|-----------|    |         |           |           |         |           |           |         |                   |
			//   |           |           |    |   y     |    box    |    box    |         |    box    |    box    |         |        box        |
			//   |           |           |    |         |           |           |         |           |           |         |                   |
			//   |           |           |    | /       |           |           |         |           |           |         |                   |
			//   |           |           |    |/        |           |           |         |           |           |         |                   |
			//   |    box    |    box    |    | 5       |           |           |         |           |           |         |                   |
			//   |           |           |   /        0 +-----------+-----------+       0 +-----------+-----------+       0 +-------------------+
			//   |           |           |  /           0           3           6   x     0           3           6   x     0                   5   y
			//   |           |           | /
			//   |           |           |/
			// 0 |-----------|-----------|-- x
			//   0           3           6
			// </figure>
			figure(with);

			assertThat(describe(with)).isEqualTo(describe(without));
			List<Placement> placements = with.get(0).getStack().getPlacements();
			assertThat(placements).hasSize(2);
			StackPlacementAssert.assertThat(placements.get(1)).isAt(3, 0, 0);
			assertThat(placements.get(1).getStackValue().getDx()).isEqualTo(3);
		}
	}

	private static PackagerResult packTwoBoxes(PlainPackager packager, boolean limit) {
		Box.Builder builder = Box.newBuilder().withId("box").withSize(3, 5, 5).withRotate3D().withWeight(4);
		if(limit) {
			builder.withMaxLoadWeight(Long.MAX_VALUE);
		}
		Container container = Container.newBuilder().withDescription("container").withSize(9, 8, 9).withEmptyWeight(1).withMaxLoadWeight(1_000).build();
		return packager.newResultBuilder()
				.withContainerItems(ContainerItem.newListBuilder().withContainer(container, 1).build())
				.withMaxContainerCount(1)
				.withBoxItems(List.of(new BoxItem(builder.build(), 2)))
				.build();
	}

	@Test
	public void randomOrders() {
		List<Supplier<AbstractPackager<?>>> packagers = List.of(
				() -> PlainPackager.newBuilder().build(),
				() -> PlainPackager.newBuilder().withCalculateSupport(true).build(),
				() -> LargestAreaFitFirstPackager.newBuilder().build(),
				() -> LargestAreaFitFirstPackager.newBuilder().withCalculateSupport(true).build(),
				() -> FastLargestAreaFitFirstPackager.newBuilder().build());
		List<String> differences = new ArrayList<>();
		for (Supplier<AbstractPackager<?>> supplier : packagers) {
			try (AbstractPackager<?> packager = supplier.get()) {
				for (int seed = 0; seed < SEEDS; seed++) {
					String without = describe(pack(packager, seed, false));
					String with = describe(pack(packager, seed, true));
					if(!without.equals(with)) {
						differences.add(packager.getClass().getSimpleName() + " seed " + seed + "\n  without: " + without + "\n  with:    " + with);
					}
				}
			}
		}
		assertThat(differences).isEmpty();
	}

	private static PackagerResult pack(AbstractPackager<?> packager, long seed, boolean limit) {
		Random random = new Random(seed);
		int count = 2 + random.nextInt(5);
		List<BoxItem> items = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			Box.Builder builder = Box.newBuilder()
					.withId("box-" + i)
					.withSize(1 + random.nextInt(6), 1 + random.nextInt(6), 1 + random.nextInt(6))
					.withRotate3D()
					.withWeight(1 + random.nextInt(5));
			if(limit && i == 0) {
				builder.withMaxLoadWeight(Long.MAX_VALUE);
			}
			items.add(new BoxItem(builder.build(), 1 + random.nextInt(3)));
		}
		Container container = Container.newBuilder()
				.withDescription("container")
				.withSize(6 + random.nextInt(5), 6 + random.nextInt(5), 6 + random.nextInt(5))
				.withEmptyWeight(1)
				.withMaxLoadWeight(1_000)
				.build();
		return packager.newResultBuilder()
				.withContainerItems(ContainerItem.newListBuilder().withContainer(container, 4).build())
				.withMaxContainerCount(4)
				.withBoxItems(items)
				.build();
	}

	private static String describe(PackagerResult result) {
		StringBuilder builder = new StringBuilder();
		builder.append(result.isSuccess());
		for (int c = 0; c < result.size(); c++) {
			builder.append(" |");
			for (Placement placement : result.get(c).getStack().getPlacements()) {
				builder.append(' ').append(placement.getStackValue().getBox().getId())
						.append('@').append(placement.getAbsoluteX()).append(',').append(placement.getAbsoluteY()).append(',').append(placement.getAbsoluteZ())
						.append(':').append(placement.getStackValue().getDx()).append('x').append(placement.getStackValue().getDy()).append('x').append(placement.getStackValue().getDz());
			}
		}
		return builder.toString();
	}
}
