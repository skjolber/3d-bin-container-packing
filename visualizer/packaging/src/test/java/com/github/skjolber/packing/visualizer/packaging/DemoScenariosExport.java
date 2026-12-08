package com.github.skjolber.packing.visualizer.packaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.skjolber.packing.visualizer.api.packaging.PackagingResultsVisualizer;
import com.github.skjolber.packing.visualizer.packaging.ShowcaseScenarios.Scenario;

/**
 * Writes the scenarios of {@link ShowcaseScenarios} for the online demo: one file per scenario, and {@code index.json}
 * which lists them with their titles, explanations, hints and colour modes. The viewer reads them when built with {@code REACT_APP_DEMO=true}
 * (see {@code visualizer/viewer/README.md}). Excluded from the build; run by hand, or by the GitHub Pages workflow, with
 * <pre>
 * ./mvnw -B -ntp -Pdev -pl visualizer/packaging -am -Dtest=DemoScenariosExport -Dsurefire.failIfNoSpecifiedTests=false test
 * </pre>
 * System property {@code demo.output}: the directory to write to (default the viewer's {@code public/scenarios}).
 */
public class DemoScenariosExport {

	@Test
	void export() throws Exception {
		File directory = new File(System.getProperty("demo.output", "../viewer/public/scenarios"));
		if(!directory.isDirectory() && !directory.mkdirs()) {
			throw new IOException("Unable to create " + directory);
		}

		List<Map<String, Object>> entries = new ArrayList<>();
		for (Scenario scenario : ShowcaseScenarios.SCENARIOS) {
			String file = scenario.id() + ".json";
			File output = new File(directory, file);
			System.out.println("Write " + scenario.id() + " to " + output);
			scenario.write(output);
			assertThat(output.length()).as("%s", output).isPositive();

			Map<String, Object> entry = new LinkedHashMap<>();
			entry.put("id", scenario.id());
			entry.put("title", scenario.title());
			entry.put("text", scenario.text());
			entry.put("hints", scenario.hints());
			if(scenario.colorMode() != null) {
				entry.put("colorMode", scenario.colorMode());
			}
			entry.put("file", file);
			entries.add(entry);
		}

		Map<String, Object> index = new LinkedHashMap<>();
		index.put("formatVersion", PackagingResultsVisualizer.FORMAT_VERSION);
		index.put("scenarios", entries);
		new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(new File(directory, "index.json"), index);
	}
}
