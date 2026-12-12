package com.github.skjolber.packing.packer;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxItemGroup;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.validator.ValidatorResultReason;
import com.github.skjolber.packing.api.validator.placement.LoadValidator;
import com.github.skjolber.packing.packer.bruteforce.BruteForcePackager;
import com.github.skjolber.packing.packer.bruteforce.FastBruteForcePackager;
import com.github.skjolber.packing.packer.bruteforce.ParallelBruteForcePackager;
import com.github.skjolber.packing.packer.laff.FastLargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.laff.LargestAreaFitFirstPackager;
import com.github.skjolber.packing.packer.plain.PlainPackager;
import com.github.skjolber.packing.validator.load.DefaultLoadValidatorBuilder;

/**
 * Packing results with load limits must satisfy the load validators: the controls which
 * decide placements and the validators must agree on weight, pressure, box count and
 * identical-box limits.
 */
public class LoadLimitResultsValidTest {

	private static final int SEEDS = 40;

	@Test
	public void plainPackager() {
		try (PlainPackager packager = PlainPackager.newBuilder().build()) {
			check(packager);
		}
	}

	@Test
	public void largestAreaFitFirstPackager() {
		try (LargestAreaFitFirstPackager packager = LargestAreaFitFirstPackager.newBuilder().build()) {
			check(packager);
		}
	}

	@Test
	public void fastLargestAreaFitFirstPackager() {
		try (FastLargestAreaFitFirstPackager packager = FastLargestAreaFitFirstPackager.newBuilder().build()) {
			check(packager);
		}
	}

	/**
	 * Brute force reuses its placements between searches, and results link their loads when building their stack: a
	 * search must not keep those links (which made it fail, or check loads against stale weights).
	 */
	@Test
	public void bruteForcePackagers() {
		List<Supplier<AbstractPackager<?>>> packagers = List.of(
				() -> BruteForcePackager.newBuilder().build(),
				() -> FastBruteForcePackager.newBuilder().build(),
				() -> ParallelBruteForcePackager.newBuilder().withThreads(2).withParallelizationCount(2).build());
		for(Supplier<AbstractPackager<?>> supplier : packagers) {
			try (AbstractPackager<?> packager = supplier.get()) {
				List<String> failures = new ArrayList<>();
				for(long seed = 0; seed < SEEDS; seed++) {
					// few boxes: brute force is exponential
					Random random = new Random(seed);
					List<BoxItem> items = new ArrayList<>();
					for(int i = 0; i < 5; i++) {
						Box box = Box.newBuilder().withId("b" + i).withSize(1 + random.nextInt(3), 1 + random.nextInt(3), 1 + random.nextInt(2)).withRotate2D()
								.withWeight(1 + random.nextInt(3)).withMaxLoadWeight(1 + random.nextInt(4)).build();
						items.add(new BoxItem(box, 1));
					}
					Container container = Container.newBuilder().withId("c").withSize(4, 3, 3).withMaxLoadWeight(100).build();
					PackagerResult result = packager.newResultBuilder()
							.withContainerItems(List.of(new ContainerItem(container, 6)))
							.withBoxItems(items)
							.withMaxContainerCount(6)
							.withInterruptDuration(10_000)
							.build();
					if(!result.isSuccess()) {
						failures.add("seed " + seed + ": not packed");
					}
					for(int c = 0; c < result.size(); c++) {
						List<ValidatorResultReason> reasons = new ArrayList<>();
						LoadValidator validator = new DefaultLoadValidatorBuilder()
								.withPlacements(result.get(c).getStack().getPlacements())
								.withContainer(result.get(c))
								.build();
						if(!validator.isValid(result.get(c).getStack().getPlacements(), reasons)) {
							failures.add("seed " + seed + " container " + c + ": " + reasons);
						}
					}
				}
				assertThat(failures).as(packager.getClass().getSimpleName()).isEmpty();
			}
		}
	}

