package com.github.skjolber.packing.api;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public class Box {

	public static Builder newBuilder() {
		return new Builder();
	}
	
	protected static abstract class AbstractBoxBuilder<T extends AbstractBoxBuilder<T>> {

		protected Integer weight;

		protected String id;
		protected String description;

		protected Map<String, Object> properties;
		
		public T withWeight(int weight) {
			this.weight = weight;
			return (T)this;
		}

		public T withId(String id) {
			this.id = id;
			return (T)this;
		}
		
		public T withDescription(String description) {
			this.description = description;
			return (T)this;
		}

		public T withProperty(String id, Object object) {
			if (properties == null) {
				properties = new HashMap<>();
			}
			properties.put(id, object);
			return (T) this;
		}

		public T withProperties(Map<String, Object> properties) {
			if (this.properties == null) {
				this.properties = new HashMap<>();
			}
			this.properties.putAll(properties);
			return (T) this;
		}
		
		public abstract Box build();

	}
	
	private static class StackValueBoxBuilder extends BoxStackValue.AbstractBuilder {
		
		private BoxStackValue build() {
			return new BoxStackValue(dx, dy, dz, surfaces, index,
					maxLoadWeight, maxLoadPressure, maxLoadBoxCount, maxLoadIdenticalOnly, centerOfGravityX, centerOfGravityY, centerOfGravityZ);
		}
	}

	public static class LoadBoxBuilder extends AbstractBoxBuilder<LoadBoxBuilder> {
		
		protected List<BoxStackValue> stackValues;
		
		public LoadBoxBuilder() {
			this(new ArrayList<>());
		}
		
		public LoadBoxBuilder(List<BoxStackValue> stackValues) {
			this.stackValues = stackValues;
		}
		
		public LoadBoxBuilder withRotations(List<BoxStackValue> stackValues) {
			this.stackValues = stackValues;
			return this;
		}

		public LoadBoxBuilder withRotation(BoxStackValue stackValue) {
			this.stackValues.add(stackValue);
			return this;
		}
		
		public LoadBoxBuilder withRotation(Consumer<BoxStackValue.AbstractBuilder> stackValue) {
			StackValueBoxBuilder builder = new StackValueBoxBuilder();
			stackValue.accept(builder);
			this.stackValues.add(builder.build());
			return this;
		}

		public LoadBoxBuilder withRotation2D(Consumer<BoxStackValue.AbstractBuilder> stackValue) {
			StackValueBoxBuilder builder = new StackValueBoxBuilder();
			stackValue.accept(builder);
			this.stackValues.add(builder.build());
			builder.withDimensions(builder.dy, builder.dx, builder.dz);
			this.stackValues.add(builder.build());
			return this;
		}

		@Override
		public Box build() {
			if (weight == null) {
				throw new IllegalStateException("No weight");
			}

			if (properties == null) {
				properties = Collections.emptyMap();
			}
			
			if(stackValues.isEmpty()) {
				throw new IllegalStateException("Expected at least one stack value");
			}
			
			for (BoxStackValue stackValue : stackValues) {
				if (stackValue.getDx() < 1 || stackValue.getDy() < 1 || stackValue.getDz() < 1) {
					throw new IllegalStateException("Expected a size of at least one in each direction, got " + stackValue.getDx() + "x" + stackValue.getDy() + "x" + stackValue.getDz());
				}
				try {
					// a stack value made with the constructor
					stackValue.checkLoadLimits();
				} catch (IllegalArgumentException e) {
					throw new IllegalStateException(e.getMessage(), e);
				}
			}

			long volume = stackValues.get(0).getVolume();
			for(int i = 1; i < stackValues.size(); i++) {
				if(stackValues.get(i).getVolume() != volume) {
					throw new IllegalStateException("Expected all stack values to have the same volume");
				}
			}

			// copies, so that the builder can build more boxes
			BoxStackValue[] copies = new BoxStackValue[stackValues.size()];
			for(int i = 0; i < copies.length; i++) {
				copies[i] = stackValues.get(i).copy();
			}
			return new Box(id, description, volume, weight, copies, properties);
		}
	}

	public static class Builder extends AbstractBoxBuilder<Builder> {

		protected int dx = -1;
		protected int dy = -1;
		protected int dz = -1;
		
		protected int centerOfGravityX = -1;
		protected int centerOfGravityY = -1;
		protected int centerOfGravityZ = -1;
		
		protected Rotation rotation;

		protected long maxLoadWeight  = -1;
		protected double maxLoadPressure = -1.0;
		protected int maxLoadBoxCount = -1;
		protected boolean maxLoadIdenticalOnly = false;

		public Builder withCenterOfGravity(int x, int y, int z) {
			this.centerOfGravityX = x;
			this.centerOfGravityY = y;
			this.centerOfGravityZ = z;

			return this;
		}

		public Builder withSize(int dx, int dy, int dz) {
			this.dx = dx;
			this.dy = dy;
			this.dz = dz;

			return this;
		}

		public Builder withRotate2D() {
			return withRotation(Rotation.TWO_D);
		}

		public Builder withRotate3D() {
			return withRotation(Rotation.THREE_D);
		}

		public Builder withRotation(Rotation rotation) {
			this.rotation = rotation;

			return this;
		}

		protected <T> T[] getStackValues() {

			// z              y
			// |             / 
			// |            / 
			// |         /-------/|
			// |        /       / |
			// |       /       /  |    
			// |      /  top  /t  /
			// |     /   xy  /h  /  
			// |    /       /g z/ 
			// |   /       /i y/
			// |  |-------|r  /      
			// |  |  xz   |  /
			// |  | front | /
			// |  |-------|/      
			// | /      
			// |/       
			// |------------------ x
			//

			List<BoxStackValue> list = new ArrayList<>();

			// dx, dy, dz
			
			if (dx == dy && dx == dz && centerOfGravityX == centerOfGravityY && centerOfGravityX == centerOfGravityZ) { // square 3d
				// all sides are equal

				// z          y
				// |         / 
				// |        / 
				// |     /-------/|
				// |    / xy    / | 
				// |   /       /  |
				// |  |-------|yz /      
				// |  |       |  /
				// |  |   xz  | /
				// |  |-------|/      
				// | /      
				// |/       
				// |------------------ x
				//

				if (rotation.is0() || rotation.is90()) {
					list.add(newStackValue(dx, dy, dz, rotation.getSides(), list.size(), centerOfGravityX, centerOfGravityY, centerOfGravityZ));
				}
			} else if (dx == dy && centerOfGravityX == centerOfGravityY) {


				// z               y
				// |              / 
				// |             / 
				// |     /-------/|
				// |    /  xy   / | 
				// |   /       /  |
				// |  |-------|   |      
				// |  |       |   |
				// |  |       | y |
				// |  |  xz   | z |
				// |  |       |   |
				// |  |       |   |
				// |  |       |  /
				// |  |       | /
				// |  |-------|/      
				// | /      
				// |/       
				// |------------------ x
				//

				// two square sides, the other 4 sides are equal (but can be rotated)
				// add xz/yz and xy

				if (rotation.isXY()) {
					list.add(newStackValue(dx, dx, dz, rotation.getXYSurfaces(), list.size(), centerOfGravityX, centerOfGravityX, centerOfGravityZ));
				}
				if (rotation.isXZ() || rotation.isYZ()) {

					boolean zero = rotation.isXZ0() || rotation.isYZ0();
					boolean ninety = rotation.isXZ90() || rotation.isYZ90();

					if (zero) {
						list.add(newStackValue(dx, dz, dx, rotation.getYZAndXZSurfaces0(), list.size(), centerOfGravityX, centerOfGravityZ, centerOfGravityX));
					}
					if (ninety) {
						list.add(newStackValue(dz, dx, dx, rotation.getYZAndXZSurfaces90(), list.size(), centerOfGravityZ, centerOfGravityX, centerOfGravityX));
					}

				}
			} else if (dz == dy && centerOfGravityZ == centerOfGravityY) {

				// z           y
				// |          / 
				// |         / 
				// |     /--------------------/|
				// |    /        xy          / | 
				// |   /                    /  |
				// |  |--------------------| yz/      
				// |  |         xz         |  /
				// |  |                    | /
				// |  |--------------------|/      
				// | /      
				// |/       
				// |----------------------------------- x
				//

				// two square sides, the other 4 sides are equal (but can be rotated)
				// add xz/xy and yz

				if (rotation.isYZ()) {
					list.add(newStackValue(dy, dy, dx, rotation.getYZSurfaces(), list.size(), centerOfGravityY, centerOfGravityY, centerOfGravityX));
				}
				if (rotation.isXY() || rotation.isXZ()) {

					boolean zero = rotation.isXY0() || rotation.isXZ0();
					boolean ninety = rotation.isXY90() || rotation.isXZ90();

					if (zero) {
						list.add(newStackValue(dx, dz, dz, rotation.getXYAndXZSurfaces0(), list.size(), centerOfGravityX, centerOfGravityZ, centerOfGravityZ));
					}
					if (ninety) {
						list.add(newStackValue(dz, dx, dz, rotation.getXYAndXZSurfaces90(), list.size(), centerOfGravityZ, centerOfGravityX, centerOfGravityZ));
					}
				}

			} else if (dx == dz && centerOfGravityX == centerOfGravityZ) {

				//  
				// z               y
				// |              / 
				// |             / 
				// |         /-------/|
				// |        /       / |
				// |       /       /  |    
				// |      /  xy   /   /
				// |     /       /   /  
				// |    /       / z / 
				// |   /       / y /
				// |  |-------|   /      
				// |  |       |  /
				// |  |  xz   | /
				// |  |-------|/      
				// | /      
				// |/       
				// |------------------ x
				//
				// two square sides, the other 4 sides are equal (but can be rotated)
				// add xy/zy and xz

				if (rotation.isXZ()) {
					list.add(newStackValue(dx, dx, dy, rotation.getXZSurfaces(), list.size(), centerOfGravityX, centerOfGravityX, centerOfGravityY));
				}
				if (rotation.isXY() || rotation.isYZ()) {
					boolean zero = rotation.isXY0() || rotation.isYZ0();
					boolean ninety = rotation.isXY90() || rotation.isYZ90();

					if (zero) {
						list.add(newStackValue(dx, dy, dx, rotation.getXYAndYZSurfaces0(), list.size(), centerOfGravityX, centerOfGravityY, centerOfGravityX));
					}
					if (ninety) {
						list.add(newStackValue(dy, dx, dx, rotation.getXYAndYZSurfaces90(), list.size(), centerOfGravityY, centerOfGravityX, centerOfGravityX));
					}
				}
			} else {
				// no equal length edges

				//
				//              dx
				// ---------------------------
				// |                         |
				// |                         | dy
				// |                         |
				// ---------------------------
				//
				//    dy
				// --------
				// |      |
				// |      |
				// |      |
				// |      |
				// |      |
				// |      | dz
				// |      |
				// |      |
				// |      |
				// |      |
				// |      |
				// --------
				//			
				//              dx
				// ---------------------------
				// |                         |
				// |                         |
				// |                         |
				// |                         | dz
				// |                         |
				// |                         |
				// --------------------------- 
				//
				//
				//    dy
				// ----------------
				// |              |
				// |              |
				// |              |
				// |              |
				// |              |
				// |              | dx
				// |              |
				// |              |
				// |              |
				// |              |
				// |              |
				// ----------------
				//			
				//			
				//    dy
				// --------
				// |      |
				// |      |
				// |      |
				// |      | dz
				// |      |
				// |      |
				// --------
				//
				//        dy
				// ----------------
				// |              |
				// |              | dz
				// |              |
				// ----------------
				//			


				if (rotation.isXY0()) {
					list.add(newStackValue(dx, dy, dz, rotation.getXY0Surfaces(), list.size(), centerOfGravityX, centerOfGravityY, centerOfGravityZ));
				}
				if (rotation.isXY90()) {
					list.add(newStackValue(dy, dx, dz, rotation.getXY90Surfaces(), list.size(), centerOfGravityY, centerOfGravityX, centerOfGravityZ));
				}

				if (rotation.isXZ0()) {
					list.add(newStackValue(dx, dz, dy, rotation.getXZ0Surfaces(), list.size(), centerOfGravityX, centerOfGravityZ, centerOfGravityY));
				}
				if (rotation.isXZ90()) {
					list.add(newStackValue(dz, dx, dy, rotation.getXZ90Surfaces(), list.size(), centerOfGravityZ, centerOfGravityX, centerOfGravityY));
				}

				if (rotation.isYZ0()) {
					list.add(newStackValue(dz, dy, dx, rotation.getYZ0Surfaces(), list.size(), centerOfGravityZ, centerOfGravityY, centerOfGravityX));
				}
				if (rotation.isYZ90()) {
					list.add(newStackValue(dy, dz, dx, rotation.getYZ90Surfaces(), list.size(), centerOfGravityY, centerOfGravityZ, centerOfGravityX));
				}
			}

			if (list.isEmpty()) {
				throw new IllegalStateException("Expected at least one stackable surface");
			}
			return list.toArray(newStackValueArray(list.size()));
		}

		/**
		 * Sets the same maximum load weight for all orientations: the total weight resting on the box, through all levels above.
		 * If {@link #withMaxLoadPressure(double)} is also set, both limits are checked.
		 *
		 * @param weight max weight that may rest on top, in the same unit as {@link #withWeight(int)}; -1 means no limit
		 * @throws IllegalArgumentException if the weight is negative, other than -1 (no limit)
		 */
		public Builder withMaxLoadWeight(long weight) {
			BoxStackValue.checkMaxLoadWeight(weight);
			this.maxLoadWeight = weight;
			return (Builder) this;
		}

		/**
		 * Sets the load limit as a pressure value (weight / area), matching the
		 * convention used by {@link Box#getMinimumPressure()} and {@link Box#getMaximumPressure()}.
		 * The pressure is checked at each contact with a box resting on top: the weight passed down through
		 * the contact (by the box above, with its share of the load on it) divided by the area of the contact.
		 * So a box resting on a small part of the top presses harder than the same box covering all of it.
		 * If {@link #withMaxLoadWeight(long)} is also set, both limits are checked.
		 * -1 means no limit.
		 *
		 * @param pressure max load pressure in weight-unit / area-unit
		 * @throws IllegalArgumentException if the pressure is negative, other than -1 (no limit), or not a number
		 */
		public Builder withMaxLoadPressure(double pressure) {
			BoxStackValue.checkMaxLoadPressure(pressure);
			this.maxLoadPressure = pressure;
			return (Builder) this;
		}

		/**
		 * Sets the maximum number of levels of boxes, of any type, that may rest on top of this box:
		 * the longest chain of boxes carried through the support graph, not the total number of boxes.
		 * Applies to all orientations unless overridden per {@link BoxStackValue}.
		 * -1 means no limit.
		 *
		 * @param count max levels of boxes on top
		 * @throws IllegalArgumentException if the count is negative, other than -1 (no limit)
		 */
		public Builder withMaxLoadBoxCount(int count) {
			BoxStackValue.checkMaxLoadBoxCount(count);
			this.maxLoadBoxCount = count;
			this.maxLoadIdenticalOnly = false;
			return (Builder) this;
		}

		/**
		 * Sets the maximum number of levels of boxes that may rest on top of this box (the longest
		 * chain of boxes carried through the support graph, not the total number of boxes), and
		 * restricts them to the same type as this box.
		 * Applies to all orientations unless overridden per {@link BoxStackValue}.
		 * -1 means no limit on the levels, but still restricted to identical boxes.
		 *
		 * @param count max levels of same-type boxes on top
		 * @throws IllegalArgumentException if the count is negative, other than -1 (no limit)
		 */
		public Builder withMaxLoadIdenticalBoxCount(int count) {
			BoxStackValue.checkMaxLoadBoxCount(count);
			this.maxLoadBoxCount = count;
			this.maxLoadIdenticalOnly = true;
			return (Builder) this;
		}

		public Box build() {
			if (dx == -1 || dy == -1 || dz == -1) {
				throw new IllegalStateException("No size");
			}
			if (dx < 1 || dy < 1 || dz < 1) {
				throw new IllegalStateException("Expected a size of at least one in each direction, got " + dx + "x" + dy + "x" + dz);
			}
			if (weight == null) {
				throw new IllegalStateException("No weight");
			}

			if (rotation == null) {
				rotation = Rotation.TWO_D;
			}

			if (properties == null) {
				properties = Collections.emptyMap();
			}

			return new Box(id, description, (long)dy * (long)dx * (long)dz, weight, getStackValues(), properties);
		}

		@SuppressWarnings("unchecked")
		protected <T> T[] newStackValueArray(int size) {
			return (T[]) new BoxStackValue[size];
		}

		protected BoxStackValue newStackValue(int dx, int dy, int dz, List<Surface> surfaces, int index, int centerOfGravityX, int centerOfGravityY, int centerOfGravityZ) {
			return new BoxStackValue(dx, dy, dz, surfaces, index, maxLoadWeight, maxLoadPressure, maxLoadBoxCount, maxLoadIdenticalOnly, centerOfGravityX, centerOfGravityY, centerOfGravityZ);
		}
	}

	protected final int weight;
	protected final BoxStackValue[] stackValues;
	protected final long volume;

	protected final BoxStackValue minimumArea;
	protected final BoxStackValue maximumArea;
	protected double minimumPressure;
	protected double maximumPressure;

	protected int minimumDx;
	protected int minimumDy;
	protected int minimumDz;

	protected int maximumDx;
	protected int maximumDy;
	protected int maximumDz;

	protected final String id;
	protected final String description;

	protected final Map<String, Object> properties;
	
	protected boolean maxLoadWeight;
	protected boolean maxLoadPressure;
	protected boolean maxLoadBoxCount;
	protected boolean loadIdenticalBoxOnly;

	/**
	 * @param stackValues the rotations of the box: stack values which belong to no other box (see
	 *        {@link BoxStackValue#copy()})
	 * @throws IllegalArgumentException if a stack value belongs to another box
	 */
	public Box(String id, String description, long volume, int weight, BoxStackValue[] stackValues,
			Map<String, Object> properties) {
		for (BoxStackValue boxStackValue : stackValues) {
			if(boxStackValue.getBox() != null) {
				throw new IllegalArgumentException("Stack value " + boxStackValue + " belongs to another box");
			}
		}
		this.id = id;
		this.description = description;

		this.volume = volume;
		this.weight = weight;
		this.stackValues = stackValues;

		this.minimumArea = getMinimumArea(stackValues);
		this.maximumArea = getMaximumArea(stackValues);

		this.minimumDx = getMinimumDx(stackValues);
		this.minimumDy = getMinimumDy(stackValues);
		this.minimumDz = getMinimumDz(stackValues);

		this.maximumDx = getMaximumDx(stackValues);
		this.maximumDy = getMaximumDy(stackValues);
		this.maximumDz = getMaximumDz(stackValues);

		this.minimumPressure = calculatePressure(maximumArea.getArea(), weight);
		this.maximumPressure = calculatePressure(minimumArea.getArea(), weight);

		for (BoxStackValue boxStackValue : stackValues) {
			boxStackValue.setBox(this);
		}

		this.properties = properties;
		
		for (BoxStackValue boxStackValue : stackValues) {
			if (boxStackValue.isMaxLoadWeight()) {
				maxLoadWeight = true;
				break;
			}
		}
		
		for (BoxStackValue boxStackValue : stackValues) {
			if (boxStackValue.isMaxLoadPressure()) {
				maxLoadPressure = true;
				break;
			}
		}
		
		for (BoxStackValue boxStackValue : stackValues) {
			if (boxStackValue.isMaxLoadBoxCount()) {
				maxLoadBoxCount = true;
				break;
			}
		}
		
		for (BoxStackValue boxStackValue : stackValues) {
			if (boxStackValue.isLoadIdenticalBoxOnly()) {
				loadIdenticalBoxOnly = true;
				break;
			}
		}
	}

	public String getDescription() {
		return description;
	}

	public String getId() {
		return id;
	}

	public int getWeight() {
		return weight;
	}

	public BoxStackValue[] getStackValues() {
		return stackValues;
	}

	public long getVolume() {
		return volume;
	}

	public Box copy() {
		BoxStackValue[] stackValues = new BoxStackValue[this.stackValues.length];
		for (int i = 0; i < stackValues.length; i++) {
			stackValues[i] = this.stackValues[i].copy();
		}
		return new Box(this, stackValues);
	}

	/**
	 * Copy with copied stack values (in the same order), without recalculating the derived values.
	 */
	private Box(Box box, BoxStackValue[] stackValues) {
		this.id = box.id;
		this.description = box.description;
		this.volume = box.volume;
		this.weight = box.weight;
		this.stackValues = stackValues;

		this.minimumArea = stackValues[indexOf(box.stackValues, box.minimumArea)];
		this.maximumArea = stackValues[indexOf(box.stackValues, box.maximumArea)];

		this.minimumDx = box.minimumDx;
		this.minimumDy = box.minimumDy;
		this.minimumDz = box.minimumDz;
		this.maximumDx = box.maximumDx;
		this.maximumDy = box.maximumDy;
		this.maximumDz = box.maximumDz;

		this.minimumPressure = box.minimumPressure;
		this.maximumPressure = box.maximumPressure;

		for (BoxStackValue boxStackValue : stackValues) {
			boxStackValue.setBox(this);
		}

		this.properties = box.properties;

		this.maxLoadWeight = box.maxLoadWeight;
		this.maxLoadPressure = box.maxLoadPressure;
		this.maxLoadBoxCount = box.maxLoadBoxCount;
		this.loadIdenticalBoxOnly = box.loadIdenticalBoxOnly;
	}

	private static int indexOf(BoxStackValue[] stackValues, BoxStackValue stackValue) {
		for (int i = 0; i < stackValues.length; i++) {
			if(stackValues[i] == stackValue) {
				return i;
			}
		}
		throw new IllegalStateException();
	}

	public BoxStackValue getStackValue(int index) {
		return stackValues[index];
	}

	public long getMinimumArea() {
		return minimumArea.getArea();
	}

	public long getMaximumArea() {
		return maximumArea.getArea();
	}

	public String toString() {
		StringBuilder builder = new StringBuilder(256);
		builder.append("Box");
		if (id != null && !id.isEmpty()) {
			builder.append(' ');
			builder.append(id);
		}
		if (description != null && !description.isEmpty()) {
			builder.append(" (");
			builder.append(description);
			builder.append(")");
		}

		builder.append("[weight=");
		builder.append(weight);
		builder.append(", rotations=");
		builder.append(Arrays.toString(stackValues));
		builder.append(", volume=");
		builder.append(volume);
		builder.append(']');

		return builder.toString();
	}

	public double getMinimumPressure() {
		return minimumPressure;
	}

	public double getMaximumPressure() {
		return maximumPressure;
	}

	public boolean fitsInside(Container bound) {
		for (BoxStackValue stackValue : getStackValues()) {
			if (stackValue.fitsInside3D(bound)) {
				return true;
			}
		}

		return false;
	}
	
	public boolean fitsInside(int dx, int dy, int dz) {
		for (BoxStackValue stackValue : getStackValues()) {
			if (stackValue.fitsInside3D(dx, dy, dz)) {
				return true;
			}
		}

		return false;
	}

	/**
	 * Get the stack values (rotations) which fit inside the given load size.
	 *
	 * @param dx load size in x direction
	 * @param dy load size in y direction
	 * @param dz load size in z direction
	 * @return the stack values which fit, in stack value order; an empty immutable list if none fit
	 */
	public List<BoxStackValue> rotations(int dx, int dy, int dz) {
		// TODO optimize if max is above min bounds
		BoxStackValue[] rotations = getStackValues();
		for (int i = 0; i < rotations.length; i++) {
			BoxStackValue stackValue = rotations[i];
			if (stackValue.fitsInside3D(dx, dy, dz)) {
				List<BoxStackValue> fitsInside = new ArrayList<>(rotations.length);
				fitsInside.add(stackValue);

				i++;
				while (i < rotations.length) {
					if (rotations[i].fitsInside3D(dx, dy, dz)) {
						fitsInside.add(rotations[i]);
					}
					i++;
				}
				return fitsInside;
			}
		}
		return Collections.emptyList();
	}

	public static BoxStackValue getMinimumArea(BoxStackValue[] rotations) {
		BoxStackValue minimumArea = null;
		for (BoxStackValue boxStackValue : rotations) {
			if (minimumArea == null || boxStackValue.getArea() < minimumArea.getArea()) {
				minimumArea = boxStackValue;
			}
		}
		return minimumArea;
	}

	/**
	 * Calculates pressure as {@code weight / area}.
	 *
	 * @param area area carrying the weight
	 * @param weight weight applied to the area
	 * @return pressure, or {@code 0.0} when the area is zero
	 */
	public static double calculatePressure(long area, long weight) {
		return calculatePressure(area, (double) weight);
	}

	/**
	 * Calculates pressure as {@code weight / area} for a potentially fractional
	 * weight, such as a load distributed across multiple supporters.
	 *
	 * @param area area carrying the weight
	 * @param weight weight applied to the area
	 * @return pressure, or {@code 0.0} when the area is zero
	 */
	public static double calculatePressure(long area, double weight) {
		if(area == 0) {
			return 0.0;
		}
		return weight / area;
	}

	public static BoxStackValue getMaximumArea(BoxStackValue[] rotations) {
		BoxStackValue maxArea = null;
		for (BoxStackValue boxStackValue : rotations) {
			if (maxArea == null || boxStackValue.getArea() > maxArea.getArea()) {
				maxArea = boxStackValue;
			}
		}
		return maxArea;
	}
	
	public static int getMaximumDx(BoxStackValue[] rotations) {
		int max = -1;
		for (BoxStackValue boxStackValue : rotations) {
			if (max == -1 || boxStackValue.getDx() > max) {
				max = boxStackValue.getDx();
			}
		}
		return max;
	}
	
	public static int getMaximumDy(BoxStackValue[] rotations) {
		int max = -1;
		for (BoxStackValue boxStackValue : rotations) {
			if (max == -1 || boxStackValue.getDy() > max) {
				max = boxStackValue.getDy();
			}
		}
		return max;
	}
	
	public static int getMaximumDz(BoxStackValue[] rotations) {
		int max = -1;
		for (BoxStackValue boxStackValue : rotations) {
			if (max == -1 || boxStackValue.getDz() > max) {
				max = boxStackValue.getDz();
			}
		}
		return max;
	}
	
	public static int getMinimumDx(BoxStackValue[] rotations) {
		int min = -1;
		for (BoxStackValue boxStackValue : rotations) {
			if (min == -1 || boxStackValue.getDx() < min) {
				min = boxStackValue.getDx();
			}
		}
		return min;
	}	
	
	public static int getMinimumDy(BoxStackValue[] rotations) {
		int min = -1;
		for (BoxStackValue boxStackValue : rotations) {
			if (min == -1 || boxStackValue.getDy() < min) {
				min = boxStackValue.getDy();
			}
		}
		return min;
	}
	
	public static int getMinimumDz(BoxStackValue[] rotations) {
		int min = -1;
		for (BoxStackValue boxStackValue : rotations) {
			if (min == -1 || boxStackValue.getDz() < min) {
				min = boxStackValue.getDz();
			}
		}
		return min;
	}


	@SuppressWarnings("unchecked")
	public <T> T getProperty(String key) {
		return (T) properties.get(key);
	}

	
	public boolean isMaxLoadBoxCount() {
		return maxLoadBoxCount;
	}
	
	public boolean isMaxLoadPressure() {
		return maxLoadPressure;
	}
	
	public boolean isMaxLoadWeight() {
		return maxLoadWeight;
	}
	
	public boolean isMaxLoad() {
		return maxLoadWeight || maxLoadPressure || maxLoadBoxCount;
	}
	
	public boolean isLoadIdenticalBoxOnly() {
		return loadIdenticalBoxOnly;
	}
	
	public int getMinimumDx() {
		return minimumDx;
	}
	
	public int getMinimumDy() {
		return minimumDy;
	}
	
	public int getMinimumDz() {
		return minimumDz;
	}
	
	public int getMaximumDx() {
		return maximumDx;
	}
	
	public int getMaximumDy() {
		return maximumDy;
	}

	public int getMaximumDz() {
		return maximumDz;
	}

}
