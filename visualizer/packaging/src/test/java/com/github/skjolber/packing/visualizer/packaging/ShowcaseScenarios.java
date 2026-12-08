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
	 * @param id      identifier, for file names and links
	 * @param title   short title
	 * @param caption what to look at
	 * @param writer  writes the scenario's JSON to a file
	 */
	record Scenario(String id, String title, String caption, ScenarioWriter writer) {

		void write(File output) throws Exception {
			writer.write(output);
		}
	}

	static final List<Scenario> SCENARIOS = List.of(
			scenario("comparing-packagers", "Comparing packagers",
					"One order packed by four packagers: press R or click a row. The composite packager fits the order in a smaller container.",
					PackagerComparisonVisualizationTest::new, PackagerComparisonVisualizationTest::compareOnOneOrder),
			scenario("load-limits", "Load limits",
					"Boxes which carry at most a given weight. Hover a box for its load and the boxes which support it.",
					WeightConstraintVisualizationTest::new, WeightConstraintVisualizationTest::plainPackager),
			scenario("validation", "Validation",
					"An overloaded column: invalid boxes are outlined in red, with the reasons in the summary.",
					InvalidResultVisualizationTest::new, InvalidResultVisualizationTest::overloadedColumn),
			scenario("groups-and-support", "Groups and support",
					"Press C for the group, support and load colour modes. The sphere is the centre of gravity.",
					SupportAndGroupsVisualizationTest::new, SupportAndGroupsVisualizationTest::groupsWithSupport),
			scenario("insertion-order", "Insertion order",
					"A door at the end (orange): press R for the search order (invalid) and the insertion order, and step through the boxes with A and D.",
					InsertionOrderVisualizationTest::new, InsertionOrderVisualizationTest::searchOrderAndInsertionOrder),
			scenario("obstacles", "Obstacles",
					"Boxes already in the container (dark grey): nothing is placed under the shelf or behind the block.",
					InsertionOrderVisualizationTest::new, InsertionOrderVisualizationTest::obstacles),
			scenario("deliveries", "Deliveries",
					"A van with a door: press R for without stops (blocked boxes in red) and three stops, and C for the extraction order colours.",
					DeliveryVisualizationTest::new, DeliveryVisualizationTest::stops),
			scenario("container-priority", "Container priority",
					"Urgent boxes in the first containers, then normal, then later. Hover a box for its priority.",
					DeliveryVisualizationTest::new, DeliveryVisualizationTest::containerPriorities),
			scenario("container-costs", "Container costs",
					"Press R: with costs, two cheap containers instead of one expensive.",
					ContainerCostVisualizationTest::new, ContainerCostVisualizationTest::withAndWithoutCosts),
			scenario("virtual-boxes", "Virtual boxes",
					"Press R: identical boxes grouped into layouts before packing.",
					VirtualBoxVisualizationTest::new, VirtualBoxVisualizationTest::directAndWithVirtualBoxes));

	private static <T extends AbstractPackagerTest> Scenario scenario(String id, String title, String caption, Supplier<T> factory, ScenarioMethod<T> method) {
		return new Scenario(id, title, caption, output -> {
			T test = factory.get();
			test.setOutput(output);
			method.write(test);
		});
	}

	private ShowcaseScenarios() {
	}
}
