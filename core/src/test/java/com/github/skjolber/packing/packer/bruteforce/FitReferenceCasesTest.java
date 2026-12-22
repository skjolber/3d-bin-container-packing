package com.github.skjolber.packing.packer.bruteforce;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.packer.AbstractPackagerTest;
import com.github.skjolber.packing.test.assertj.PackagerResultAssert;

/**
 * The reference cases shared with the assembly library (3d-bin-packaging-triage): the resource {@code fit-cases.txt} next to this class, which is byte for
 * byte the same file there ({@code test/reference/fit-cases.txt}, read by {@code test/test_reference.c}, written by {@code test/reference/make_cases.py}).
 * A case is one container, two to nine boxes which may take any rotation, and whether all of them fit; the header of the file gives the format and
 * where the verdicts come from. The file is a catalogue of corners: boxes against the sides of the container, rotations, the volume of the boxes against
 * the container's, shapes of the packing, identical boxes, the same case written another way, the limits of the numbers, and cases which need the whole
 * search.
 *
 * Each case runs on the brute-force packager, the parallel brute-force packager (two threads) and the fast brute-force packager, with one container and
 * a deadline, in each configuration of the packager listed below: the defaults, the tree search for any number of boxes (by default it starts at
 * {@link AbstractBruteForcePackager#DEFAULT_TREE_SEARCH_MIN_BOXES} boxes), the tree search which returns the loop's arrangement, the tree search without
 * work stealing or on two threads, the loop over the box orders instead of the tree, reverse orders skipped, and identical boxes as box items of their
 * own instead of one box item with a count. All configurations must agree with the file:
 * <ul>
 * <li>{@code nofit}: the packager must not succeed.</li>
 * <li>{@code fits}: the packager must succeed, with every box placed inside the container and no two boxes overlapping. The fast packager tries each
 * rotation at one point only, so a case marked {@code !java-fast} is one it may miss: there only a packing it does return is checked.</li>
 * <li>A case marked {@code !java} is not run (the comment above it in the file says why), and shows as skipped.</li>
 * <li>A packager which reaches the deadline has given no verdict, and fails the case.</li>
 * </ul>
 * The loop over the box orders, reverse orders skipped and identical boxes as box items of their own run on the cases of at most
 * {@value #SMALL_MAX_BOXES} boxes: with seven or eight boxes they take seconds per case, and more than ten seconds on some. The cases of
 * {@value #MOST_BOXES} boxes run in the default configuration of each packager only; the others stop at {@value #TREE_MAX_BOXES} boxes.
 * The cases are data, so the test has no figures: the comments in the file describe them.
 */
public class FitReferenceCasesTest extends AbstractPackagerTest {

	private static final String RESOURCE = "fit-cases.txt";

	/** The slowest case that runs here takes a few seconds; the deadline is only so that a packager which does not finish fails the case */
	private static final long INTERRUPT_DURATION = 60_000;

	/**
	 * The most boxes of a case for the configurations which take seconds per case with more: the loop over the box orders (which is also what skipping
	 * reverse orders runs), and identical boxes as box items of their own
	 */
	private static final int SMALL_MAX_BOXES = 6;

	/** The most boxes a case of the file has: the default configuration of each packager runs on every case */
	private static final int MOST_BOXES = 9;

	/** The most boxes of a case for the other configurations of the tree search */
	private static final int TREE_MAX_BOXES = 8;

	/** The tree search is the default from this many boxes: the configuration which asks for it runs on the cases with fewer */
	private static final int NO_TREE_BY_DEFAULT_MAX_BOXES = AbstractBruteForcePackager.DEFAULT_TREE_SEARCH_MIN_BOXES - 1;

	private interface PackagerFactory {

		AbstractBruteForcePackager newPackager();
	}

	/** A way to build a packager, and to hand it the boxes */
	private static final class Configuration {

		final String name;
		/** every box a box item of its own; otherwise identical boxes are one box item with a count */
		final boolean oneItemPerBox;
		final int maxBoxes;
		final PackagerFactory factory;

		Configuration(String name, boolean oneItemPerBox, int maxBoxes, PackagerFactory factory) {
			this.name = name;
			this.oneItemPerBox = oneItemPerBox;
			this.maxBoxes = maxBoxes;
			this.factory = factory;
		}
	}

