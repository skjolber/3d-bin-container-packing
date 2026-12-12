package com.github.skjolber.packing.packer;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Order;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.api.Stack;
import com.github.skjolber.packing.api.packager.DefaultBoxItemSource;
import com.github.skjolber.packing.api.packager.control.placement.PlacementComparator;
import com.github.skjolber.packing.api.packager.control.point.DefaultPointControls;
import com.github.skjolber.packing.api.point.DefaultPointSource;
import com.github.skjolber.packing.api.point.Point;
import com.github.skjolber.packing.ep.points3d.DefaultPoint3D;
import com.github.skjolber.packing.test.assertj.StackPlacementAssert;

/**
 * The full-support fallback (positions on top of a single placement below, when no box is fully supported at the origin of a point)
 * chooses the same position without load limits ({@link FullSupportPlacementControls}) as with load limits which do not bind (the load
 * aware controls, here {@link WeightLoadAwarePlacementControls}): the positions are tried in the same order (each point, then each
 * rotation at it), and each is selected like the candidates of the first pass, so a position which cannot be inserted (with a box item
 * order, groups, extraction orders or obstacles) leaves the others in the race.
 */
public class LoadFullSupportFallbackAgreementTest {

	// prefers lower x
	private static final PlacementComparator LOWER_X = (a, b) -> Integer.compare(b.getAbsoluteX(), a.getAbsoluteX());

	/**
	 * With a box item order, a box can only be placed where none of the boxes already placed rests on it: on S1, the box would be under
	 * O, which was placed before. On S2 it is free.
	 *
	 * <pre>
	 *  z (side view, y = 0..3)
	 *  3 +-----------+
	 *    |     O     |              O rests on P, over S1
	 *  2 +-----+-----+   . . . .    the box (4×4×1) at z = 2: on S1 (x = 0) or on S2 (x = 6)
	 *    |     |  P  |
	 *  1 +-----+     +-----+
	 *    |  S1 |     |  S2 |
	 *  0 +-----+-----+-----+--- x
	 *    0     4     6     10
	 * </pre>
	 */
	@Test
	void selectsPositionWhichCanBeInserted() {
		Supplier<List<Placement>> placements = () -> List.of(
				placement("S1", 4, 4, 2, 0, 0, 0),
				placement("S2", 4, 4, 2, 6, 0, 0),
				placement("P", 2, 4, 3, 4, 0, 0),
				placement("O", 6, 4, 1, 0, 0, 3));
		Point point = new DefaultPoint3D(0, 0, 2, 19, 3, 9);

		StackPlacementAssert.assertThat(fullSupport(placements, List.of(point), box(4, 4, 1), Order.CHRONOLOGICAL, LOWER_X)).isAt(6, 0, 2);
		StackPlacementAssert.assertThat(load(placements, List.of(point), box(4, 4, 1), Order.CHRONOLOGICAL, LOWER_X)).isAt(6, 0, 2);
	}

	/**
	 * A ranking may read the box item of the candidates (here it requires one).
	 *
	 * <pre>
	 *  z (side view)
	 *  1 +-----+     +-----+
	 *    |  S1 |     |  S2 |    the box (4×4×1) at z = 2: on S1 (x = 0) or on S2 (x = 6)
	 *  0 +-----+-----+-----+--- x
	 *    0     4     6     10
	 * </pre>
	 */
	@Test
	void rankingReadsBoxItem() {
		PlacementComparator ranking = (a, b) -> {
			Objects.requireNonNull(a.getBoxItem());
			Objects.requireNonNull(b.getBoxItem());
			return LOWER_X.compare(a, b);
		};
		Supplier<List<Placement>> placements = () -> List.of(
				placement("S1", 4, 4, 2, 0, 0, 0),
				placement("S2", 4, 4, 2, 6, 0, 0));
		Point point = new DefaultPoint3D(0, 0, 2, 19, 3, 9);

		StackPlacementAssert.assertThat(fullSupport(placements, List.of(point), box(4, 4, 1), Order.NONE, ranking)).isAt(0, 0, 2);
		StackPlacementAssert.assertThat(load(placements, List.of(point), box(4, 4, 1), Order.NONE, ranking)).isAt(0, 0, 2);
	}

