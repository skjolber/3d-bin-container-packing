package com.github.skjolber.packing.visualizer.packaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxItemGroup;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.packer.plain.PlainPackager;

/**
 * Writes a result with box item groups and support calculation, for the viewer's group and support colour
 * modes (key C).
 */
public class SupportAndGroupsVisualizationTest extends AbstractPackagerTest {

	@Test
	void groupsWithSupport() throws Exception {
		List<BoxItemGroup> groups = new ArrayList<>();
		for (int g = 0; g < 3; g++) {
			List<BoxItem> items = new ArrayList<>();
			items.add(new BoxItem(Box.newBuilder().withId("g" + g + "-large").withSize(4, 3, 2).withRotate3D().withWeight(5).build(), 2));
			items.add(new BoxItem(Box.newBuilder().withId("g" + g + "-small").withSize(2, 2, 1).withRotate3D().withWeight(1).build(), 3));
			groups.add(new BoxItemGroup("group-" + g, items));
		}
		List<ContainerItem> containers = ContainerItem.newListBuilder()
				.withContainer(Container.newBuilder().withDescription("support").withSize(8, 6, 6).withMaxLoadWeight(1000).build(), 2)
				.build();

		try (PlainPackager packager = PlainPackager.newBuilder().withCalculateSupport(true).build()) {
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(containers)
					.withBoxItemGroups(groups)
					.withMaxContainerCount(2)
					.build();
			write(result);
		}
	}

	/**
	 * Four orders (box item groups) in two containers: each order is in one container, and its boxes are loaded
	 * together.
	 */
	@Test
	void groups() throws Exception {
		List<BoxItemGroup> groups = new ArrayList<>();
		for (int g = 1; g <= 4; g++) {
			List<BoxItem> items = new ArrayList<>();
			items.add(new BoxItem(Box.newBuilder().withId("order" + g + "-large").withSize(4, 3, 2).withRotate3D().withWeight(5).build(), 2));
			items.add(new BoxItem(Box.newBuilder().withId("order" + g + "-small").withSize(2, 2, 1).withRotate3D().withWeight(1).build(), 3));
			groups.add(new BoxItemGroup("order " + g, items));
		}
		List<ContainerItem> containers = ContainerItem.newListBuilder()
				.withContainer(Container.newBuilder().withId("container").withSize(8, 6, 3).withMaxLoadWeight(1000).build(), 3)
				.build();

		try (PlainPackager packager = PlainPackager.newBuilder().build()) {
			PackagerResult result = packager.newResultBuilder()
					.withContainerItems(containers)
					.withBoxItemGroups(groups)
					.withMaxContainerCount(3)
					.build();
			assertThat(result.isSuccess()).isTrue();
			write(result);
		}
	}

	/**
	 * The same boxes without and with full support (key R): without it, some boxes hang over the edge of the boxes
	 * below them; with it, every box rests completely on the floor or on other boxes.
	 */
	@Test
	void support() throws Exception {
		// a seed where the plain packager leaves two boxes half unsupported
		Random random = new Random(56);
		List<BoxItem> items = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			items.add(new BoxItem(Box.newBuilder().withId("box-" + i).withSize(2 + random.nextInt(6), 2 + random.nextInt(6), 1 + random.nextInt(3)).withRotate3D().withWeight(1).build(), 2));
		}
		List<ContainerItem> containers = ContainerItem.newListBuilder()
				.withContainer(Container.newBuilder().withId("container").withSize(10, 10, 10).withMaxLoadWeight(1000).build(), 1)
				.build();

		Map<String, PackagerResult> results = new LinkedHashMap<>();
		try (PlainPackager packager = PlainPackager.newBuilder().build()) {
			results.put("without full support", packager.newResultBuilder().withContainerItems(containers).withBoxItems(items).withMaxContainerCount(1).build());
		}
		try (PlainPackager packager = PlainPackager.newBuilder().withRequireFullSupport(true).build()) {
			results.put("full support", packager.newResultBuilder().withContainerItems(containers).withBoxItems(items).withMaxContainerCount(1).build());
		}
		assertThat(results.values()).allMatch(PackagerResult::isSuccess);
		write(results, null);
	}
}