	/**
	 * Box items of one box are identical: the packagers stack two box items (and two box item groups) of one identical-only
	 * box, and the validators accept it.
	 */
	@Test
	public void identicalOnlyBoxInTwoBoxItems() {
		Box box = Box.newBuilder().withId("A").withSize(10, 10, 1).withWeight(1).withMaxLoadIdenticalBoxCount(-1).build();
		Container container = Container.newBuilder().withId("c").withSize(10, 10, 2).withMaxLoadWeight(100).build();
		List<ContainerItem> containers = List.of(new ContainerItem(container, 1));
		try (PlainPackager packager = PlainPackager.newBuilder().build()) {
			PackagerResult items = packager.newResultBuilder()
					.withContainerItems(containers)
					.withBoxItems(List.of(new BoxItem(box, 1), new BoxItem(box, 1)))
					.withMaxContainerCount(1)
					.build();
			assertValid(items, 2);

			PackagerResult groups = packager.newResultBuilder()
					.withContainerItems(containers)
					.withBoxItemGroups(new BoxItemGroup("order-1", List.of(new BoxItem(box, 1))), new BoxItemGroup("order-2", List.of(new BoxItem(box, 1))))
					.withMaxContainerCount(1)
					.build();
			assertValid(groups, 2);
		}
	}

	private static void assertValid(PackagerResult result, int boxes) {
		assertThat(result.isSuccess()).isTrue();
		Container container = result.get(0);
		assertThat(container.getStack().size()).isEqualTo(boxes);
		List<ValidatorResultReason> reasons = new ArrayList<>();
		LoadValidator validator = new DefaultLoadValidatorBuilder()
				.withPlacements(container.getStack().getPlacements())
				.withContainer(container)
				.build();
		assertThat(validator.isValid(container.getStack().getPlacements(), reasons)).as(reasons.toString()).isTrue();
	}

	/**
	 * Identical-only boxes in several box items each (with the same limit in every rotation): the validators compare boxes,
	 * as the packagers do.
	 */
	@Test
	public void identicalOnlyBoxesInSeveralBoxItems() {
		checkIdentical(false, true);
	}

	/**
	 * Boxes which are identical-only in some rotations and not in others: no box of another type touches the top of a box
	 * in an identical-only rotation, while boxes higher up, on a box of its own box in another rotation, may be of any type.
	 */
	@Test
	public void identicalOnlyInSomeRotations() {
		checkIdentical(true, false);
	}

	private static void checkIdentical(boolean mixedRotations, boolean sharedBoxes) {
		List<String> failures = new ArrayList<>();
		int validated = 0;
		List<Supplier<AbstractPackager<?>>> packagers = List.of(
				() -> PlainPackager.newBuilder().build(),
				() -> LargestAreaFitFirstPackager.newBuilder().build(),
				() -> FastLargestAreaFitFirstPackager.newBuilder().build());
		// boxes in a rotation without the limit on one with it are rare: more instances
		int seeds = mixedRotations ? 4 * SEEDS : SEEDS;
		for(Supplier<AbstractPackager<?>> supplier : packagers) {
			try (AbstractPackager<?> packager = supplier.get()) {
				for(long seed = 0; seed < seeds; seed++) {
					Random random = new Random(seed);
					List<BoxItem> items = createIdenticalItems(random, 20, 9, mixedRotations ? 4 : 2, mixedRotations, sharedBoxes);
					List<ContainerItem> containers = PackagerGoldenMasterTest.createContainers(random);
					validated += validate(packager, items, containers, 4, "seed " + seed, failures);
				}
			}
		}
		// few boxes: brute force is exponential
		List<Supplier<AbstractPackager<?>>> bruteForcePackagers = List.of(
				() -> BruteForcePackager.newBuilder().build(),
				() -> FastBruteForcePackager.newBuilder().build(),
				() -> ParallelBruteForcePackager.newBuilder().withThreads(2).withParallelizationCount(2).build());
		for(Supplier<AbstractPackager<?>> supplier : bruteForcePackagers) {
			try (AbstractPackager<?> packager = supplier.get()) {
				for(long seed = 0; seed < SEEDS; seed++) {
					Random random = new Random(seed);
					List<BoxItem> items = createIdenticalItems(random, 3, 2, 1, mixedRotations, sharedBoxes);
					Container container = Container.newBuilder().withId("c").withSize(3, 3, 3).withMaxLoadWeight(100).build();
					validated += validate(packager, items, List.of(new ContainerItem(container, 6)), 6, "seed " + seed, failures);
				}
			}
		}
		assertThat(validated).isGreaterThan(SEEDS);
		assertThat(failures).isEmpty();
	}

