package com.github.skjolber.packing.packer;

import static org.junit.Assert.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.Order;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.api.Stack;
import com.github.skjolber.packing.api.packager.BoxItemComparator;
import com.github.skjolber.packing.api.packager.DefaultBoxItemSource;
import com.github.skjolber.packing.api.packager.control.placement.PlacementComparator;
import com.github.skjolber.packing.api.packager.control.point.DefaultPointControls;
import com.github.skjolber.packing.api.packager.control.point.PointControls;
import com.github.skjolber.packing.comparator.VolumeThenWeightBoxItemComparator;
import com.github.skjolber.packing.comparator.placement.VolumeWeightAreaMinZPlacementComparator;
import com.github.skjolber.packing.ep.points3d.DefaultPoint3D;
import com.github.skjolber.packing.ep.points3d.DefaultPointCalculator3D;
import com.github.skjolber.packing.packer.util.WeightPressureCountIdenticalLoadAwarePlacementUtility;

/**
 * Tests for {@link WeightPressureCountIdenticalLoadAwarePlacementControls},
 * which extends pressure/count load checking with an identical-box-only stacking
 * constraint: a box with {@code withMaxLoadIdenticalBoxCount} only allows boxes
 * of the same {@link Box} type to be stacked on it.
 */
public class WeightPressureCountIdenticalLoadAwarePlacementControlsTest {

	private DefaultBoxItemSource boxItems;
	private DefaultPointCalculator3D pointCalculator;
	private PointControls pointControls;
	private Container container;
	private Stack stack;
	private Order order = Order.NONE;
	private PlacementComparator placementComparator;
	private BoxItemComparator boxItemComparator;
	private boolean fullSupport = false;
	private WeightPressureCountIdenticalLoadAwarePlacementControls ctrl;

	@BeforeEach
	public void setup() {
		boxItems = new DefaultBoxItemSource();
		boxItems.setValues(new ArrayList<BoxItem>());

		pointCalculator = new DefaultPointCalculator3D(false, 10);
		pointCalculator.clearToSize(10, 10, 10);

		pointControls = new DefaultPointControls(pointCalculator);

		stack = new Stack();

		boxItemComparator = new VolumeThenWeightBoxItemComparator();
		placementComparator = new VolumeWeightAreaMinZPlacementComparator();

		container = Container.newBuilder().withSize(10, 10, 10).withMaxLoadWeight(1000).build();

		ctrl = new WeightPressureCountIdenticalLoadAwarePlacementControls(
			boxItems, pointControls, pointCalculator, container, stack,
			order, placementComparator, boxItemComparator, fullSupport
		);

		ctrl.initialize(10);
	}

	// --- Weight limit tests (inherited from weight-only behaviour) ----------------

	/**
	 * A 10×10×1 floor tile (maxLoadWeight=5) has a candidate of the same
	 * footprint but w=6 placed on top — weight limit exceeded.
	 *
	 * <pre>
	 *  z
	 *  |
	 *  2  +----------+
	 *  |  | tooHeavy |   ← tooHeavy (10×10, w=6): REJECTED — w=6 > maxLoadWeight=5
	 *  1  +----------+
	 *  0  +----------+   ← bottom (10×10, w=1, maxLoadWeight=5)
	 *     0          10  x
	 * </pre>
	 */
	@Test
	public void testAboveWeightLimit() {
		Box bottom = Box.newBuilder().withSize(10, 10, 1).withWeight(1).withMaxLoadWeight(5).build();
		Placement wholeButtom = new Placement(bottom.getStackValue(0), 0, 0, 0, 0);
		pointCalculator.add(0, wholeButtom);
		stack.add(wholeButtom);

		Box tooHeavy = Box.newBuilder().withSize(10, 10, 1).withWeight(6).build();
		boxItems.add(new BoxItem(tooHeavy));

		Placement placement = ctrl.getPlacement(0, boxItems.size());
		assertNull(placement);
	}

