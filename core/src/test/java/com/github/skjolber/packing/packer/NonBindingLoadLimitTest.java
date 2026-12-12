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
import com.github.skjolber.packing.api.BoxItemGroup;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerAccess;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.Order;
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
	 * footprint and z), so the position tried first wins: every rotation at the first point, before the next point, both without
	 * and with a load limit (before, the other controls tried the first rotation at every point, and placed it at (3,0,0)).
	 */
	@Test
	public void tieBetweenRotations() {
		try (PlainPackager packager = PlainPackager.newBuilder().build()) {
			PackagerResult without = packTwoBoxes(packager, false);
			PackagerResult with = packTwoBoxes(packager, true);
			// <figure>
			//           /-------------------|       z                             y                             z
			//          /        box        /|       5 +-----------+-------+       8 +-------------------+       5 +-------------------+-----------+
			//         /                   / |         |           |       |         |                   |         |                   |           |
			//        /-----------|-------|  |         |           |       |         |                   |         |                   |           |
			//   z   /           /|       |  |         |           |       |         |        box        |         |                   |           |
			//      /           / |       |  |         |           |       |         |                   |         |                   |           |
			//   | /           /  |       |  |   y     |    box    |  box  |         |                   |         |        box        |    box    |
			//   |/           /   |       |  |         |           |       |       5 +-----------+-------+         |                   |           |
			// 5 |-----------|    |       |  | /       |           |       |         |           |                 |                   |           |
			//   |           |    |       |  |/        |           |       |         |           |                 |                   |           |
			//   |           |    |       |  | 8       |           |       |         |           |                 |                   |           |
			//   |           |    |       | /        0 +-----------+-------+         |           |               0 +-------------------+-----------+
			//   |           |    |       |/           0           3       5   x     |    box    |                 0                   5           8   y
			//   |    box    |    |-------| 5                                        |           |
			//   |           |   /       /                                           |           |
			//   |           |  /       /                                            |           |
			//   |           | /       /                                             |           |
			//   |           |/       /                                            0 +-----------+
			// 0 |-----------|---------- x                                           0           3       5   x
			//   0           3       5
			// </figure>
			figure(with);

			assertThat(describe(with)).isEqualTo(describe(without));
			List<Placement> placements = with.get(0).getStack().getPlacements();
			assertThat(placements).hasSize(2);
			StackPlacementAssert.assertThat(placements.get(1)).isAt(0, 5, 0);
			assertThat(placements.get(1).getStackValue().getDx()).isEqualTo(5);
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
		assertThat(differences(packagers, "items")).isEmpty();
	}

	/**
	 * With full support required, boxes which are not fully supported at a point are tried on top of single boxes below (the
	 * fallback), also where boxes must be insertable after the boxes already placed: with a box item order (also with a door), groups
	 * or extraction orders.
	 */
	@Test
	public void fullSupport() {
		List<Supplier<AbstractPackager<?>>> packagers = List.of(
				() -> PlainPackager.newBuilder().withRequireFullSupport(true).build(),
				() -> LargestAreaFitFirstPackager.newBuilder().withRequireFullSupport(true).build(),
				() -> FastLargestAreaFitFirstPackager.newBuilder().withRequireFullSupport(true).build());
		assertThat(differences(packagers, "items", "chronological", "front", "groups", "extraction")).isEmpty();
	}

	private static List<String> differences(List<Supplier<AbstractPackager<?>>> packagers, String... variants) {
		List<String> differences = new ArrayList<>();
		for (Supplier<AbstractPackager<?>> supplier : packagers) {
			try (AbstractPackager<?> packager = supplier.get()) {
				for (String variant : variants) {
					for (int seed = 0; seed < SEEDS; seed++) {
						String without = describe(pack(packager, seed, false, variant));
						String with = describe(pack(packager, seed, true, variant));
						if(!without.equals(with)) {
							differences.add(packager.getClass().getSimpleName() + " " + variant + " seed " + seed + "\n  without: " + without + "\n  with:    " + with);
						}
					}
				}
			}
		}
		return differences;
	}

	private static PackagerResult pack(AbstractPackager<?> packager, long seed, boolean limit, String variant) {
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
			BoxItem boxItem = new BoxItem(builder.build(), 1 + random.nextInt(3));
			if(variant.equals("extraction")) {
				boxItem.withExtractionOrder(i % 3);
			}
			items.add(boxItem);
		}
		Container container = Container.newBuilder()
				.withDescription("container")
				.withSize(6 + random.nextInt(5), 6 + random.nextInt(5), 6 + random.nextInt(5))
				.withEmptyWeight(1)
				.withMaxLoadWeight(1_000)
				.withAccess(variant.equals("front") ? ContainerAccess.FRONT : ContainerAccess.ANY)
				.build();
		var builder = packager.newResultBuilder()
				.withContainerItems(ContainerItem.newListBuilder().withContainer(container, 4).build())
				.withMaxContainerCount(4);
		if(variant.equals("chronological") || variant.equals("front")) {
			builder.withOrder(Order.CHRONOLOGICAL_ALLOW_SKIPPING);
		}
		if(variant.equals("groups")) {
			List<BoxItemGroup> groups = new ArrayList<>();
			for (int g = 0; g * 2 < items.size(); g++) {
				groups.add(new BoxItemGroup("g" + g, new ArrayList<>(items.subList(g * 2, Math.min(items.size(), g * 2 + 2)))));
			}
			builder.withBoxItemGroups(groups);
		} else {
			builder.withBoxItems(items);
		}
		return builder.build();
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
