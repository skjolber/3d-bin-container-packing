package com.github.skjolber.packing.visualizer.packaging;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.Container;
import com.github.skjolber.packing.api.ContainerItem;
import com.github.skjolber.packing.api.PackagerResult;
import com.github.skjolber.packing.api.validator.ValidatorResultBuilder;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.packer.AbstractPackager;
import com.github.skjolber.packing.packer.bruteforce.DefaultThreadFactory;
import com.github.skjolber.packing.test.bouwkamp.BouwkampCode;
import com.github.skjolber.packing.test.bouwkamp.BouwkampCodeLine;
import com.github.skjolber.packing.test.bouwkamp.BouwkampCodes;

public class AbstractPackagerTest {

	/** The file shown by the viewer */
	protected static final File OUTPUT = new File("../viewer/public/assets/containers.json");

	/** The file the scenario writes: the viewer's, unless exported elsewhere (see {@link ShowcaseScenarios}) */
	protected File output = OUTPUT;

	protected ExecutorService executorService = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors(), new DefaultThreadFactory());

	public void setOutput(File output) {
		this.output = output;
	}

	protected void write(PackagerResult result) throws Exception {
		write(result, true);
	}

	/**
	 * Write several results of the same order, to compare them in the viewer.
	 *
	 * @param validation validator result builder with the packager input, or null
	 */
	protected void write(Map<String, PackagerResult> results, ValidatorResultBuilder validation) throws Exception {
		new DefaultPackagingResultVisualizerFactory(true).visualize(results, validation, output);
	}

	protected void write(PackagerResult result, boolean calculatePoints) throws Exception {
		new DefaultPackagingResultVisualizerFactory(calculatePoints).visualize(result, output);
	}

	protected void write(Container container) throws Exception {
		write(container, true);
	}

	protected void write(Container container, boolean calculatePoints) throws Exception {
		write(Arrays.asList(container), calculatePoints);
	}

	protected void write(List<Container> packList) throws Exception {
		write(packList, true);
	}

	protected void write(List<Container> packList, boolean calculatePoints) throws Exception {
		DefaultPackagingResultVisualizerFactory p = new DefaultPackagingResultVisualizerFactory(calculatePoints);

		p.visualize(packList, output);
	}

	protected <T> void pack(List<BouwkampCodes> codes, AbstractPackager packager) throws Exception {
		for (BouwkampCodes bouwkampCodes : codes) {
			for (BouwkampCode bouwkampCode : bouwkampCodes.getCodes()) {
				
				/*
				if(!bouwkampCode.getName().equals("65x47A")) {
					continue;
				}
				*/
				System.out.println("Package " + bouwkampCode.getName() + " order " + bouwkampCode.getOrder());
				long timestamp = System.currentTimeMillis();
				pack(bouwkampCode, packager);
				System.out.println("Packaged " + bouwkampCode.getName() + " order " + bouwkampCode.getOrder() + " in " + (System.currentTimeMillis() - timestamp));

				Thread.sleep(5000);
			}
		}
	}

	protected void pack(BouwkampCode bouwkampCode, AbstractPackager packager) throws Exception {
		List<ContainerItem> containers = ContainerItem
				.newListBuilder()
				.withContainer(Container.newBuilder().withDescription("1").withEmptyWeight(1).withSize(bouwkampCode.getWidth(), bouwkampCode.getDepth(), 1)
						.withMaxLoadWeight(bouwkampCode.getWidth() * bouwkampCode.getDepth()).build(), 1)
				.build();

		List<Integer> squares = new ArrayList<>();
		for (BouwkampCodeLine bouwkampCodeLine : bouwkampCode.getLines()) {
			squares.addAll(bouwkampCodeLine.getSquares());
		}

		// map similar items to the same stack item - this actually helps a lot
		Map<Integer, Integer> frequencyMap = new TreeMap<>();
		squares.forEach(word -> frequencyMap.merge(word, 1, (v, newV) -> v + newV));

		List<BoxItem> products = new ArrayList<>();
		for (Entry<Integer, Integer> entry : frequencyMap.entrySet()) {
			int square = entry.getKey();
			int count = entry.getValue();
			products.add(new BoxItem(Box.newBuilder().withDescription(Integer.toString(square)).withSize(square, square, 1).withRotate3D().withWeight(1).build(), count));
		}

		// shuffle
		//Collections.shuffle(products);

		PackagerResult result = packager.newResultBuilder().withContainerItems(containers).withBoxItems(products).withMaxContainerCount(1).build();

		Container fits = result.get(0);
		assertNotNull(bouwkampCode.getName(), fits);
		assertEquals(bouwkampCode.getName(), fits.getStack().size(), squares.size());

		for (Placement stackPlacement : fits.getStack().getPlacements()) {
			BoxStackValue stackValue = stackPlacement.getStackValue();
			System.out.println(stackPlacement.getAbsoluteX() + "x" + stackPlacement.getAbsoluteY() + "x" + stackPlacement.getAbsoluteZ() + " " + stackValue.getDx() + "x" + stackValue.getDy() + "x"
					+ stackValue.getDz());
		}

		write(fits);
	}
}
