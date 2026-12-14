package com.github.skjolber.packing.visualizer.packaging;

import java.io.File;
import java.util.List;
import java.util.function.Supplier;

/**
 * The scenarios of the showcase and of the online demo, each with what to look at. {@link ShowcaseVisualizationTest}
 * writes them one after another to the viewer's file, and {@link DemoScenariosExport} writes each to a file of its own.
 */
public final class ShowcaseScenarios {

	@FunctionalInterface
	interface ScenarioMethod<T> {
		void write(T test) throws Exception;
	}

	@FunctionalInterface
	interface ScenarioWriter {
		void write(File output) throws Exception;
	}

	/**
	 * A scenario.
	 *
	 * @param id        identifier, for file names and links
	 * @param title     short title
	 * @param text      what it shows, and what the feature does
	 * @param hints     what to look at, or try, in the viewer
	 * @param colorMode the viewer's colour mode to start in (see {@code colorModes.ts} in the viewer), or null for the default
	 * @param writer    writes the scenario's JSON to a file
	 */
	record Scenario(String id, String title, String text, List<String> hints, String colorMode, ScenarioWriter writer) {

		void write(File output) throws Exception {
			writer.write(output);
		}
	}

	static final List<Scenario> SCENARIOS = List.of(
			scenario("comparing-packagers", "Comparing packagers",
					"The same order of 16 boxes, packed by four packagers. The containers are tried from small to large. "
							+ "Plain and LAFF are fast heuristics, and need the large container. Fast brute force tries many orders and rotations of "
							+ "the boxes, and fits them in the medium one. The composite packager runs the plain packager first, and brute force only where it helps.",
					List.of("Press R, or click a row in the table, to switch between the packagers.",
							"Compare the volume used and the time (ms) in the table."),
					null,
					PackagerComparisonVisualizationTest::new, PackagerComparisonVisualizationTest::compareOnOneOrder),
			scenario("load-limits", "Load limits",
					"A box can have a max load weight: how much may rest on it. The heavy boxes weigh 20 kg. The fragile boxes weigh 2 kg, "
							+ "but carry at most 1 kg, so nothing can be stacked on them. The packager puts the heavy boxes at the bottom and the "
							+ "fragile boxes on top: some fragile boxes are in the second layer, and the room above them stays empty, while the others "
							+ "are on heavy boxes in the third layer.",
					List.of("Hover a box for its weight, its max load weight, and the boxes which support it.",
							"Press play: the heavy boxes are loaded first, then the fragile boxes."),
					null,
					WeightConstraintVisualizationTest::new, WeightConstraintVisualizationTest::fragileOnTop),
			scenario("validation", "Validation",
					"The validators check a result: that the boxes fit, do not overlap, and are within their limits. This column is invalid: "
							+ "each box weighs 5 kg and carries at most 6 kg, but the bottom box carries the three above it (15 kg), and the next one 10 kg. "
							+ "Invalid boxes are outlined in red, and the summary lists the reasons.",
					List.of("The colours show the load against the max load weight: green none, red at or over the limit.",
							"Hover the bottom box for its load."),
					"load",
					InvalidResultVisualizationTest::new, InvalidResultVisualizationTest::overloadedColumn),
			scenario("groups", "Groups",
					"Boxes which belong together, such as the boxes of one customer order, form a group. A group is packed into one container, "
							+ "and its boxes are loaded together, so that it can be unloaded as a unit. Here four orders, of five boxes each, fill two containers.",
					List.of("Each colour is an order. Press C for the other colour modes.",
							"Press play to see the orders loaded one after the other."),
					"group",
					SupportAndGroupsVisualizationTest::new, SupportAndGroupsVisualizationTest::groups),
			scenario("support", "Support",
					"By default, a box may hang over the edge of the boxes below it. With full support, every box rests completely on the floor "
							+ "or on other boxes. The colours show how much of the bottom of each box is supported: green fully, yellow half, red not at all.",
					List.of("Press R, or click a row in the table, to compare without and with full support.",
							"Hover a box for its supported area."),
					"support",
					SupportAndGroupsVisualizationTest::new, SupportAndGroupsVisualizationTest::support),
			scenario("loading-order", "Loading order",
					"This van is loaded through the door at the end (orange). The packager lists the boxes in an order in which they can be "
							+ "loaded: each box is pushed in from the door without passing a box loaded before it, and rests on the floor or on boxes "
							+ "loaded before it. Mostly the boxes go from the back towards the door, row by row, and from the floor up.",
					List.of("Press play to see the boxes loaded one by one.",
							"Or step through them with the step buttons (keys A and D)."),
					null,
					InsertionOrderVisualizationTest::new, InsertionOrderVisualizationTest::loadingOrder),
			scenario("web-shop-order", "Web shop order",
					"The same van, as the order of a web shop: each box is a product with a name, a vendor and a picture, which the file holds "
							+ "(the box properties image and vendor). The packing instructions show them on the boxes and in the list of products; "
							+ "this viewer does not.",
					List.of("Open it in the packing instructions: instructions/?scenario=web-shop-order",
							"Press play to see the boxes loaded one by one."),
					null,
					InsertionOrderVisualizationTest::new, InsertionOrderVisualizationTest::webShopOrder),
			scenario("obstacles", "Obstacles",
					"Obstacles are things already in the container, which the boxes are packed around: here the wheel arches along the side walls "
							+ "of a van, and a cabinet in a corner at the back (dark grey). The boxes are loaded through the door (orange), so no box is placed "
							+ "where an obstacle is in its way.",
					List.of("Drag with the left mouse button to look at the van from another side.",
							"Press play to see the loading order."),
					null,
					InsertionOrderVisualizationTest::new, InsertionOrderVisualizationTest::obstacles),
			scenario("deliveries", "Deliveries",
					"A van makes three stops. Each box has an extraction order: the stop where it is taken out. The packager places the boxes so "
							+ "that, at each stop, no box for a later stop is on top of them or between them and the door (orange): they can be taken out "
							+ "without moving the others. Mostly, the boxes for the last stop are at the back.",
					List.of("Each colour is a stop.",
							"Press play: the boxes for the last stop are loaded first.",
							"Press R, or click a row in the table, to compare with the same boxes packed without stops: boxes for the first stop are then blocked by others (outlined in red), so that result is invalid."),
					"extraction",
					DeliveryVisualizationTest::new, DeliveryVisualizationTest::stops),
			scenario("container-priority", "Container priority",
					"When the boxes need several containers, the container priority says which boxes go in the first ones, for example "
							+ "because the first pallet is shipped first. Urgent boxes (priority 1) are packed first, then normal boxes (2), then the "
							+ "boxes for later (3): no box is in a later pallet than a box of a higher priority number. Where there is room, a box "
							+ "goes in an earlier pallet: one normal box fills the first pallet, and one box for later the second.",
					List.of("The colours show the priority: red urgent, yellow normal, green later.",
							"Hover a box for its priority.",
							"Press play to see the pallets filled one after the other."),
					"priority",
					DeliveryVisualizationTest::new, DeliveryVisualizationTest::containerPriorities),
			scenario("container-costs", "Container costs",
					"Containers can have a cost. These three boxes fit in one large container, or in two small ones. Without costs, the packager "
							+ "uses as few containers as possible: one large. With a cost of 100 for a small container and 250 for a large one, two small "
							+ "containers (200) are cheaper.",
					List.of("Press R, or click a row in the table, to compare without and with costs; the table shows the cost."),
					null,
					ContainerCostVisualizationTest::new, ContainerCostVisualizationTest::withAndWithoutCosts),
			scenario("virtual-boxes", "Virtual boxes",
					"Many identical boxes take long to pack one by one. Virtual boxes first combine identical boxes into larger blocks, which "
							+ "are packed as one box, and split again in the result. Here 40 small and 6 larger boxes.",
					List.of("Press R, or click a row in the table, to compare with packing the boxes one by one; the table shows the time (ms)."),
					null,
					VirtualBoxVisualizationTest::new, VirtualBoxVisualizationTest::directAndWithVirtualBoxes));

	private static <T extends AbstractPackagerTest> Scenario scenario(String id, String title, String text, List<String> hints, String colorMode, Supplier<T> factory,
			ScenarioMethod<T> method) {
		return new Scenario(id, title, text, hints, colorMode, output -> {
			T test = factory.get();
			test.setOutput(output);
			method.write(test);
		});
	}

	private ShowcaseScenarios() {
	}
}