	/**
	 * The same position with a position-sensitive ranking, also with 32 placements or more, where the load aware controls find the
	 * placements below with an index: here 40 placements, among them S1 and S2 (as above) and placements on the floor elsewhere.
	 */
	@Test
	void samePositionWithManyPlacements() {
		for (int extra : new int[] { 0, 38 }) {
			Supplier<List<Placement>> placements = () -> {
				List<Placement> list = new ArrayList<>();
				list.add(placement("S2", 4, 4, 2, 6, 0, 0));
				list.add(placement("S1", 4, 4, 2, 0, 0, 0));
				for (int i = 0; i < extra; i++) {
					list.add(placement("F" + i, 1, 1, 1, i, 10, 0));
				}
				return list;
			};
			Point point = new DefaultPoint3D(0, 0, 2, 19, 3, 9);

			for (PlacementComparator ranking : List.of(LOWER_X, (PlacementComparator)(a, b) -> LOWER_X.compare(b, a), (PlacementComparator)(a, b) -> 0)) {
				Placement full = fullSupport(placements, List.of(point), box(4, 4, 1), Order.NONE, ranking);
				Placement load = load(placements, List.of(point), box(4, 4, 1), Order.NONE, ranking);
				assertThat(load.getAbsoluteX()).as("%d placements", placements.get().size()).isEqualTo(full.getAbsoluteX());
				assertThat(load.getAbsoluteY()).isEqualTo(full.getAbsoluteY());
				assertThat(load.getAbsoluteZ()).isEqualTo(full.getAbsoluteZ());
			}
		}
	}

	/**
	 * Two positions which tie: the box (4×2×1, also turned 2×4×1) fits on SA at point A only turned, and on SB at point B only as it
	 * is. Both controls try each point, then each rotation at it, so the position at the first point wins: on SA, turned (before,
	 * the controls without load limits tried the first rotation at every point, and chose SB).
	 *
	 * <pre>
	 *  y (top view, z = 0..1; the box at z = 2)
	 *  4
	 *    +--+
	 *    |SA|
	 *    |  |
	 *  2 |  |     +-------+
	 *    |  |     |  SB   |
	 *  0 +--+-----+-------+--- x
	 *    0  2     6       10
	 *    point A: x = 0..4    point B: x = 5..19
	 * </pre>
	 */
	@Test
	void tieBetweenPointsAndRotations() {
		Supplier<List<Placement>> placements = () -> List.of(
				placement("SA", 2, 4, 2, 0, 0, 0),
				placement("SB", 4, 2, 2, 6, 0, 0));
		List<Point> points = List.of(
				new DefaultPoint3D(0, 0, 2, 4, 9, 9),
				new DefaultPoint3D(5, 0, 2, 19, 9, 9));
		Box box = Box.newBuilder().withId("box").withSize(4, 2, 1).withRotate2D().withWeight(1).build();
		PlacementComparator tie = (a, b) -> 0;

		for (Placement placement : List.of(fullSupport(placements, points, box, Order.NONE, tie), load(placements, points, box, Order.NONE, tie))) {
			StackPlacementAssert.assertThat(placement).isAt(0, 0, 2);
			BoxStackValue stackValue = placement.getStackValue();
			assertThat(stackValue.getDx()).isEqualTo(2);
			assertThat(stackValue.getDy()).isEqualTo(4);
		}
	}

	private static Placement fullSupport(Supplier<List<Placement>> placements, List<Point> points, Box box, Order order, PlacementComparator ranking) {
		Stack stack = new Stack();
		for (Placement placement : placements.get()) {
			stack.add(placement);
		}
		DefaultBoxItemSource items = new DefaultBoxItemSource(List.of(new BoxItem(box)));
		FullSupportPlacementControls controls = new FullSupportPlacementControls(items, points(points), null, null, stack, order, ranking, (a, b) -> 0);
		return controls.getFullySupportedPlacement(0, items.size());
	}

	private static Placement load(Supplier<List<Placement>> placements, List<Point> points, Box box, Order order, PlacementComparator ranking) {
		Stack stack = new Stack();
		List<Placement> list = placements.get();
		DefaultBoxItemSource items = new DefaultBoxItemSource(List.of(new BoxItem(box)));
		WeightLoadAwarePlacementControls controls = new WeightLoadAwarePlacementControls(items, points(points), null, null, stack, order, ranking, (a, b) -> 0, true);
		controls.initialize(list.size() + 1);
		for (Placement placement : list) {
			placement.setIndex(stack.size());
			stack.add(placement);
			controls.accepted(placement);
		}
		return controls.getFullySupportedPlacement(0, items.size());
	}

	private static DefaultPointControls points(List<Point> points) {
		return new DefaultPointControls(new DefaultPointSource(new ArrayList<>(points)));
	}

	private static Box box(int dx, int dy, int dz) {
		return Box.newBuilder().withId("box").withSize(dx, dy, dz).withWeight(1).build();
	}

	private static Placement placement(String id, int dx, int dy, int dz, int x, int y, int z) {
		Box box = Box.newBuilder().withId(id).withSize(dx, dy, dz).withWeight(1).build();
		new BoxItem(box);
		return new Placement(box.getStackValue(0), 0, x, y, z);
	}
}
