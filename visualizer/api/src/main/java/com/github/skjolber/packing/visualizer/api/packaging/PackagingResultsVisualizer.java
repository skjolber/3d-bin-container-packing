package com.github.skjolber.packing.visualizer.api.packaging;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * The root of the viewer's JSON: one or more results, for example the results of several packagers for the same order,
 * which the viewer shows one at a time and compares.
 */
public class PackagingResultsVisualizer {

	/**
	 * Version of the JSON format, which the viewer compares with its own to warn about files it may not show correctly.
	 * Increment it, and the viewer's ({@code FORMAT_VERSION} in {@code visualizer/viewer/src/model.ts}), when the format
	 * changes so that a viewer of one version would show a file of the other incorrectly.
	 */
	public static final int FORMAT_VERSION = 1;

	private int formatVersion = FORMAT_VERSION;

	private List<PackagingResultVisualizer> results = new ArrayList<>();

	public PackagingResultsVisualizer() {
	}

	public PackagingResultsVisualizer(PackagingResultVisualizer result) {
		results.add(result);
	}

	public int getFormatVersion() {
		return formatVersion;
	}

	public void setFormatVersion(int formatVersion) {
		this.formatVersion = formatVersion;
	}

	public List<PackagingResultVisualizer> getResults() {
		return results;
	}

	public void setResults(List<PackagingResultVisualizer> results) {
		this.results = results;
	}

	public boolean add(PackagingResultVisualizer result) {
		return results.add(result);
	}

	public String toJson() throws JsonProcessingException {
		ObjectMapper mapper = new ObjectMapper();
		return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(this);
	}
}