	private static final Configuration[] BRUTE_FORCE = {
			new Configuration("defaults", false, MOST_BOXES, () -> BruteForcePackager.newBuilder().build()),
			new Configuration("tree search for any number of boxes", false, NO_TREE_BY_DEFAULT_MAX_BOXES, () -> BruteForcePackager
					.newBuilder()
					.withTreeSearchMinBoxes(0)
					.build()),
			new Configuration("tree search for any number of boxes, the loop's arrangement", false, TREE_MAX_BOXES, () -> BruteForcePackager
					.newBuilder()
					.withTreeSearchMinBoxes(0)
					.withTreeSearchAnyBest(false)
					.build()),
			new Configuration("reverse orders skipped", false, SMALL_MAX_BOXES, () -> BruteForcePackager
					.newBuilder()
					.withSkipReversePermutations(true)
					.build()),
			new Configuration("loop over the orders", false, SMALL_MAX_BOXES, () -> BruteForcePackager
					.newBuilder()
					.withTreeSearch(false)
					.build()),
			new Configuration("loop over the orders, reverse orders skipped", false, SMALL_MAX_BOXES, () -> BruteForcePackager
					.newBuilder()
					.withTreeSearch(false)
					.withSkipReversePermutations(true)
					.build()),
			new Configuration("one box item per box", true, SMALL_MAX_BOXES, () -> BruteForcePackager.newBuilder().build()),
			new Configuration("one box item per box, loop over the orders", true, SMALL_MAX_BOXES, () -> BruteForcePackager
					.newBuilder()
					.withTreeSearch(false)
					.build()),
	};

	private static final Configuration[] PARALLEL_BRUTE_FORCE = {
			new Configuration("defaults", false, MOST_BOXES, () -> ParallelBruteForcePackager
					.newBuilder()
					.withThreads(2)
					.build()),
			new Configuration("tree search for any number of boxes", false, NO_TREE_BY_DEFAULT_MAX_BOXES, () -> ParallelBruteForcePackager
					.newBuilder()
					.withThreads(2)
					.withTreeSearchMinBoxes(0)
					.build()),
			new Configuration("tree search for any number of boxes, no work stealing", false, TREE_MAX_BOXES, () -> ParallelBruteForcePackager
					.newBuilder()
					.withThreads(2)
					.withTreeSearchMinBoxes(0)
					.withTreeSearchStealing(false)
					.build()),
			new Configuration("loop over the orders", false, SMALL_MAX_BOXES, () -> ParallelBruteForcePackager
					.newBuilder()
					.withThreads(2)
					.withTreeSearch(false)
					.build()),
			new Configuration("loop over the orders, reverse orders skipped", false, SMALL_MAX_BOXES, () -> ParallelBruteForcePackager
					.newBuilder()
					.withThreads(2)
					.withTreeSearch(false)
					.withSkipReversePermutations(true)
					.build()),
			new Configuration("one box item per box", true, SMALL_MAX_BOXES, () -> ParallelBruteForcePackager
					.newBuilder()
					.withThreads(2)
					.build()),
	};

	private static final Configuration[] FAST_BRUTE_FORCE = {
			new Configuration("defaults", false, MOST_BOXES, () -> FastBruteForcePackager.newBuilder().build()),
			new Configuration("tree search for any number of boxes", false, NO_TREE_BY_DEFAULT_MAX_BOXES, () -> FastBruteForcePackager
					.newBuilder()
					.withTreeSearchMinBoxes(0)
					.build()),
			new Configuration("tree search for any number of boxes, two threads", false, TREE_MAX_BOXES, () -> FastBruteForcePackager
					.newBuilder()
					.withTreeSearchMinBoxes(0)
					.withThreads(2)
					.build()),
			new Configuration("loop over the orders", false, SMALL_MAX_BOXES, () -> FastBruteForcePackager
					.newBuilder()
					.withTreeSearch(false)
					.build()),
			new Configuration("one box item per box", true, SMALL_MAX_BOXES, () -> FastBruteForcePackager.newBuilder().build()),
	};

	static final class FitCase {

		final String name;
		final boolean fits;
		final int[] container;
		final List<int[]> boxes = new ArrayList<>();
		final Set<String> marks = new HashSet<>();

		FitCase(String name, boolean fits, int[] container) {
			this.name = name;
			this.fits = fits;
			this.container = container;
		}

		@Override
		public String toString() {
			return name;
		}
	}