	private static int validate(AbstractPackager<?> packager, List<BoxItem> items, List<ContainerItem> containers, int maxContainers, String name, List<String> failures) {
		PackagerResult result = packager.newResultBuilder()
				.withContainerItems(containers)
				.withBoxItems(items)
				.withMaxContainerCount(maxContainers)
				.withInterruptDuration(10_000)
				.build();
		int validated = 0;
		for(int c = 0; c < result.size(); c++) {
			Container container = result.get(c);
			LoadValidator validator = new DefaultLoadValidatorBuilder()
					.withPlacements(container.getStack().getPlacements())
					.withContainer(container)
					.build();
			if(validator == null) {
				continue;
			}
			validated++;
			List<ValidatorResultReason> reasons = new ArrayList<>();
			if(!validator.isValid(container.getStack().getPlacements(), reasons)) {
				failures.add(packager.getClass().getSimpleName() + " " + name + " container " + c + ": " + reasons);
			}
		}
		return validated;
	}

	/**
	 * Random boxes with up to three rotations, some identical-only.
	 *
	 * @param maxCount the most boxes of a box item
	 * @param mixedRotations whether the rotations of a box differ in the identical-only limit, or all have the same
	 * @param sharedBoxes whether some boxes are in two box items
	 */
	static List<BoxItem> createIdenticalItems(Random random, int maxBoxes, int maxSize, int maxCount, boolean mixedRotations, boolean sharedBoxes) {
		int boxCount = 2 + random.nextInt(maxBoxes - 1);
		List<BoxItem> items = new ArrayList<>();
		for(int i = 0; i < boxCount; i++) {
			int dx = 1 + random.nextInt(maxSize);
			int dy = 1 + random.nextInt(maxSize);
			int dz = 1 + random.nextInt(maxSize);
			boolean[] identical = new boolean[3];
			identical[0] = random.nextBoolean();
			for(int k = 1; k < identical.length; k++) {
				identical[k] = mixedRotations ? random.nextBoolean() : identical[0];
			}
			if(mixedRotations && identical[0] == identical[1] && identical[1] == identical[2]) {
				// some rotations with the limit, some without
				int k = random.nextInt(3);
				identical[k] = !identical[k];
			}
			boolean flat = identical[0];
			boolean rotated = identical[1];
			boolean standing = identical[2];
			Box box = new Box.LoadBoxBuilder()
					.withId("box-" + i)
					.withWeight(1 + random.nextInt(5))
					.withRotation(r -> r.withDimensions(dx, dy, dz).withMaxLoadIdenticalOnly(flat))
					.withRotation(r -> r.withDimensions(dy, dx, dz).withMaxLoadIdenticalOnly(rotated))
					.withRotation(r -> r.withDimensions(dx, dz, dy).withMaxLoadIdenticalOnly(standing))
					.build();
			items.add(new BoxItem(box, 1 + random.nextInt(maxCount)));
			if(sharedBoxes && random.nextBoolean()) {
				items.add(new BoxItem(box, 1 + random.nextInt(maxCount)));
			}
		}
		return items;
	}

	private static void check(AbstractPackager<?> packager) {
		List<String> failures = new ArrayList<>();
		int validated = 0;
		for(int load : new int[] { PackagerGoldenMasterTest.LOAD_WEIGHT, PackagerGoldenMasterTest.LOAD_WEIGHT_PRESSURE_COUNT, PackagerGoldenMasterTest.LOAD_IDENTICAL }) {
			for(long seed = 0; seed < SEEDS; seed++) {
				Random random = new Random(seed);
				List<BoxItem> items = PackagerGoldenMasterTest.createItems(random, new Random(seed * 31 + 7), 40, 2, load);
				List<ContainerItem> containers = PackagerGoldenMasterTest.createContainers(random);

				PackagerResult result = packager.newResultBuilder()
						.withContainerItems(containers)
						.withBoxItems(items)
						.withMaxContainerCount(4)
						.build();

				for(int c = 0; c < result.size(); c++) {
					Container container = result.get(c);
					LoadValidator validator = new DefaultLoadValidatorBuilder()
							.withPlacements(container.getStack().getPlacements())
							.withContainer(container)
							.build();
					if(validator == null) {
						continue;
					}
					validated++;
					List<ValidatorResultReason> reasons = new ArrayList<>();
					if(!validator.isValid(container.getStack().getPlacements(), reasons)) {
						failures.add("load " + load + " seed " + seed + " container " + c + ": " + reasons);
					}
				}
			}
		}
		assertThat(validated).isGreaterThan(SEEDS);
		assertThat(failures).isEmpty();
	}
}