	/**
	 * Same floor tile; candidate w=1 is within the weight budget.
	 *
	 * <pre>
	 *  z
	 *  |
	 *  2  +----------+
	 *  |  |  light   |   ← light (10×10, w=1): ACCEPTED — w=1 ≤ maxLoadWeight=5
	 *  1  +----------+
	 *  0  +----------+   ← bottom (10×10, w=1, maxLoadWeight=5)
	 *     0          10  x
	 * </pre>
	 */
	@Test
	public void testBelowWeightLimit() {
		Box bottom = Box.newBuilder().withSize(10, 10, 1).withWeight(1).withMaxLoadWeight(5).build();
		Placement wholeButtom = new Placement(bottom.getStackValue(0), 0, 0, 0, 0);
		pointCalculator.add(0, wholeButtom);
		stack.add(wholeButtom);

		Box light = Box.newBuilder().withSize(10, 10, 1).withWeight(1).build();
		boxItems.add(new BoxItem(light));

		Placement placement = ctrl.getPlacement(0, boxItems.size());
		assertNotNull(placement);
	}

	/**
	 * A tiny bottom (2×2) supports a heavy overhang (10×10×9, w=200).
	 * Any new box at floor level falls under the overhang and receives an
	 * effective weight share that exceeds its maxLoadWeight=1.
	 *
	 * <pre>
	 *  z
	 *  |
	 * 10  +----------+
	 *  |  |          |
	 *  |  | overhang |   10×10×9, w=200
	 *  |  |          |
	 *  1  +-+--------+   ← overhang rests on bottom at z=1
	 *  0  +-+            ← bottom (2×2, mLW=200) | candidate (1×1, mLW=1) here
	 *     0 2         10  x
	 *
	 *  candidate bears part of overhang load
	 *  effective weight > maxLoadWeight=1 → REJECTED
	 * </pre>
	 */
	@Test
	public void testSupporteeMaxWeightLimitReached() {
		Box bottom = Box.newBuilder().withSize(2, 2, 1).withWeight(1).withMaxLoadWeight(200).withId("First").build();
		Placement wholeButtom = new Placement(bottom.getStackValue(0), 0, 0, 0, 0);
		pointCalculator.add(0, wholeButtom);
		stack.add(wholeButtom);

		Box overhang = Box.newBuilder().withSize(10, 10, 9).withWeight(200).withId("Second").build();
		Placement overhangPlacement = new Placement(overhang.getStackValue(0), stack.size(), 0, 0, 1);
		pointCalculator.add(pointCalculator.findPoint(0, 0, 1), overhangPlacement);
		stack.add(overhangPlacement);
		wholeButtom.addLoad(overhangPlacement, 4, overhang.getWeight());

		Box tooLowMaxLoadLimit = Box.newBuilder().withSize(1, 1, 1).withMaxLoadWeight(1).withWeight(1).build();
		boxItems.add(new BoxItem(tooLowMaxLoadLimit));

		Placement placement = ctrl.getPlacement(0, boxItems.size());
		assertNull(placement);
	}

	/**
	 * Same geometry as above, but the candidate's maxLoadWeight=300 is large
	 * enough to absorb its share of the overhang.
	 *
	 * <pre>
	 *  z
	 *  |
	 * 10  +----------+
	 *  |  |          |
	 *  |  | overhang |   10×10×9, w=200
	 *  |  |          |
	 *  1  +-+--------+   ← overhang rests on bottom at z=1
	 *  0  +-+            ← bottom (2×2, mLW=200) | candidate (1×1, mLW=300) here
	 *     0 2         10  x
	 *
	 *  effective weight ≤ maxLoadWeight=300 → ACCEPTED
	 * </pre>
	 */
	@Test
	public void testSupporteeMaxWeightLimitNotReached() {
		Box bottom = Box.newBuilder().withSize(2, 2, 1).withWeight(1).withMaxLoadWeight(200).withId("First").build();
		Placement buttomPlacement = new Placement(bottom.getStackValue(0), 0, 0, 0, 0);
		pointCalculator.add(0, buttomPlacement);
		stack.add(buttomPlacement);

		Box overhang = Box.newBuilder().withSize(10, 10, 9).withWeight(200).withId("Second").build();
		Placement overhangPlacement = new Placement(overhang.getStackValue(0), stack.size(), 0, 0, 1);
		pointCalculator.add(pointCalculator.findPoint(0, 0, 1), overhangPlacement);
		stack.add(overhangPlacement);
		buttomPlacement.addLoad(overhangPlacement, 4, overhang.getWeight());

		Box highLimit = Box.newBuilder().withSize(1, 1, 1).withMaxLoadWeight(300).withWeight(1).build();
		boxItems.add(new BoxItem(highLimit));

		Placement placement = ctrl.getPlacement(0, boxItems.size());
		assertNotNull(placement);
	}

