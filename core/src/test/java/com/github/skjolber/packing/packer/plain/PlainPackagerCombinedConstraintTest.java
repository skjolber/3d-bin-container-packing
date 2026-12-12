package com.github.skjolber.packing.packer.plain;

import static com.github.skjolber.packing.test.ascii.PackagerResultFigures.figure;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.packer.AbstractPackagerConstraintTest;
import com.github.skjolber.packing.test.assertj.PackagerResultAssert;

/**
 * PlainPackager integration tests verifying that multiple box constraints
 * work correctly when active simultaneously.  Each test pins one constraint
 * as the binding one while others are satisfied, then swaps roles.
 */
public class PlainPackagerCombinedConstraintTest extends AbstractPackagerConstraintTest {

	// -----------------------------------------------------------------------
	// C-1  Weight binds before box-count — rejected by weight
	// -----------------------------------------------------------------------

	/**
	 * The box allows up to 3 boxes stacked on top (boxCount=3), but the
	 * weight of the second box already exceeds the weight limit (maxLoadWeight=5).
	 * Weight is the binding constraint.
	 * <p>
	 * Both boxes weigh 10 so the comparator ties; insertion order places "bot"
	 * on the floor first.  "top" (w=10) then exceeds bot's maxLoadWeight=5 and
	 * goes to container-2.
	 *
	 * <pre>
	 *  z |
	 *  2 +----------+   top (w=10) → 10 &gt; maxLoadWeight 5  ✗ rejected by weight
	 *    |  top w=10|   (boxCount=3 would allow it: 1 ≤ 3)
	 *  1 +----------+
	 *    |  bot w=10|   maxLoadWeight=5  AND  maxLoadBoxCount=3
	 *  0 +----------+
	 *      0       10  x
	 *
	 *  container-1: [ bot ]
	 *  container-2: [ top ]
	 * </pre>
	 */
	@Test
	void weightBindsBeforeBoxCount() {
		Container c = container(10, 10, 2);
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			Box bot = Box.newBuilder().withId("bot")
					.withSize(10, 10, 1).withWeight(10)
					.withMaxLoadWeight(5).withMaxLoadBoxCount(3)
					.build();
			Box top = Box.newBuilder().withId("top")
					.withSize(10, 10, 1).withWeight(10).build();

			PackagerResult result = packager.newResultBuilder()
					.withContainerItem(new ContainerItem(c, 2))
					.withMaxContainerCount(2)
					.withBoxItems(List.of(new BoxItem(bot, 1), new BoxItem(top, 1)))
					.build();

			PackagerResultAssert.assertThat(result).isSuccess().hasContainerCount(2);
		} finally {
			packager.close();
		}
	}

	// -----------------------------------------------------------------------
	// C-2  Box-count binds before weight — rejected by count
	// -----------------------------------------------------------------------

	/**
	 * The box is light enough (weight well within maxLoadWeight=100), but the
	 * column depth of 3 exceeds maxLoadBoxCount=1.  Count is the binding
	 * constraint.
	 *
	 * <pre>
	 *  z |
	 *  3 +----------+   C — 2 levels above A  → count=2 > 1  ✗ rejected by count
	 *    |    C w=1 |   (weight would allow it: 2 ≤ 100)
	 *  2 +----------+
	 *    |    B w=1 |   1 level above A → ok
	 *  1 +----------+
	 *    |    A w=1 |   maxLoadWeight=100  AND  maxLoadBoxCount=1
	 *  0 +----------+
	 *      0       10  x
	 *
	 *  container-1: [ A, B ]
	 *  container-2: [ C ]
	 * </pre>
	 */
	@Test
	void boxCountBindsBeforeWeight() {
		Container c = container(10, 10, 3);
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			Box box = Box.newBuilder().withId("box")
					.withSize(10, 10, 1).withWeight(1)
					.withMaxLoadWeight(100).withMaxLoadBoxCount(1)
					.build();

			PackagerResult result = packager.newResultBuilder()
					.withContainerItem(new ContainerItem(c, 2))
					.withMaxContainerCount(2)
					.withBoxItems(List.of(new BoxItem(box, 3)))
					.build();

			PackagerResultAssert.assertThat(result).isSuccess().hasContainerCount(2);
			PackagerResultAssert.assertThat(result).hasStackSize(0, 2);
			PackagerResultAssert.assertThat(result).hasStackSize(1, 1);
		} finally {
			packager.close();
		}
	}

	// -----------------------------------------------------------------------
	// C-3  Pressure binds with weight both active — pressure is the trigger
	// -----------------------------------------------------------------------

	/**
	 * Both maxLoadWeight and maxLoadPressure are set.  The top box's weight
	 * satisfies maxLoadWeight but produces a pressure above maxLoadPressure.
	 * Pressure is the binding constraint.
	 *
	 * <pre>
	 *  z |
	 *  2 +----+   top (w=8)  weight 8 ≤ maxLoadWeight 10  ✓ weight ok
	 *    |top |              pressure 8/10 = 0.8 &gt; maxLoadPressure 0.5  ✗ pressure fails
	 *  1 +----+
	 *    |bot |   2×5 base (area=10), maxLoadWeight=10, maxLoadPressure=0  (rounded to int=0)
	 *  0 +----+
	 *
	 * Note: pressure is integer; use maxLoadPressure=0 to mean "< 1 weight per area unit"
	 * so any non-zero weight box is rejected.
	 *
	 *  z |
	 *  2 +----+
	 *    |top |   top (w=1)  pressure = 1/10 = 0.1 → integer comparison: 1 > 0×10=0  ✗
	 *  1 +----+
	 *    |bot |   2×5 base (area=10), maxLoadWeight=10, maxLoadPressure=0
	 *  0 +----+
	 *      0 2  x
	 *
	 *  container-1: [ bot ]
	 *  container-2: [ top ]
	 * </pre>
	 */
	@Test
	void pressureBindsWhenWeightWouldAllow() {
		Container c = container(2, 5, 2);
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			// maxLoadPressure=0 means any weight > 0 * area = 0 → always fails
			Box bot = Box.newBuilder().withId("bot")
					.withSize(2, 5, 1).withWeight(1).withMaxLoadWeight(10).withMaxLoadPressure(0)
					.withRotate2D().build();
			Box top = Box.newBuilder().withId("top")
					.withSize(2, 5, 1).withWeight(1).withRotate2D().build();

			PackagerResult result = packager.newResultBuilder()
					.withContainerItem(new ContainerItem(c, 2))
					.withMaxContainerCount(2)
					.withBoxItems(List.of(new BoxItem(bot, 1), new BoxItem(top, 1)))
					.build();
			// <figure>
			// container 1 of 2: container
			//             /---------------|   y   z                         y                         z
			//            /               /|       1 +---------------+       5 +---------------+       1 +---------------------------------------+
			//           /               / | /       |               |         |               |         |                                       |
			//          /               /  |/        |      bot      |         |               |         |                  bot                  |
			//         /               /   | 5       |               |         |               |         |                                       |
			//        /               /   /        0 +---------------+         |               |       0 +---------------------------------------+
			//   z   /               /   /           0               2   x     |               |         0                                       5   y
			//      /               /   /                                      |               |
			//   | /               /   /                                       |               |
			//   |/               /   /                                        |               |
			// 1 |---------------|   /                                         |               |
			//   |               |  /                                          |      bot      |
			//   |      bot      | /                                           |               |
			//   |               |/                                            |               |
			// 0 |---------------|-- x                                         |               |
			//   0               2                                             |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                               0 +---------------+
			//                                                                 0               2   x
			//
			// container 2 of 2: container
			//             /---------------|   y   z                         y                         z
			//            /               /|       1 +---------------+       5 +---------------+       1 +---------------------------------------+
			//           /               / | /       |               |         |               |         |                                       |
			//          /               /  |/        |      top      |         |               |         |                  top                  |
			//         /               /   | 5       |               |         |               |         |                                       |
			//        /               /   /        0 +---------------+         |               |       0 +---------------------------------------+
			//   z   /               /   /           0               2   x     |               |         0                                       5   y
			//      /               /   /                                      |               |
			//   | /               /   /                                       |               |
			//   |/               /   /                                        |               |
			// 1 |---------------|   /                                         |               |
			//   |               |  /                                          |      top      |
			//   |      top      | /                                           |               |
			//   |               |/                                            |               |
			// 0 |---------------|-- x                                         |               |
			//   0               2                                             |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                               0 +---------------+
			//                                                                 0               2   x
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess().hasContainerCount(2);
		} finally {
			packager.close();
		}
	}

	// -----------------------------------------------------------------------
	// C-3b  Weight binds with pressure both active — pressure does not take precedence
	// -----------------------------------------------------------------------

	/**
	 * Both maxLoadWeight and maxLoadPressure are set, and the weight limit refuses a load which the
	 * pressure limit allows: top (w=10) on bot is 10 &gt; maxLoadWeight=5, while its pressure is
	 * 10/10 = 1 &le; maxLoadPressure=2. Both limits are checked, so top goes to a second container;
	 * with the pressure limit alone, top is stacked on bot in one container.
	 */
	@Test
	void weightBindsWhenPressureWouldAllow() {
		Container c = container(2, 5, 2);
		try (PlainPackager packager = PlainPackager.newBuilder().build()) {
			Box bot = Box.newBuilder().withId("bot")
					.withSize(2, 5, 1).withWeight(10)
					.withMaxLoadWeight(5).withMaxLoadPressure(2.0)
					.build();
			Box top = Box.newBuilder().withId("top")
					.withSize(2, 5, 1).withWeight(10).build();

			PackagerResult result = packager.newResultBuilder()
					.withContainerItem(new ContainerItem(c, 2))
					.withMaxContainerCount(2)
					.withBoxItems(List.of(new BoxItem(bot, 1), new BoxItem(top, 1)))
					.build();
			// <figure>
			// container 1 of 2: container
			//             /---------------|   y   z                         y                         z
			//            /               /|       1 +---------------+       5 +---------------+       1 +---------------------------------------+
			//           /               / | /       |               |         |               |         |                                       |
			//          /               /  |/        |      bot      |         |               |         |                  bot                  |
			//         /               /   | 5       |               |         |               |         |                                       |
			//        /               /   /        0 +---------------+         |               |       0 +---------------------------------------+
			//   z   /               /   /           0               2   x     |               |         0                                       5   y
			//      /               /   /                                      |               |
			//   | /               /   /                                       |               |
			//   |/               /   /                                        |               |
			// 1 |---------------|   /                                         |               |
			//   |               |  /                                          |      bot      |
			//   |      bot      | /                                           |               |
			//   |               |/                                            |               |
			// 0 |---------------|-- x                                         |               |
			//   0               2                                             |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                               0 +---------------+
			//                                                                 0               2   x
			//
			// container 2 of 2: container
			//             /---------------|   y   z                         y                         z
			//            /               /|       1 +---------------+       5 +---------------+       1 +---------------------------------------+
			//           /               / | /       |               |         |               |         |                                       |
			//          /               /  |/        |      top      |         |               |         |                  top                  |
			//         /               /   | 5       |               |         |               |         |                                       |
			//        /               /   /        0 +---------------+         |               |       0 +---------------------------------------+
			//   z   /               /   /           0               2   x     |               |         0                                       5   y
			//      /               /   /                                      |               |
			//   | /               /   /                                       |               |
			//   |/               /   /                                        |               |
			// 1 |---------------|   /                                         |               |
			//   |               |  /                                          |      top      |
			//   |      top      | /                                           |               |
			//   |               |/                                            |               |
			// 0 |---------------|-- x                                         |               |
			//   0               2                                             |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                                 |               |
			//                                                               0 +---------------+
			//                                                                 0               2   x
			// </figure>
			figure(result);

			PackagerResultAssert.assertThat(result).isSuccess().hasContainerCount(2);

			Box pressureOnly = Box.newBuilder().withId("bot")
					.withSize(2, 5, 1).withWeight(10)
					.withMaxLoadPressure(2.0)
					.build();

			PackagerResult pressureOnlyResult = packager.newResultBuilder()
					.withContainerItem(new ContainerItem(c, 2))
					.withMaxContainerCount(2)
					.withBoxItems(List.of(new BoxItem(pressureOnly, 1), new BoxItem(top, 1)))
					.build();
			// <figure>
			//             /---------------|       z                         y                         z
			//            /               /|       2 +---------------+       5 +---------------+       2 +---------------------------------------+
			//           /               / |         |               |         |               |         |                                       |
			//          /               /  |         |      top      |         |               |         |                  top                  |
			//         /               /   |   y     |               |         |               |         |                                       |
			//        /               /   /|       1 +---------------+         |               |       1 +---------------------------------------+
			//   z   /               /   / | /       |               |         |               |         |                                       |
			//      /               /   /  |/        |      bot      |         |               |         |                  bot                  |
			//   | /               /   /   | 5       |               |         |               |         |                                       |
			//   |/               /   /   /        0 +---------------+         |               |       0 +---------------------------------------+
			// 2 |---------------|   /   /           0               2   x     |               |         0                                       5   y
			//   |               |  /   /                                      |      top      |
			//   |      top      | /   /                                       |               |
			//   |               |/   /                                        |               |
			// 1 |---------------|   /                                         |               |
			//   |               |  /                                          |               |
			//   |      bot      | /                                           |               |
			//   |               |/                                            |               |
			// 0 |---------------|-- x                                         |               |
			//   0               2                                             |               |
			//                                                                 |               |
			//                                                               0 +---------------+
			//                                                                 0               2   x
			// </figure>
			figure(pressureOnlyResult);

			PackagerResultAssert.assertThat(pressureOnlyResult).isSuccess().hasContainerCount(1);
			PackagerResultAssert.assertThat(pressureOnlyResult).hasStackSize(0, 2);
		}
	}

	// -----------------------------------------------------------------------
	// C-4  Identical-only + box count — fourth box rejected by depth
	// -----------------------------------------------------------------------

	/**
	 * Box type A has both {@code maxLoadIdenticalBoxCount=2} and is identical-only.
	 * Three A boxes form a valid column (depth=2).  The fourth would be depth=3
	 * — rejected by the count part of the identical constraint.
	 *
	 * <pre>
	 *  z |
	 *  4 +----------+
	 *    |    A4    |   A4 — depth=3 > 2  ✗ rejected
	 *  3 +----------+
	 *    |    A3    |   depth=2 ≤ 2  ✓ ok (at limit)
	 *  2 +----------+
	 *    |    A2    |   depth=1 ≤ 2  ✓ ok
	 *  1 +----------+
	 *    |    A1    |   maxLoadIdenticalBoxCount = 2
	 *  0 +----------+
	 *      0       10  x
	 *
	 *  container-1: [ A1, A2, A3 ]
	 *  container-2: [ A4 ]
	 * </pre>
	 */
	@Test
	void identicalAndBoxCount_fourthRejected() {
		Container c = container(10, 10, 4);
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			Box a = Box.newBuilder().withId("A")
					.withSize(10, 10, 1).withWeight(1).withMaxLoadIdenticalBoxCount(2)
					.build();

			PackagerResult result = packager.newResultBuilder()
					.withContainerItem(new ContainerItem(c, 2))
					.withMaxContainerCount(2)
					.withBoxItems(List.of(new BoxItem(a, 4)))
					.build();

			PackagerResultAssert.assertThat(result).isSuccess().hasContainerCount(2);
			PackagerResultAssert.assertThat(result).hasStackSize(0, 3);
			PackagerResultAssert.assertThat(result).hasStackSize(1, 1);
		} finally {
			packager.close();
		}
	}

	// -----------------------------------------------------------------------
	// C-5  Weight + pressure + box count — three constraints, count binds
	// -----------------------------------------------------------------------

	/**
	 * Three constraints active simultaneously.  Weight and pressure are
	 * generous; only box count creates the actual rejection of the third box.
	 *
	 * <pre>
	 *  z |
	 *  3 +----------+
	 *    |    C w=1 |   C — weight ok (1≤100), pressure ok, count=2>1  ✗ rejected
	 *  2 +----------+
	 *    |    B w=1 |   count=1 ≤ 1  ✓
	 *  1 +----------+
	 *    |    A w=1 |   maxLoadWeight=100, maxLoadPressure=100, maxLoadBoxCount=1
	 *  0 +----------+
	 *      0       10  x
	 *
	 *  container-1: [ A, B ]
	 *  container-2: [ C ]
	 * </pre>
	 */
	@Test
	void tripleConstraint_boxCountBinds() {
		Container c = container(10, 10, 3);
		PlainPackager packager = PlainPackager.newBuilder().build();
		try {
			List<BoxItem> items = new ArrayList<>();
			items.add(new BoxItem(Box.newBuilder().withId("A")
					.withSize(10, 10, 1).withWeight(1)
					.withMaxLoadWeight(100).withMaxLoadPressure(100).withMaxLoadBoxCount(1)
					.build(), 1));
			items.add(new BoxItem(Box.newBuilder().withId("B")
					.withSize(10, 10, 1).withWeight(1).build(), 1));
			items.add(new BoxItem(Box.newBuilder().withId("C")
					.withSize(10, 10, 1).withWeight(1).build(), 1));

			PackagerResult result = packager.newResultBuilder()
					.withContainerItem(new ContainerItem(c, 2))
					.withMaxContainerCount(2)
					.withBoxItems(items)
					.build();

			PackagerResultAssert.assertThat(result).isSuccess().hasContainerCount(2);
			PackagerResultAssert.assertThat(result).hasStackSize(0, 2);
			PackagerResultAssert.assertThat(result).hasStackSize(1, 1);
		} finally {
			packager.close();
		}
	}
}
