package com.github.skjolber.packing.visualizer.packaging;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.visualizer.packaging.ShowcaseScenarios.Scenario;

/**
 * A showcase for the viewer: writes one scenario after another to the viewer's {@code containers.json}, with a delay
 * between them, so that the features can be seen in turn. Start the viewer ({@code npm start} in
 * {@code visualizer/viewer}), then run this test by hand, for example with
 * <pre>
 * ./mvnw -B -ntp -Pdev -pl visualizer/packaging -am -Dtest=ShowcaseVisualizationTest -Dsurefire.failIfNoSpecifiedTests=false -Dshowcase.delay=20 test
 * </pre>
 * System properties: {@code showcase.delay}, seconds per scenario (default 15), and {@code showcase.rounds}, the number
 * of times to cycle through the scenarios (default 1). The scenarios are in {@link ShowcaseScenarios}.
 */
public class ShowcaseVisualizationTest extends AbstractPackagerTest {

	@Test
	void showcase() throws Exception {
		long delay = Long.getLong("showcase.delay", 15) * 1000;
		int rounds = Integer.getInteger("showcase.rounds", 1);

		List<Scenario> scenarios = ShowcaseScenarios.SCENARIOS;
		for (int round = 0; round < rounds; round++) {
			int index = 1;
			for (Scenario scenario : scenarios) {
				System.out.println("Showcase " + index++ + "/" + scenarios.size() + ": " + scenario.title() + ": " + scenario.text());
				for (String hint : scenario.hints()) {
					System.out.println(" * " + hint);
				}
				scenario.write(OUTPUT);
				Thread.sleep(delay);
			}
		}
	}
}