	/**
	 * Three-level stack: floor carries level-2, level-2 carries the candidate.
	 * The floor's maxLoadWeight=2 already has 1 unit consumed by level-2, so
	 * only 1 unit of capacity remains for the candidate.
	 *
	 * <pre>
	 *  z
	 *  |
	 *  3  [  cand  ]      ← candidate at z=2
	 *  2  +----------+
	 *  |  |  level2  |   10×10×1, w=1 (already placed)
	 *  1  +----------+
	 *  0  +----------+   ← floor (10×10, w=1, maxLoadWeight=2)
	 *     0          10  x
	 *
	 *  floor.maxLoadWeight=2; level-2 already occupies 1 unit of capacity
	 *  candidate w=2: floor total = 1+2=3 > 2 → REJECTED
	 *  candidate w=1: floor total = 1+1=2 ≤ 2 → ACCEPTED
	 * </pre>
	 */
	@Test
	public void testWeightLimitForChained() {
		Box bottom = Box.newBuilder().withSize(10, 10, 1).withWeight(1).withMaxLoadWeight(2).withId("First").build();
		Placement wholeButtom = new Placement(bottom.getStackValue(0), 0, 0, 0, 0);
		pointCalculator.add(0, wholeButtom);
		wholeButtom.setIndex(stack.size());
		stack.add(wholeButtom);

		Box wholeLevel2 = Box.newBuilder().withSize(10, 10, 1).withWeight(1).withId("Second").build();
		Placement wholeLevel2Placement = new Placement(wholeLevel2.getStackValue(0), stack.size(), 0, 0, 1);
		pointCalculator.add(pointCalculator.findPoint(0, 0, 1), wholeLevel2Placement);
		wholeLevel2Placement.setIndex(stack.size());
		stack.add(wholeLevel2Placement);
		wholeButtom.addLoad(wholeLevel2Placement, 100, wholeLevel2.getWeight());

		Box tooHeavy = Box.newBuilder().withSize(1, 1, 1).withWeight(2).build();
		boxItems.add(new BoxItem(tooHeavy));

		Placement placement = ctrl.getPlacement(0, boxItems.size());
		assertNull(placement);

		Box notTooHeavy = Box.newBuilder().withSize(1, 1, 1).withWeight(1).build();
		boxItems.remove(0);
		boxItems.add(new BoxItem(notTooHeavy));

		placement = ctrl.getPlacement(0, boxItems.size());
		assertNotNull(placement);
	}

