package com.github.skjolber.packing.packer;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxItemGroup;
import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerAccess;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.Order;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.api.Stack;
import com.github.skjolber.packing.api.packager.BoxItemComparator;
import com.github.skjolber.packing.api.packager.BoxItemSource;
import com.github.skjolber.packing.api.packager.control.placement.PlacementComparator;
import com.github.skjolber.packing.api.packager.control.placement.PlacementControls;
import com.github.skjolber.packing.api.packager.control.placement.PlacementControlsBuilder;
import com.github.skjolber.packing.api.packager.control.placement.PlacementControlsBuilderFactory;
import com.github.skjolber.packing.api.packager.control.point.PointControls;
import com.github.skjolber.packing.api.point.Point;
import com.github.skjolber.packing.api.point.PointCalculator;
import com.github.skjolber.packing.api.point.PointSource;
import com.github.skjolber.packing.packer.laff.FastLargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.laff.LargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.plain.PlainPackager;

/**
 * The fallback of {@link FullSupportPlacementControls} (positions on top of a single placement below, when no box is fully supported at
 * the origin of a point) chooses the same positions as its first implementation, which is kept here as a reference: random orders are
 * packed with full support by the plain and LAFF packagers, once with the reference, with the default and with a position-sensitive
 * ranking, and with the checks of insertion order (box item order, groups, extraction order, container access).
 */
public class FullSupportFallbackReferenceTest {

	private static final int SEEDS = 150;

	// prefers lower x, then lower y, then lower z: the fallback's positions of a box rank differently
	private static final PlacementComparator LOWER_X_Y_Z = (a, b) -> {
		int r = Integer.compare(b.getAbsoluteX(), a.getAbsoluteX());
		if(r != 0) {
			return r;
		}
		r = Integer.compare(b.getAbsoluteY(), a.getAbsoluteY());
		if(r != 0) {
			return r;
		}
		return Integer.compare(b.getAbsoluteZ(), a.getAbsoluteZ());
	};

	private static final String[] VARIANTS = { "items", "chronological", "groups", "extraction", "front" };

	@Test
	public void placesAsReference() {
		int[] fallbacks = new int[1];
		int compared = 0;
		for (int ranking = 0; ranking < 2; ranking++) {
			for (int kind = 0; kind < 3; kind++) {
				try (AbstractPackager<?> packager = packager(kind, ranking, null); AbstractPackager<?> reference = packager(kind, ranking, fallbacks)) {
					for (String variant : VARIANTS) {
						for (int seed = 0; seed < SEEDS; seed++) {
							String name = packager.getClass().getSimpleName() + " ranking " + ranking + " " + variant + " seed " + seed;
							assertThat(describe(pack(packager, variant, seed))).as(name).isEqualTo(describe(pack(reference, variant, seed)));
							compared++;
						}
					}
				}
			}
		}
		// the fallback placed boxes, so it was compared
		assertThat(fallbacks[0]).as("fallback placements in %d results", compared).isGreaterThan(100);
	}

	private static AbstractPackager<?> packager(int kind, int ranking, int[] fallbacks) {
		PlacementControlsBuilderFactoryBuilder controls = new PlacementControlsBuilderFactoryBuilder().withRequireFullSupport(true);
		PlacementControlsBuilderFactoryBuilder first = new PlacementControlsBuilderFactoryBuilder().withRequireFullSupport(true);
		if(ranking == 1) {
			controls.withPlacementComparator(LOWER_X_Y_Z);
			first.withPlacementComparator(LOWER_X_Y_Z);
		}
		PlacementControlsBuilderFactory factory = reference(controls.build(), fallbacks);
		PlacementControlsBuilderFactory firstFactory = reference(first.buildFirst(), fallbacks);
		switch (kind) {
			case 0:
				return PlainPackager.newBuilder().withPlacementControlsBuilderFactory(factory).build();
			case 1:
				return LargestAreaFitFirstPackager.newBuilder().withPlacementControlsBuilderFactory(factory).withFirstPlacementControlsBuilderFactory(firstFactory).build();
			default:
				return FastLargestAreaFitFirstPackager.newBuilder().withPlacementControlsBuilderFactory(factory).withFirstPlacementControlsBuilderFactory(firstFactory).build();
		}
	}

	/**
	 * @param fallbacks null for the controls of the library, otherwise the reference controls, which count the placements of the fallback
	 */
	private static PlacementControlsBuilderFactory reference(PlacementControlsBuilderFactory factory, int[] fallbacks) {
		if(fallbacks == null) {
			return factory;
		}
		LoadAwarePlacementControlsBuilderFactory f = (LoadAwarePlacementControlsBuilderFactory)factory;
		return new LoadAwarePlacementControlsBuilderFactory(f.comparatorBuilderFactory, f.boxItemComparator, f.calculateSupport, f.requireFullSupport) {
			@Override
			public PlacementControlsBuilder createPlacementControlsBuilder() {
				return new LoadAwarePlacementControlsBuilder() {
					@Override
					public PlacementControls build() {
						PlacementControls controls = super.build();
						if(controls.getClass() == FullSupportPlacementControls.class) {
							return new ReferenceFullSupportPlacementControls(boxItems, pointControls, pointCalculator, container, stack, order,
									((FullSupportPlacementControls)controls).placementComparator, boxItemComparator, fallbacks);
						}
						return controls;
					}
				}
						.withPlacementComparatorBuilderFactory(comparatorBuilderFactory)
						.withBoxItemComparator(boxItemComparator)
						.withStability(calculateSupport, requireFullSupport);
			}
		};
	}