	private static int[] size(String token, int lineNumber) {
		String[] parts = token.split("x", -1);
		if(parts.length != 3) {
			throw new IllegalStateException(RESOURCE + " line " + lineNumber + ": not a size: " + token);
		}
		int[] size = new int[3];
		for (int i = 0; i < 3; i++) {
			if(!parts[i].matches("[1-9][0-9]{0,9}") || Long.parseLong(parts[i]) > Integer.MAX_VALUE) {
				throw new IllegalStateException(RESOURCE + " line " + lineNumber + ": not a size: " + token);
			}
			size[i] = Integer.parseInt(parts[i]);
		}
		return size;
	}

	static List<FitCase> cases() throws IOException {
		List<FitCase> cases = new ArrayList<>();
		Set<String> names = new HashSet<>();
		try (InputStream in = FitReferenceCasesTest.class.getResourceAsStream(RESOURCE)) {
			if(in == null) {
				throw new IllegalStateException("No resource " + RESOURCE);
			}
			BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.US_ASCII));
			String line;
			int lineNumber = 0;
			while ((line = reader.readLine()) != null) {
				lineNumber++;
				if(line.isEmpty() || line.startsWith("#")) {
					continue;
				}
				String[] tokens = line.split(" ");
				if(tokens.length < 5 || !tokens[0].matches("[a-z0-9-]+") || !(tokens[1].equals("fits") || tokens[1].equals("nofit")) || !names.add(tokens[0])) {
					throw new IllegalStateException(RESOURCE + " line " + lineNumber + ": not a case: " + line);
				}
				FitCase fitCase = new FitCase(tokens[0], tokens[1].equals("fits"), size(tokens[2], lineNumber));
				int index = 3;
				while (index < tokens.length && !tokens[index].startsWith("!")) {
					fitCase.boxes.add(size(tokens[index], lineNumber));
					index++;
				}
				while (index < tokens.length) {
					if(!tokens[index].equals("!java") && !tokens[index].equals("!java-fast")) {
						throw new IllegalStateException(RESOURCE + " line " + lineNumber + ": not a mark: " + tokens[index]);
					}
					fitCase.marks.add(tokens[index]);
					index++;
				}
				if(fitCase.boxes.size() < 2 || fitCase.boxes.size() > MOST_BOXES) {
					throw new IllegalStateException(RESOURCE + " line " + lineNumber + ": two to " + MOST_BOXES + " boxes: " + line);
				}
				cases.add(fitCase);
			}
		}
		return cases;
	}

	@Test
	void fileHasCasesOfBothVerdicts() throws IOException {
		List<FitCase> cases = cases();
		int fits = 0;
		int run = 0;
		for (FitCase fitCase : cases) {
			if(fitCase.fits) {
				fits++;
			}
			if(!fitCase.marks.contains("!java")) {
				run++;
			}
		}
		assertTrue(cases.size() >= 40, "cases: " + cases.size());
		assertTrue(fits >= 15 && cases.size() - fits >= 15, "cases which fit: " + fits + " of " + cases.size());
		assertTrue(run >= 40, "cases which run here: " + run);
		for (int boxes = 2; boxes <= MOST_BOXES; boxes++) {
			int runWithBoxes = 0;
			for (FitCase fitCase : cases) {
				if(fitCase.boxes.size() == boxes && !fitCase.marks.contains("!java")) {
					runWithBoxes++;
				}
			}
			assertTrue(runWithBoxes >= 10, "cases of " + boxes + " boxes which run here: " + runWithBoxes);
		}
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("cases")
	void bruteForcePackager(FitCase fitCase) {
		assumeFalse(fitCase.marks.contains("!java"), "marked !java in " + RESOURCE);
		packInEach(BRUTE_FORCE, fitCase, fitCase.fits);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("cases")
	void parallelBruteForcePackager(FitCase fitCase) {
		assumeFalse(fitCase.marks.contains("!java"), "marked !java in " + RESOURCE);
		packInEach(PARALLEL_BRUTE_FORCE, fitCase, fitCase.fits);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("cases")
	void fastBruteForcePackager(FitCase fitCase) {
		assumeFalse(fitCase.marks.contains("!java"), "marked !java in " + RESOURCE);
		packInEach(FAST_BRUTE_FORCE, fitCase, fitCase.fits && !fitCase.marks.contains("!java-fast"));
	}

	private void packInEach(Configuration[] configurations, FitCase fitCase, boolean mustFit) {
		int count = 0;
		for (Configuration configuration : configurations) {
			if(fitCase.boxes.size() > configuration.maxBoxes) {
				continue;
			}
			try (AbstractBruteForcePackager packager = configuration.factory.newPackager()) {
				pack(packager, fitCase, configuration, mustFit);
			}
			count++;
		}
		assertTrue(count > 0, fitCase.name + ": no configuration runs a case of " + fitCase.boxes.size() + " boxes");
	}

	/** Identical boxes are one box item with a count, as a caller would give them; or every box is a box item of its own */
	private static List<BoxItem> boxItems(FitCase fitCase, boolean oneItemPerBox) {
		List<BoxItem> boxItems = new ArrayList<>();
		if(oneItemPerBox) {
			for (int i = 0; i < fitCase.boxes.size(); i++) {
				int[] box = fitCase.boxes.get(i);
				boxItems.add(new BoxItem(Box.newBuilder()
						.withId("box " + i)
						.withRotate3D()
						.withSize(box[0], box[1], box[2])
						.withWeight(0)
						.build(), 1));
			}
			return boxItems;
		}
		Map<String, Integer> counts = new LinkedHashMap<>();
		Map<String, int[]> sizes = new LinkedHashMap<>();
		for (int[] box : fitCase.boxes) {
			String key = box[0] + "x" + box[1] + "x" + box[2];
			counts.merge(key, 1, Integer::sum);
			sizes.put(key, box);
		}
		for (Map.Entry<String, int[]> entry : sizes.entrySet()) {
			int[] box = entry.getValue();
			boxItems.add(new BoxItem(Box.newBuilder()
					.withId(entry.getKey())
					.withRotate3D()
					.withSize(box[0], box[1], box[2])
					.withWeight(0)
					.build(), counts.get(entry.getKey())));
		}
		return boxItems;
	}

	/**
	 * @param mustFit whether the packager must find a packing; if not, and the case fits, a packing it does find is still checked
	 */
	private void pack(AbstractBruteForcePackager packager, FitCase fitCase, Configuration configuration, boolean mustFit) {
		String name = fitCase.name + " (" + configuration.name + ")";
		int[] container = fitCase.container;
		List<ContainerItem> containerItems = ContainerItem
				.newListBuilder()
				.withContainer(Container.newBuilder()
						.withDescription(fitCase.name)
						.withEmptyWeight(1)
						.withSize(container[0], container[1], container[2])
						.withMaxLoadWeight(100)
						.build())
				.build();

		PackagerResult result = packager
				.newResultBuilder()
				.withContainerItems(containerItems)
				.withBoxItems(boxItems(fitCase, configuration.oneItemPerBox))
				.withMaxContainerCount(1)
				.withInterruptDuration(INTERRUPT_DURATION)
				.build();

		assertFalse(result.isTimeout(), name + ": no verdict within " + INTERRUPT_DURATION + " ms");
		if(!fitCase.fits) {
			assertFalse(result.isSuccess(), name + ": the boxes do not fit, but the packager returned a packing");
			return;
		}
		if(mustFit) {
			assertTrue(result.isSuccess(), name + ": the boxes fit, but the packager found no packing");
		}
		if(!result.isSuccess()) {
			return;
		}
		assertEquals(1, result.getContainers().size(), name);
		List<Placement> placements = result.getContainers().get(0).getStack().getPlacements();
		assertEquals(fitCase.boxes.size(), placements.size(), name + ": boxes placed");
		for (int i = 0; i < placements.size(); i++) {
			Placement placement = placements.get(i);
			assertTrue(placement.getAbsoluteX() >= 0 && placement.getAbsoluteY() >= 0 && placement.getAbsoluteZ() >= 0
					&& placement.getAbsoluteEndX() < container[0] && placement.getAbsoluteEndY() < container[1] && placement.getAbsoluteEndZ() < container[2],
					name + ": outside the container: " + placement);
			for (int j = 0; j < i; j++) {
				assertFalse(placement.intersects(placements.get(j)), name + ": overlap: " + placement + " and " + placements.get(j));
			}
		}
		PackagerResultAssert.assertThat(result).isStackedWithinConstraints();
		PackagerResultAssert.assertThat(result).isAcceptedBy(validator.newResultBuilder()
				.withContainerItems(containerItems)
				.withMaxContainerCount(1)
				.withBoxItems(boxItems(fitCase, configuration.oneItemPerBox)));
	}
}