	/**
	 * A corner box (2×2×1) already bears the full load of a large overhang
	 * (10×10×8, w=100). Because of this relief, the floor's remaining capacity
	 * is not consumed by the overhang, and a new candidate is still accepted.
	 *
	 * <pre>
	 *  z
	 *  |
	 * 10  +----------+
	 *  |  |          |
	 *  |  | overhang |   10×10×8, w=100
	 *  |  |          |
	 *  2  +-+--------+   ← overhang rests on corner at z=2
	 *  1  +-+            ← corner (2×2, w=1) | candidate (1×1, mLW=1000) here
	 *  0  +----------+   ← floor (10×10, w=1, maxLoadWeight=102)
	 *     0 2         10  x
	 *
	 *  corner already carries overhang → relief reduces floor's effective load
	 *  net load on floor ≤ 102 → candidate ACCEPTED
	 * </pre>
	 */
	@Test
	public void testBoxUnderOverhangRelievesSupporters() {
		Box bottomBox = Box.newBuilder().withSize(10, 10, 1).withWeight(1).withMaxLoadWeight(102).withId("First").build();
		Placement wholeButtomPlacement = new Placement(bottomBox.getStackValue(0), 0, 0, 0, 0);
		pointCalculator.add(0, wholeButtomPlacement);
		wholeButtomPlacement.setIndex(stack.size());
		stack.add(wholeButtomPlacement);

		Box cornerBox = Box.newBuilder().withSize(2, 2, 1).withWeight(1).withId("Corner").build();
		Placement cornerPlacement = new Placement(cornerBox.getStackValue(0), 0, 0, 0, 1);
		pointCalculator.add(0, cornerPlacement);
		cornerPlacement.setIndex(stack.size());
		stack.add(cornerPlacement);
		wholeButtomPlacement.addLoad(cornerPlacement, 4, cornerBox.getWeight());

		Box overhangBox = Box.newBuilder().withSize(10, 10, 8).withWeight(100).withId("Second").build();
		Placement overhangPlacement = new Placement(overhangBox.getStackValue(0), stack.size(), 0, 0, 2);
		pointCalculator.add(pointCalculator.findPoint(0, 0, 2), overhangPlacement);
		overhangPlacement.setIndex(stack.size());
		stack.add(overhangPlacement);
		cornerPlacement.addLoad(overhangPlacement, 4, overhangBox.getWeight());

		Box candidate = Box.newBuilder().withSize(1, 1, 1).withWeight(1).withMaxLoadWeight(1000).build();
		boxItems.add(new BoxItem(candidate));

		// only available point is below the overhanging box, which then rests on the new box and the corner box
		// (in the result, the new box is inserted before the overhanging box): the bottom box carries 102
		assertNotNull(ctrl.getPlacement(0, boxItems.size()));
	}

	// --- Pressure limit tests (inherited from pressure-count class) ---------------

	/**
	 * Pressure = weight / area. A 10×10 floor tile with maxLoadPressure=1 allows
	 * at most weight=100. Candidate w=101 produces pressure=1.01 and is rejected.
	 *
	 * <pre>
	 *  z
	 *  |
	 *  2  +----------+   ← new (10×10, w=101): REJECTED
	 *  |  |   new    |       pressure = 101/100 = 1.01 > maxLoadPressure=1
	 *  1  +----------+
	 *  0  +----------+   ← bottom (10×10, w=0, maxLoadPressure=1)
	 *     0          10  x
	 * </pre>
	 */
	@Test
	public void testAbovePressureLimit() {
		Box bottom = Box.newBuilder().withSize(10, 10, 1).withWeight(0).withMaxLoadPressure(1.0).build();
		Placement bottomPlacement = new Placement(bottom.getStackValue(0), 0, 0, 0, 0);
		pointCalculator.add(0, bottomPlacement);
		stack.add(bottomPlacement);

		Box tooHeavy = Box.newBuilder().withSize(10, 10, 1).withWeight(101).build();
		boxItems.add(new BoxItem(tooHeavy));

		Placement placement = ctrl.getPlacement(0, boxItems.size());
		assertNull(placement);
	}

	/**
	 * Same floor tile; candidate w=100 produces pressure=1.0 which exactly
	 * equals the limit and is therefore accepted (boundary case).
	 *
	 * <pre>
	 *  z
	 *  |
	 *  2  +----------+   ← new (10×10, w=100): ACCEPTED
	 *  |  |   new    |       pressure = 100/100 = 1.0 = maxLoadPressure=1 (at limit)
	 *  1  +----------+
	 *  0  +----------+   ← bottom (10×10, w=0, maxLoadPressure=1)
	 *     0          10  x
	 * </pre>
	 */
	@Test
	public void testBelowPressureLimit() {
		Box bottom = Box.newBuilder().withSize(10, 10, 1).withWeight(0).withMaxLoadPressure(1.0).build();
		Placement bottomPlacement = new Placement(bottom.getStackValue(0), 0, 0, 0, 0);
		pointCalculator.add(0, bottomPlacement);
		stack.add(bottomPlacement);

		Box withinPressure = Box.newBuilder().withSize(10, 10, 1).withWeight(100).build();
		boxItems.add(new BoxItem(withinPressure));

		Placement placement = ctrl.getPlacement(0, boxItems.size());
		assertNotNull(placement);
	}