	private static PackagerResult pack(AbstractPackager<?> packager, String variant, int seed) {
		Random random = new Random(seed);
		List<BoxItem> items = new ArrayList<>();
		int count = 6 + random.nextInt(10);
		for (int i = 0; i < count; i++) {
			Box box = Box.newBuilder().withId("b" + i).withSize(1 + random.nextInt(5), 1 + random.nextInt(5), 1 + random.nextInt(3)).withRotate3D().withWeight(1).build();
			BoxItem boxItem = new BoxItem(box, 1 + random.nextInt(2));
			if(variant.equals("extraction")) {
				boxItem.withExtractionOrder(random.nextInt(3));
			}
			items.add(boxItem);
		}
		Container container = Container.newBuilder()
				.withId("c")
				.withSize(5 + random.nextInt(4), 5 + random.nextInt(4), 4 + random.nextInt(4))
				.withMaxLoadWeight(1000)
				.withAccess(variant.equals("front") ? ContainerAccess.FRONT : ContainerAccess.ANY)
				.build();
		var builder = packager.newResultBuilder()
				.withContainerItems(List.of(new ContainerItem(container, 12)))
				.withMaxContainerCount(12);
		if(variant.equals("chronological") || variant.equals("front")) {
			builder.withOrder(Order.CHRONOLOGICAL_ALLOW_SKIPPING);
		}
		if(variant.equals("groups")) {
			List<BoxItemGroup> groups = new ArrayList<>();
			for (int g = 0; g * 3 < items.size(); g++) {
				groups.add(new BoxItemGroup("g" + g, new ArrayList<>(items.subList(g * 3, Math.min(items.size(), g * 3 + 3)))));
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
				BoxStackValue stackValue = placement.getStackValue();
				builder.append(' ').append(stackValue.getBox().getId())
						.append('@').append(placement.getAbsoluteX()).append(',').append(placement.getAbsoluteY()).append(',').append(placement.getAbsoluteZ())
						.append(':').append(stackValue.getDx()).append('x').append(stackValue.getDy()).append('x').append(stackValue.getDz());
			}
		}
		return builder.toString();
	}

	/**
	 * The fallback as first implemented: for each placement of the stack, check the support, then compare.
	 */
	private static class ReferenceFullSupportPlacementControls extends FullSupportPlacementControls {

		private final int[] fallbacks;

		ReferenceFullSupportPlacementControls(BoxItemSource boxItems, PointControls pointControls, PointCalculator pointCalculator, Container container,
				Stack stack, Order order, PlacementComparator placementComparator, BoxItemComparator boxItemComparator, int[] fallbacks) {
			super(boxItems, pointControls, pointCalculator, container, stack, order, placementComparator, boxItemComparator);
			this.fallbacks = fallbacks;
		}

		@Override
		protected Placement getFullySupportedPlacement(int offset, int length) {
			Placement placement = getReferenceFullySupportedPlacement(offset, length);
			if(placement != null) {
				fallbacks[0]++;
			}
			return placement;
		}

		private Placement getReferenceFullySupportedPlacement(int offset, int length) {

			Placement result = null;
			// try placing boxes within points
			// pick the points where an underlying placement exists.

			for (int i = offset; i < offset + length; i++) {
				BoxItem boxItem = boxItems.get(i);

				Box box = boxItem.getBox();

				if(order == Order.NONE) {
					// is there any point in testing this box?
					//
					// a negative integer, zero, or a positive integer as the
					// first argument is less than, equal to, or greater than the
					// second.
					if(result != null && boxItemComparator.compare(result.getBoxItem(), boxItem) >= 0) {
						continue;
					}
				}

				PointSource points = pointControls.getPoints(boxItem);

				// each point, then each rotation at it, as the controls of the library do
				for (Point point3d : points) {
					for (BoxStackValue stackValue : box.getStackValues()) {
						if(!point3d.fits3D(stackValue)) {
							continue;
						}

						// check viable inner points in the same plane
						// use the corners of underlying placements
						int z = point3d.getMinZ() - 1;
						// the last start which keeps the box within the point
						int minX = point3d.getMaxX() - stackValue.getDx() + 1;
						int minY = point3d.getMaxY() - stackValue.getDy() + 1;

						// a placement below must at least reach the end of the box placed at the point origin
						int minMaxX = point3d.getMinX() + stackValue.getDx() - 1;
						int minMaxY = point3d.getMinY() + stackValue.getDy() - 1;

						if(z < 0) {
							// on the floor: always fully supported at the point origin
							continue;
						}

						for (Placement candidate : stack.getPlacements()) {
							if (candidate.getAbsoluteEndZ() != z) {
								continue;
							}

							if(candidate.getAbsoluteX() > minX || candidate.getAbsoluteEndX() < minMaxX) {
								continue;
							}

							if(candidate.getAbsoluteY() > minY || candidate.getAbsoluteEndY() < minMaxY) {
								continue;
							}

							int x = candidate.getAbsoluteX();
							if(x < point3d.getMinX()) {
								x = point3d.getMinX();
							}
							int y = candidate.getAbsoluteY();
							if(y < point3d.getMinY()) {
								y = point3d.getMinY();
							}

							if(!supportIndex.isFullSupport(stack.getPlacements(), x, y, point3d.getMinZ(), stackValue) ) {
								continue;
							}

							Placement placement = createPlacement(boxItem, stackValue, point3d.getIndex(), x, y, point3d.getMinZ());

							result = selectPlacement(result, placement);
						}
					}
				}

				if(order == Order.CHRONOLOGICAL) {
					// even if null
					break;
				}
				if(order == Order.CHRONOLOGICAL_ALLOW_SKIPPING && result != null) {
					break;
				}
			}
			return result;
		}
	}
}
