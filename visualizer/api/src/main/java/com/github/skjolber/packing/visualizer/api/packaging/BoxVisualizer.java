package com.github.skjolber.packing.visualizer.api.packaging;

import java.util.List;

public class BoxVisualizer extends StackableVisualizer {

	private String type = "box";

	/** Per-result identity key; equal values represent the same box-item type. */
	protected Integer boxItemKey;
	/** Id of the box item group, or null if none */
	protected String groupId;
	protected long weight;

	public String getGroupId() {
		return groupId;
	}

	public void setGroupId(String groupId) {
		this.groupId = groupId;
	}

	/** Container priority, or null if none (0) */
	protected Integer containerPriority;
	/** Extraction order, or null if none (0) */
	protected Integer extractionOrder;

	protected Long maxLoadWeight;
	protected Double maxLoadPressure;
	protected Integer maxLoadBoxCount;
	protected Boolean maxLoadIdenticalOnly;

	/**
	 * The sides of the box (as its size was given: BOTTOM, TOP, FRONT, REAR, LEFT, RIGHT) which may face down the way it is placed,
	 * or null if unknown. Several sides when they cannot be told apart by the size, or when the box may be turned upside down.
	 * A quarter turn about the vertical is not told: it shows in the size as placed.
	 */
	protected List<String> sidesDown;

	public List<String> getSidesDown() {
		return sidesDown;
	}

	public void setSidesDown(List<String> sidesDown) {
		this.sidesDown = sidesDown;
	}

	/** Address of a picture of the product (for example from a web shop), or null if none */
	protected String image;
	/** Who makes or sells the product (for example the vendor of a web shop), or null if none */
	protected String vendor;

	public String getImage() {
		return image;
	}

	public void setImage(String image) {
		this.image = image;
	}

	public String getVendor() {
		return vendor;
	}

	public void setVendor(String vendor) {
		this.vendor = vendor;
	}

	public String getType() {
		return type;
	}

	public void setType(String type) {
		this.type = type;
	}

	public Integer getContainerPriority() {
		return containerPriority;
	}

	public void setContainerPriority(Integer containerPriority) {
		this.containerPriority = containerPriority;
	}

	public Integer getExtractionOrder() {
		return extractionOrder;
	}

	public void setExtractionOrder(Integer extractionOrder) {
		this.extractionOrder = extractionOrder;
	}

	public Integer getBoxItemKey() {
		return boxItemKey;
	}

	public void setBoxItemKey(Integer boxItemKey) {
		this.boxItemKey = boxItemKey;
	}

	public long getWeight() {
		return weight;
	}

	public void setWeight(long weight) {
		this.weight = weight;
	}

	public Long getMaxLoadWeight() {
		return maxLoadWeight;
	}

	public void setMaxLoadWeight(Long maxLoadWeight) {
		this.maxLoadWeight = maxLoadWeight;
	}

	public Double getMaxLoadPressure() {
		return maxLoadPressure;
	}

	public void setMaxLoadPressure(Double maxLoadPressure) {
		this.maxLoadPressure = maxLoadPressure;
	}

	public Integer getMaxLoadBoxCount() {
		return maxLoadBoxCount;
	}

	public void setMaxLoadBoxCount(Integer maxLoadBoxCount) {
		this.maxLoadBoxCount = maxLoadBoxCount;
	}

	public Boolean getMaxLoadIdenticalOnly() {
		return maxLoadIdenticalOnly;
	}

	public void setMaxLoadIdenticalOnly(Boolean maxLoadIdenticalOnly) {
		this.maxLoadIdenticalOnly = maxLoadIdenticalOnly;
	}
	
	
}