	// --- Box-count limit tests (inherited from pressure-count class) --------------

	/**
	 * Floor allows at most 1 box above it (maxLoadBoxCount=1). Level-2 is
	 * already placed, consuming the entire 1-box budget. A new box at z=2
	 * would be the second box above the floor and is rejected.
	 *
	 * <pre>
	 *  z
	 *  |
	 *  3  +----------+   ← new (10×10): REJECTED — would be 2nd box above floor
	 *  |  |   new    |       count would be 2, exceeds maxLoadBoxCount=1
	 *  2  +----------+
	 *  1  +----------+   ← level2 (10×10, already placed, count=1/1)
	 *  0  +----------+   ← bottom (10×10, maxLoadBoxCount=1)
	 *     0          10  x
	 * </pre>
	 */
	@Test
	public void testAboveBoxCountLimit() {
		Box bottom = Box.newBuilder().withSize(10, 10, 1).withWeight(0).withMaxLoadBoxCount(1).build();
		Placement bottomPlacement = new Placement(bottom.getStackValue(0), 0, 0, 0, 0);
		pointCalculator.add(0, bottomPlacement);
		stack.add(bottomPlacement);

		Box level2Box = Box.newBuilder().withSize(10, 10, 1).withWeight(0).build();
		Placement level2 = new Placement(level2Box.getStackValue(0), stack.size(), 0, 0, 1);
		pointCalculator.add(pointCalculator.findPoint(0, 0, 1), level2);
		stack.add(level2);
		bottomPlacement.addLoad(level2, 100, level2Box.getWeight());

		Box newBox = Box.newBuilder().withSize(10, 10, 1).withWeight(0).build();
		boxItems.add(new BoxItem(newBox));

		Placement placement = ctrl.getPlacement(0, boxItems.size());
		assertNull(placement);
	}

	/**
	 * Same three-level layout but floor allows up to 2 boxes above it
	 * (maxLoadBoxCount=2). Level-2 occupies slot 1; the new box fills slot 2
	 * and is accepted.
	 *
	 * <pre>
	 *  z
	 *  |
	 *  3  +----------+
	 *  |  |   new    |   ← new (10×10): ACCEPTED — 2nd box above floor (count=2/2)
	 *  2  +----------+
	 *  1  +----------+   ← level2 (10×10, already placed, count=1/2)
	 *  0  +----------+   ← bottom (10×10, maxLoadBoxCount=2)
	 *     0          10  x
	 * </pre>
	 */
	@Test
	public void testBelowBoxCountLimit() {
		Box bottom = Box.newBuilder().withSize(10, 10, 1).withWeight(0).withMaxLoadBoxCount(2).build();
		Placement bottomPlacement = new Placement(bottom.getStackValue(0), 0, 0, 0, 0);
		pointCalculator.add(0, bottomPlacement);
		stack.add(bottomPlacement);

		Box level2Box = Box.newBuilder().withSize(10, 10, 1).withWeight(0).build();
		Placement level2 = new Placement(level2Box.getStackValue(0), stack.size(), 0, 0, 1);
		pointCalculator.add(pointCalculator.findPoint(0, 0, 1), level2);
		stack.add(level2);
		bottomPlacement.addLoad(level2, 100, level2Box.getWeight());

		Box newBox = Box.newBuilder().withSize(10, 10, 1).withWeight(0).build();
		boxItems.add(new BoxItem(newBox));

		Placement placement = ctrl.getPlacement(0, boxItems.size());
		assertNotNull(placement);
	}

