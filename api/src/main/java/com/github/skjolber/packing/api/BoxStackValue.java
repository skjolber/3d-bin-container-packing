package com.github.skjolber.packing.api;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class BoxStackValue {
	
	public static Builder newBuilder() {
		return new Builder();
	}
	
	public static ListBuilder newListBuilder() {
		return new ListBuilder();
	}
	
	public static class ListBuilder {

		protected List<BoxStackValue> stackValues = new ArrayList<>();
		
		public ListBuilder withRotation(List<BoxStackValue> stackValues) {
			this.stackValues = stackValues;
			return this;
		}

		public ListBuilder withRotation(BoxStackValue stackValue) {
			this.stackValues.add(stackValue);
			return this;
		}
		
		public ListBuilder withRotation(Consumer<BoxStackValue.AbstractBuilder> stackValue) {
			Builder builder = new Builder();
			stackValue.accept(builder);
			this.stackValues.add(builder.build());
			return this;
		}

		public ListBuilder withRotation2D(Consumer<BoxStackValue.AbstractBuilder> stackValue) {
			Builder builder = new Builder();
			stackValue.accept(builder);
			this.stackValues.add(builder.build());
			builder.withDimensions(builder.dy, builder.dx, builder.dz);
			this.stackValues.add(builder.build());
			return this;
		}
		
		public List<BoxStackValue> build() {
			return stackValues;
		}
	}

	public abstract static class AbstractBuilder<T extends AbstractBuilder<T>> {

		protected int dx = -1;
		protected int dy = -1;
		protected int dz = -1;

		protected List<Surface> surfaces;
		protected int index = 0;

		protected long maxLoadWeight   = -1;
		protected double maxLoadPressure = -1.0;
		protected int maxLoadBoxCount = -1;
		protected boolean maxLoadIdenticalOnly = false;

		protected int centerOfGravityX = -1;
		protected int centerOfGravityY = -1;
		protected int centerOfGravityZ = -1;

		public T withCenterOfGravity(int x, int y, int z) {
			this.centerOfGravityX = x;
			this.centerOfGravityY = y;
			this.centerOfGravityZ = z;
			return (T) this;
		}
		
		public T withDimensions(int dx, int dy, int dz) {
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;
			return (T) this;
		}

		public T withSurfaces(List<Surface> surfaces) {
			this.surfaces = surfaces;
			return (T) this;
		}

		public T withIndex(int index) {
			this.index = index;
			return (T) this;
		}

		/**
		 * Sets the max weight allowed on top: the total weight resting on this stack value, through all levels above.
		 * If {@link #withMaxLoadPressure} is also set, both limits are checked.
		 *
		 * @throws IllegalArgumentException if the weight is negative, other than -1 (no limit)
		 */
		public T withMaxLoadWeight(long weight) {
			checkMaxLoadWeight(weight);
			this.maxLoadWeight = weight;
			return (T) this;
		}

		/**
		 * Sets the max load as a pressure value (weight / area), matching the
		 * convention used by {@link Box#getMinimumPressure()} / {@link Box#getMaximumPressure()}.
		 * The pressure is checked at each contact with a box resting on top: the weight passed down through
		 * the contact (by the box above, with its share of the load on it) divided by the area of the contact.
		 * If {@link #withMaxLoadWeight} is also set, both limits are checked.
		 *
		 * @throws IllegalArgumentException if the pressure is negative, other than -1 (no limit), or not a number
		 */
		public T withMaxLoadPressure(double pressure) {
			checkMaxLoadPressure(pressure);
			this.maxLoadPressure = pressure;
			return (T) this;
		}

		/**
		 * Sets max levels of boxes allowed on top (the longest carried chain, not the total count). -1 means no limit.
		 *
		 * @throws IllegalArgumentException if the count is negative, other than -1 (no limit)
		 */
		public T withMaxLoadBoxCount(int count) {
			checkMaxLoadBoxCount(count);
			this.maxLoadBoxCount = count;
			this.maxLoadIdenticalOnly = false;
			return (T) this;
		}

		/**
		 * Sets max levels of boxes allowed on top (the longest carried chain, not the total count),
		 * and restricts them to be of the same type.
		 * -1 means no limit on the levels, but still restricted to identical boxes.
		 *
		 * @throws IllegalArgumentException if the count is negative, other than -1 (no limit)
		 */
		public T withMaxLoadIdenticalBoxCount(int count) {
			checkMaxLoadBoxCount(count);
			this.maxLoadBoxCount = count;
			this.maxLoadIdenticalOnly = true;
			return (T) this;
		}

		/**
		 * Sets whether only identical boxes can be stacked on top.
		 * 
		 * @param identicalOnly true if only identical boxes
		 * @return this
		 */
		public T withMaxLoadIdenticalOnly(boolean identicalOnly) {
			this.maxLoadIdenticalOnly = identicalOnly;
			return (T) this;
		}

	}

	public static class Builder extends AbstractBuilder<Builder> {

		public BoxStackValue build() {
			return new BoxStackValue(dx, dy, dz, surfaces, index, maxLoadWeight, maxLoadPressure, maxLoadBoxCount, maxLoadIdenticalOnly, centerOfGravityX, centerOfGravityY, centerOfGravityZ);
		}
	}

	// -------------------------------------------------------------------------

	protected final int dx; // width
	protected final int dy; // depth
	protected final int dz; // height

	protected int centerOfGravityX;
	protected int centerOfGravityY;
	protected int centerOfGravityZ;
	
	protected final long area;

	protected final List<Surface> surfaces;
	protected long volume;

	protected final int index;
	protected Box box;

	protected final long maxLoadWeight;
	protected final double maxLoadPressure;
	protected final int maxLoadBoxCount;
	
	// TODO better name?
	protected final boolean loadIdenticalBoxOnly;

	public BoxStackValue(int dx, int dy, int dz, List<Surface> surfaces, int index) {
		this(dx, dy, dz, surfaces, index, -1, -1.0, -1, false, dx / 2, dy / 2, dz / 2);
	}

	public BoxStackValue(int dx, int dy, int dz, List<Surface> surfaces, int index,
			long maxLoadWeight, double maxLoadPressure, int maxLoadBoxCount, boolean maxLoadIdenticalOnly, int centerOfGravityX, int centerOfGravityY, int centerOfGravityZ) {
		this.dx = dx;
		this.dy = dy;
		this.dz = dz;
		this.surfaces = surfaces;

		this.area = (long) dx * (long) dy;
		this.volume = area * (long) dz;

		this.index = index;
		this.maxLoadWeight = maxLoadWeight;
		this.maxLoadPressure = maxLoadPressure;
		this.maxLoadBoxCount = maxLoadBoxCount;
		this.loadIdenticalBoxOnly = maxLoadIdenticalOnly;
		
		this.centerOfGravityX = centerOfGravityX;
		this.centerOfGravityY = centerOfGravityY;
		this.centerOfGravityZ = centerOfGravityZ;
	}

	protected BoxStackValue(BoxStackValue other) {
		this.dx = other.dx;
		this.dy = other.dy;
		this.dz = other.dz;
		this.surfaces = other.surfaces;

		this.area = other.area;
		this.volume = other.volume;
		this.index = other.index;

		// a copy belongs to no box until a box is built with it
		this.maxLoadWeight = other.maxLoadWeight;
		this.maxLoadPressure = other.maxLoadPressure;
		this.maxLoadBoxCount = other.maxLoadBoxCount;
		this.loadIdenticalBoxOnly = other.loadIdenticalBoxOnly;
		
		this.centerOfGravityX = other.centerOfGravityX;
		this.centerOfGravityY = other.centerOfGravityY;
		this.centerOfGravityZ = other.centerOfGravityZ;
	}

	public int getDx() {
		return dx;
	}

	public int getDy() {
		return dy;
	}

	public int getDz() {
		return dz;
	}

	/**
	 * Check whether this object fits within a dimension (without rotation).
	 *
	 * @param dimension the dimensions to fit within
	 * @return true if this can fit within the argument space
	 */

	public boolean fitsInside3D(Container dimension) {
		return fitsInside3D(dimension.getLoadDx(), dimension.getLoadDy(), dimension.getLoadDz());
	}

	public boolean fitsInside3D(int dx, int dy, int dz) {
		return dx >= this.dx && dy >= this.dy && dz >= this.dz;
	}

	public boolean fitsInside2D(int dx, int dy) {
		return dx >= this.dx && dy >= this.dy;
	}

	public long getArea() {
		return area;
	}

	public long getVolume() {
		return volume;
	}

	/**
	 * Maximum weight that may rest on top of this stack value (i.e. this specific orientation).
	 * -1 means no limit.
	 *
	 * @return max load weight in the same unit as {@link Box#getWeight()}, or -1 if unconstrained
	 */
	public long getMaxLoadWeight() {
		return maxLoadWeight;
	}

	/**
	 * Maximum load pressure on top of this stack value (weight / area),
	 * matching the convention used by {@link Box#getMinimumPressure()}.
	 * -1 means no limit.
	 *
	 * @return max load pressure, or -1 if unconstrained
	 */
	public double getMaxLoadPressure() {
		return maxLoadPressure;
	}

	/**
	 * Maximum number of vertical levels of boxes that may rest on top of this stack value.
	 * 
	 * @return max box count, or -1 if unconstrained
	 */
	public int getMaxLoadBoxCount() {
		return maxLoadBoxCount;
	}

	/**
	 * Whether only boxes of the same type as this one may be stacked on top.
	 * If true, any attempt to stack a different box type will violate the constraint.
	 * If false, any box type can be stacked, up to the {@link #getMaxLoadBoxCount()} limit.
	 * 
	 * @return true if identical only
	 */
	public boolean isLoadIdenticalBoxOnly() {
		return loadIdenticalBoxOnly;
	}

	public List<Surface> getSurfaces() {
		return surfaces;
	}

	@Override
	public String toString() {
		return "BoxStackValue[" + surfaces + " " + dx + "x" + dy + "x" + dz + "]";
	}

	/**
	 * @return a copy which belongs to no box, for building another box with
	 */
	public BoxStackValue copy() {
		return new BoxStackValue(this);
	}

	/**
	 * Set by the box's constructor: a stack value belongs to one box, and is not modified after.
	 */
	void setBox(Box box) {
		this.box = box;
	}

	public Box getBox() {
		return box;
	}

	public int getIndex() {
		return index;
	}

	/**
	 * A load limit is zero or more, or -1 for no limit.
	 *
	 * @param weight max load weight
	 * @throws IllegalArgumentException if the weight is negative, other than -1
	 */
	static void checkMaxLoadWeight(long weight) {
		if(weight < -1L) {
			throw new IllegalArgumentException("Expected a max load weight of zero or more, or -1 for no limit, got " + weight);
		}
	}

	/**
	 * @param pressure max load pressure
	 * @throws IllegalArgumentException if the pressure is negative, other than -1, or not a number
	 */
	static void checkMaxLoadPressure(double pressure) {
		if(!(pressure >= 0.0 || pressure == -1.0)) {
			throw new IllegalArgumentException("Expected a max load pressure of zero or more, or -1 for no limit, got " + pressure);
		}
	}

	/**
	 * @param count max load box count
	 * @throws IllegalArgumentException if the count is negative, other than -1
	 */
	static void checkMaxLoadBoxCount(int count) {
		if(count < -1) {
			throw new IllegalArgumentException("Expected a max load box count of zero or more, or -1 for no limit, got " + count);
		}
	}

	/**
	 * Check the load limits of a stack value made with the constructor, which does not check them.
	 *
	 * @throws IllegalArgumentException if a limit is negative, other than -1 (no limit), or a pressure is not a number
	 */
	void checkLoadLimits() {
		checkMaxLoadWeight(maxLoadWeight);
		checkMaxLoadPressure(maxLoadPressure);
		checkMaxLoadBoxCount(maxLoadBoxCount);
	}

	public boolean isMaxLoadWeight() {
		return maxLoadWeight != -1L;
	}
	
	public boolean isMaxLoadPressure() {
		return maxLoadPressure != -1.0;
	}
	
	public boolean isMaxLoadBoxCount() {
		return maxLoadBoxCount != -1;
	}
	
	public double getPressure() {
		return Box.calculatePressure(area, box.getWeight());
	}
	
	public int getCenterOfGravityX() {
		return centerOfGravityX;
	}
	
	public int getCenterOfGravityY() {
		return centerOfGravityY;
	}
	
	public int getCenterOfGravityZ() {
		return centerOfGravityZ;
	}
	
}