	@Test
	public void testBoxCountLimitWhenInsertedBelowExistingStack() {
		Box box = Box.newBuilder().withSize(10, 10, 1).withWeight(0).withMaxLoadIdenticalBoxCount(1).build();
		Placement middle = new Placement(box.getStackValue(0), 0, 0, 0, 1);
		Placement top = new Placement(box.getStackValue(0), 0, 0, 0, 2);
		middle.addLoad(top, 100L, top.getWeight());
		stack.add(middle);
		stack.add(top);

		WeightPressureCountIdenticalLoadAwarePlacementUtility utility = new WeightPressureCountIdenticalLoadAwarePlacementUtility(stack);
		utility.initialize(2);
		utility.populatePointSupportees(new DefaultPoint3D(0, 0, 0, 9, 9, 9), 1, 1);

		assertEquals(-1.0, utility.calculateSupporteeLoad(box.getStackValue(0), 0, 0, 0, 9, 9));
	}

	// --- Identical-box-only stacking tests (unique to this class) -----------------

	/**
	 * The bottom (boxA) carries {@code maxLoadIdenticalBoxCount=5}, meaning only
	 * boxes sharing the exact same {@link Box} instance may be placed on it.
	 * A boxB of the same dimensions but a different instance is rejected.
	 *
	 * <pre>
	 *  z
	 *  |
	 *  2  +----------+   ← boxB (10×10, w=0): REJECTED
	 *  |  |   boxB   |       different Box instance; identicalOnly=true
	 *  1  +----------+
	 *  0  +----------+   ← boxA (10×10, maxLoadIdenticalBoxCount=5)
	 *     0          10  x
	 *
	 *  candidate.getBox() != stackValue.getBox() → REJECTED
	 * </pre>
	 */
	@Test
	public void testLoadIdenticalBoxOnly_rejectsNonIdentical() {
		Box boxA = Box.newBuilder().withSize(10, 10, 1).withWeight(0).withMaxLoadIdenticalBoxCount(5).build();
		Placement bottomPlacement = new Placement(boxA.getStackValue(0), 0, 0, 0, 0);
		pointCalculator.add(0, bottomPlacement);
		stack.add(bottomPlacement);

		// Different Box object → not identical
		Box boxB = Box.newBuilder().withSize(10, 10, 1).withWeight(0).build();
		boxItems.add(new BoxItem(boxB));

		Placement placement = ctrl.getPlacement(0, boxItems.size());
		assertNull(placement);
	}

	/**
	 * A second item using the <em>same</em> {@link Box} instance (boxA) satisfies
	 * the identical-only constraint and is placed successfully.
	 *
	 * <pre>
	 *  z
	 *  |
	 *  2  +----------+   ← boxA (10×10, w=0): ACCEPTED
	 *  |  |   boxA   |       same Box instance; identicalOnly=true satisfied
	 *  1  +----------+
	 *  0  +----------+   ← boxA (10×10, maxLoadIdenticalBoxCount=5)
	 *     0          10  x
	 *
	 *  candidate.getBox() == stackValue.getBox() → ACCEPTED
	 * </pre>
	 */
	@Test
	public void testLoadIdenticalBoxOnly_acceptsIdentical() {
		Box boxA = Box.newBuilder().withSize(10, 10, 1).withWeight(0).withMaxLoadIdenticalBoxCount(5).build();
		Placement bottomPlacement = new Placement(boxA.getStackValue(0), 0, 0, 0, 0);
		pointCalculator.add(0, bottomPlacement);
		stack.add(bottomPlacement);

		// Same Box object → identical type
		boxItems.add(new BoxItem(boxA));

		Placement placement = ctrl.getPlacement(0, boxItems.size());
		assertNotNull(placement);
	}

	/**
	 * The bottom (boxA) carries both {@code identicalOnly=true} and
	 * {@code maxLoadWeight=5}. A heavier box of a different type fails the
	 * identity check first; the weight check would also reject it independently.
	 *
	 * <pre>
	 *  z
	 *  |
	 *  2  +----------+   ← boxHeavyA (10×10, w=10): REJECTED
	 *  |  | boxHeavyA|       different Box instance (identity check fails)
	 *  1  +----------+       also w=10 > maxLoadWeight=5
	 *  0  +----------+   ← boxA (10×10, maxLoadIdenticalBoxCount=5, maxLoadWeight=5)
	 *     0          10  x
	 * </pre>
	 */
	@Test
	public void testLoadIdenticalBoxOnly_sameTypeButTooHeavy() {
		Box boxA = Box.newBuilder().withSize(10, 10, 1).withWeight(0).withMaxLoadIdenticalBoxCount(5).withMaxLoadWeight(5).build();
		Placement bottomPlacement = new Placement(boxA.getStackValue(0), 0, 0, 0, 0);
		pointCalculator.add(0, bottomPlacement);
		stack.add(bottomPlacement);

		// Same Box type but weight exceeds maxLoadWeight
		Box boxHeavyA = Box.newBuilder().withSize(10, 10, 1).withWeight(10).build();
		boxItems.add(new BoxItem(boxHeavyA));

		Placement placement = ctrl.getPlacement(0, boxItems.size());
		assertNull(placement);
	}

	/**
	 * A box which is identical-only in one rotation (lying on its first stack value) and not in the other (the second
	 * stack value, of the same size).
	 */
	private static Box mixedIdenticalOnlyBox() {
		return new Box.LoadBoxBuilder()
				.withId("A")
				.withRotation(r -> r.withDimensions(10, 10, 1).withMaxLoadIdenticalOnly(true))
				.withRotation(r -> r.withDimensions(10, 10, 1))
				.withWeight(0)
				.build();
	}

	/**
	 * The identical-only limit is about the boxes touching the top: a box of another type may rest on a box of the same
	 * {@link Box} which rests on it, when that box is in a rotation without the limit. A box of another type touching
	 * the top is refused.
	 *
	 * <pre>
	 *  z
	 *  |
	 *  3  +----------+   ← boxB (10×10): ACCEPTED — it touches A2, not A1
	 *  |  |   boxB   |
	 *  2  +----------+
	 *  |  |    A2    |   ← boxA in the rotation without the limit
	 *  1  +----------+
	 *  |  |    A1    |   ← boxA in the identical-only rotation
	 *  0  +----------+
	 *     0          10  x
	 * </pre>
	 */
	@Test
	public void testLoadIdenticalBoxOnly_acceptsOtherBoxHigherUp() {
		Box boxA = mixedIdenticalOnlyBox();
		Placement bottomPlacement = new Placement(boxA.getStackValue(0), 0, 0, 0, 0);
		pointCalculator.add(0, bottomPlacement);
		stack.add(bottomPlacement);

		// boxB directly on A1 is refused
		Box boxB = Box.newBuilder().withSize(10, 10, 1).withWeight(0).build();
		boxItems.add(new BoxItem(boxB));
		assertNull(ctrl.getPlacement(0, boxItems.size()));

		Placement middlePlacement = new Placement(boxA.getStackValue(1), stack.size(), 0, 0, 1);
		pointCalculator.add(pointCalculator.findPoint(0, 0, 1), middlePlacement);
		stack.add(middlePlacement);
		bottomPlacement.addLoad(middlePlacement, 100, boxA.getWeight());

		// on A2 it is accepted
		assertNotNull(ctrl.getPlacement(0, boxItems.size()));
	}

	/**
	 * An identical-only box put under boxes which are already there is checked against the boxes which would touch its
	 * top only: A1 in the identical-only rotation can go under A2 (boxA in the rotation without the limit), though A2
	 * carries boxB.
	 *
	 * <pre>
	 *  z
	 *  |
	 *  3  +----------+
	 *  |  |   boxB   |
	 *  2  +----------+
	 *  |  |    A2    |   ← boxA in the rotation without the limit
	 *  1  +----------+
	 *  |  |    A1    |   ← new boxA: ACCEPTED in both rotations
	 *  0  +----------+
	 *     0          10  x
	 * </pre>
	 */
	@Test
	public void testLoadIdenticalBoxOnly_putUnderAcceptsOtherBoxHigherUp() {
		Box boxA = mixedIdenticalOnlyBox();
		Box boxB = Box.newBuilder().withSize(10, 10, 1).withWeight(0).build();
		Placement middle = new Placement(boxA.getStackValue(1), 0, 0, 0, 1);
		Placement top = new Placement(boxB.getStackValue(0), 1, 0, 0, 2);
		middle.addLoad(top, 100L, top.getWeight());
		stack.add(middle);
		stack.add(top);

		WeightPressureCountIdenticalLoadAwarePlacementUtility utility = new WeightPressureCountIdenticalLoadAwarePlacementUtility(stack);
		utility.initialize(2);
		utility.populatePointSupportees(new DefaultPoint3D(0, 0, 0, 9, 9, 9), 1, 1);

		assertEquals(0.0, utility.calculateSupporteeLoad(boxA.getStackValue(0), 0, 0, 0, 9, 9));
		assertEquals(0.0, utility.calculateSupporteeLoad(boxA.getStackValue(1), 0, 0, 0, 9, 9));
	}

	/**
	 * An identical-only box cannot be put under a box of another type, which would touch its top.
	 *
	 * <pre>
	 *  z
	 *  |
	 *  2  +----------+
	 *  |  |   boxB   |
	 *  1  +----------+
	 *  |  |    A1    |   ← new boxA: REJECTED in the identical-only rotation, accepted in the other
	 *  0  +----------+
	 *     0          10  x
	 * </pre>
	 */
	@Test
	public void testLoadIdenticalBoxOnly_putUnderRejectsOtherBoxOnTop() {
		Box boxA = mixedIdenticalOnlyBox();
		Box boxB = Box.newBuilder().withSize(10, 10, 1).withWeight(0).build();
		stack.add(new Placement(boxB.getStackValue(0), 0, 0, 0, 1));

		WeightPressureCountIdenticalLoadAwarePlacementUtility utility = new WeightPressureCountIdenticalLoadAwarePlacementUtility(stack);
		utility.initialize(1);
		utility.populatePointSupportees(new DefaultPoint3D(0, 0, 0, 9, 9, 9), 1, 1);

		assertEquals(-1.0, utility.calculateSupporteeLoad(boxA.getStackValue(0), 0, 0, 0, 9, 9));
		assertEquals(0.0, utility.calculateSupporteeLoad(boxA.getStackValue(1), 0, 0, 0, 9, 9));
	}

	/**
	 * A box of the same {@link Box} goes on an identical-only box also when it is put under a box of another type: that box
	 * touches the new box, not the identical-only one. In the identical-only rotation, the new box itself refuses it.
	 *
	 * <pre>
	 *  z
	 *  |
	 *  3  +----------+
	 *  |  |   boxB   |   ← already there, held up elsewhere
	 *  2  +----------+
	 *  |  |    A2    |   ← new boxA: ACCEPTED in the rotation without the limit, REJECTED in the identical-only one
	 *  1  +----------+
	 *  |  |    A1    |   ← boxA in the identical-only rotation
	 *  0  +----------+
	 *     0          10  x
	 * </pre>
	 */
	@Test
	public void testLoadIdenticalBoxOnly_acceptsSameBoxCarryingOtherBox() {
		Box boxA = mixedIdenticalOnlyBox();
		Box boxB = Box.newBuilder().withSize(10, 10, 1).withWeight(0).build();
		stack.add(new Placement(boxA.getStackValue(0), 0, 0, 0, 0));
		stack.add(new Placement(boxB.getStackValue(0), 1, 0, 0, 2));

		WeightPressureCountIdenticalLoadAwarePlacementUtility utility = new WeightPressureCountIdenticalLoadAwarePlacementUtility(stack);
		utility.initialize(2);
		DefaultPoint3D point = new DefaultPoint3D(0, 0, 1, 9, 9, 9);
		utility.populatePointSupportees(point, 1, 1);
		utility.populatePointSupporters(point);

		assertEquals(0.0, utility.calculateSupporteeLoad(boxA.getStackValue(1), 0, 0, 1, 9, 9));
		assertTrue(utility.populateSupporters(boxA.getStackValue(1), 0, 0, 1, 9, 9));

		assertEquals(-1.0, utility.calculateSupporteeLoad(boxA.getStackValue(0), 0, 0, 1, 9, 9));
	}
}
