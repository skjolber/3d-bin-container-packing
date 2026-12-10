package com.github.skjolber.packing.points3d;

import static com.github.skjolber.packing.points3d.assertj.SimplePoint3DAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.api.point.Point;
import com.github.skjolber.packing.ep.points3d.DefaultPoint3D;
import com.github.skjolber.packing.ep.points3d.DefaultPointCalculator3D;
import com.github.skjolber.packing.ep.points3d.SimplePoint3D;
import com.github.skjolber.packing.test.ascii.ContainerAsciiArt;
import com.github.skjolber.packing.test.ascii.Figure;
import com.github.skjolber.packing.test.ascii.FigureRecorder;

public class DefaultPointCalculator3DTest {

	private static class ContainerPlacementPointCalculator3D extends DefaultPointCalculator3D {

		public ContainerPlacementPointCalculator3D() {
			super(true, 1);
		}

		public Placement getContainerPlacement() {
			return containerPlacement;
		}
	}

	@Test
	public void testReuseContainerPlacementForSameSize() {
		ContainerPlacementPointCalculator3D calculator = new ContainerPlacementPointCalculator3D();

		calculator.clearToSize(10, 20, 30);
		Placement containerPlacement = calculator.getContainerPlacement();

		calculator.clearToSize(10, 20, 30);
		assertThat(calculator.getContainerPlacement()).isSameAs(containerPlacement);

		calculator.clearToSize(10, 20, 31);
		assertThat(calculator.getContainerPlacement()).isNotSameAs(containerPlacement);
	}
	
	private Placement createStackPlacement(int x, int y, int z, int endX, int endY, int endZ) {
		BoxStackValue stackValue = new BoxStackValue(endX + 1 - x, endY + 1 - y, endZ + 1 - z, null, -1);
		
		Box box = new Box(null, null, stackValue.getVolume(), 1, new BoxStackValue[] { stackValue }, Collections.emptyMap());
		
		new BoxItem(box, 1);
		
		return new Placement(stackValue, new DefaultPoint3D(x, y, z, endX, endY, endZ));
	}
	
	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testSinglePoint(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 9, 9, 9));
		assertThat(ep.getAll()).hasSize(3);

		// y
		// |
		// |
		// |-----|
		// |     |
		// |     |
		// |-----|---- x
		//

		// z
		// |
		// |
		// |-----|
		// |     |
		// |     |
		// |-----|---- x
		//

		assertThat(ep.get(0)).isMin(0, 0, 10);
		assertThat(ep.get(0)).isMax(99, 99, 99);
		assertThat(ep.get(0)).isXYSupportAt(9, 9);
		assertThat(ep.get(0)).isYZSupportAt(99, 99);
		assertThat(ep.get(0)).isXZSupportAt(99, 99);

		assertThat(ep.get(1)).isMin(0, 10, 0);
		assertThat(ep.get(1)).isMax(99, 99, 99);
		assertThat(ep.get(1)).isXYSupportAt(99, 99);
		assertThat(ep.get(1)).isYZSupportAt(99, 99);
		assertThat(ep.get(1)).isXZSupportAt(9, 9);

		assertThat(ep.get(2)).isMin(10, 0, 0);
		assertThat(ep.get(2)).isMax(99, 99, 99);
		assertThat(ep.get(2)).isXYSupportAt(99, 99);
		assertThat(ep.get(2)).isYZSupportAt(9, 9);
		assertThat(ep.get(2)).isXZSupportAt(99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testSinglePointCornercase(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 0, 0, 0));
		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0)).isMin(0, 0, 1);
		assertThat(ep.get(1)).isMin(0, 1, 0);
		assertThat(ep.get(2)).isMin(1, 0, 0);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testSinglePointCoveringAllX(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 99, 9, 9));

		assertThat(ep.getAll()).hasSize(2);

		assertThat(ep.get(0)).isMin(0, 0, 10);
		assertThat(ep.get(0)).isXYSupportAt(99, 9);
		assertThat(ep.get(0)).isYZSupportAt(99, 99);
		assertThat(ep.get(0)).isXZSupportAt(99, 99);

		assertThat(ep.get(1)).isMin(0, 10, 0);
		assertThat(ep.get(1)).isXYSupportAt(99, 99);
		assertThat(ep.get(1)).isYZSupportAt(99, 99);
		assertThat(ep.get(1)).isXZSupportAt(99, 9);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testSinglePointCoveringAllY(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 9, 99, 9));

		assertThat(ep.getAll()).hasSize(2);

		assertThat(ep.get(0)).isMin(0, 0, 10);
		assertThat(ep.get(0)).isXYSupportAt(9, 99);
		assertThat(ep.get(0)).isYZSupportAt(99, 99);
		assertThat(ep.get(0)).isXZSupportAt(99, 99);

		assertThat(ep.get(1)).isMin(10, 0, 0);
		assertThat(ep.get(1)).isXYSupportAt(99, 99);
		assertThat(ep.get(1)).isYZSupportAt(99, 9);
		assertThat(ep.get(1)).isXZSupportAt(99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testSinglePointCoveringAllZ(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 9, 9, 99));
		assertThat(ep.getAll()).hasSize(2);

		assertThat(ep.get(0)).isMin(0, 10, 0);
		assertThat(ep.get(0)).isXYSupportAt(99, 99);
		assertThat(ep.get(0)).isYZSupportAt(99, 99);
		assertThat(ep.get(0)).isXZSupportAt(9, 99);

		assertThat(ep.get(1)).isMin(10, 0, 0);
		assertThat(ep.get(1)).isXYSupportAt(99, 99);
		assertThat(ep.get(1)).isYZSupportAt(9, 99);
		assertThat(ep.get(1)).isXZSupportAt(99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testSinglePointCoveringWholeContainer(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 99, 99, 99));
		assertThat(ep.getAll()).hasSize(0);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testStackInXDirection(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 9, 9, 9));

		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0)).isMin(0, 0, 10);
		assertThat(ep.get(1)).isMin(0, 10, 0);
		assertThat(ep.get(2)).isMin(10, 0, 0);

		ep.add(2, createStackPlacement(10, 0, 0, 19, 4, 4));

		//    y
		//    |
		//    |
		// 10 |-----|
		//    |     |     
		//  4 |     |-----|
		//    |     |     | 
		//    |-----|-----|-- x
		//          10    19

		//    z
		//    |
		//    |
		// 10 |-----|
		//    |     |     
		//  4 |     |-----|
		//    |     |     | 
		//    |-----|-----|-- x
		//          10    19
		//

		//    z
		//    |
		//    |
		// 10 |-----|
		//    |     |     
		//  4 | - - |
		//    |     | 
		//    |-----|------- y
		//          10    
		//

		assertThat(ep.getAll()).hasSize(5);

		assertThat(ep.get(0)).isMin(0, 0, 10);
		assertThat(ep.get(0)).isXYSupportAt(9, 9);
		assertThat(ep.get(0)).isYZSupportAt(99, 99);
		assertThat(ep.get(0)).isXZSupportAt(99, 99);

		assertThat(ep.get(1)).isMin(0, 10, 0);
		assertThat(ep.get(1)).isXYSupportAt(99, 99);
		assertThat(ep.get(1)).isYZSupportAt(99, 99);
		assertThat(ep.get(1)).isXZSupportAt(9, 9);

		assertThat(ep.get(2)).isMin(10, 0, 5);
		assertThat(ep.get(2)).isXYSupportAt(19, 4);
		assertThat(ep.get(2)).isYZSupportAt(9, 9);
		assertThat(ep.get(2)).isXZSupportAt(99, 99);

		assertThat(ep.get(3)).isMin(10, 5, 0);
		assertThat(ep.get(3)).isXYSupportAt(99, 99);
		assertThat(ep.get(3)).isYZSupportAt(9, 9);
		assertThat(ep.get(3)).isXZSupportAt(19, 4);

		assertThat(ep.get(4)).isMin(20, 0, 0);
		assertThat(ep.get(4)).isXYSupportAt(99, 99);
		assertThat(ep.get(4)).isYZSupportAt(4, 4);
		assertThat(ep.get(4)).isXZSupportAt(99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testStackInXDirectionWithIntermediate(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 9, 9, 0));

		assertThat(ep.getAll()).hasSize(3);

		ep.add(2, createStackPlacement(10, 0, 0, 19, 3, 0));

		assertThat(ep.getAll()).hasSize(4);

		ep.add(3, createStackPlacement(20, 0, 0, 29, 6, 0));
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testStackInZDirection(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 9, 9, 9));

		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0)).isMin(0, 0, 10);
		assertThat(ep.get(1)).isMin(0, 10, 0);
		assertThat(ep.get(2)).isMin(10, 0, 0);

		ep.add(0, createStackPlacement(0, 0, 10, 4, 4, 19));

		//    y
		//    |
		//    |
		// 10 |-----|
		//    |     |     
		//  4 |--|  |
		//    |  |  | 
		//    |--|--|------- x
		//          10    

		//    z
		//    |
		// 19 |--|
		//    |  |
		//    |  |
		//    |  |
		//    |  |
		// 10 |-----|
		//    |     |     
		//  4 |     |
		//    |     | 
		//    |-----|------- x
		//          10    
		//

		//    z
		//    |
		//    |
		// 19 |--|
		//    |  |
		//    |  |
		//    |  |
		//    |  |
		// 10 |-----|
		//    |     |     
		//    |     |
		//    |     | 
		//    |-----|------- y
		//       4  10    
		//

		assertThat(ep.getAll()).hasSize(5);

		assertThat(ep.get(0)).isMin(0, 0, 20);
		assertThat(ep.get(0)).isXYSupportAt(4, 4);
		assertThat(ep.get(0)).isYZSupportAt(99, 99);
		assertThat(ep.get(0)).isXZSupportAt(99, 99);

		assertThat(ep.get(1)).isMin(0, 5, 10);
		assertThat(ep.get(1)).isXYSupportAt(9, 9);
		assertThat(ep.get(1)).isYZSupportAt(99, 99);
		assertThat(ep.get(1)).isXZSupportAt(4, 19);

		assertThat(ep.get(2)).isMin(0, 10, 0);
		assertThat(ep.get(2)).isXYSupportAt(99, 99);
		assertThat(ep.get(2)).isYZSupportAt(99, 99);
		assertThat(ep.get(2)).isXZSupportAt(9, 9);

		assertThat(ep.get(3)).isMin(5, 0, 10);
		assertThat(ep.get(3)).isXYSupportAt(9, 9);
		assertThat(ep.get(3)).isYZSupportAt(4, 19);
		assertThat(ep.get(3)).isXZSupportAt(99, 99);

		assertThat(ep.get(4)).isMin(10, 0, 0);
		assertThat(ep.get(4)).isXYSupportAt(99, 99);
		assertThat(ep.get(4)).isYZSupportAt(9, 9);
		assertThat(ep.get(4)).isXZSupportAt(99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testStackInYDirection(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 9, 9, 9));

		assertThat(ep.getAll()).hasSize(3);

		ep.add(1, createStackPlacement(0, 10, 0, 4, 19, 4));

		assertThat(ep.getAll()).hasSize(5);

		assertThat(ep.get(0)).isMin(0, 0, 10);
		assertThat(ep.get(1)).isMin(0, 10, 5);
		assertThat(ep.get(2)).isMin(0, 20, 0);
		assertThat(ep.get(3)).isMin(5, 10, 0);
		assertThat(ep.get(4)).isMin(10, 0, 0);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testStackEqualItemsInXDirection(boolean copy) throws InterruptedException {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 9, 9, 9));

		assertThat(ep.get(0)).isMin(0, 0, 10);
		assertThat(ep.get(0)).isXYSupportAt(9, 9);
		assertThat(ep.get(0)).isYZSupportAt(99, 99);
		assertThat(ep.get(0)).isXZSupportAt(99, 99);

		assertThat(ep.get(1)).isMin(0, 10, 0);
		assertThat(ep.get(2)).isMin(10, 0, 0);

		// y
		// |
		// |
		// |-----|
		// |     |
		// |     |
		// |-----|---- x
		//

		// z
		// |
		// |
		// |-----|
		// |     |
		// |     |
		// |-----|---- x
		//

		ep.add(2, createStackPlacement(10, 0, 0, 19, 9, 9));

		// y
		// |
		// |
		// |-----|-----|
		// |     |     |
		// |     |     | 
		// |-----|-------- x
		//

		// z
		// |
		// |
		// |-----|-----|
		// |     |     |
		// |     |     | 
		// |-----|-------- x
		//

		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0)).isMin(0, 0, 10);
		assertThat(ep.get(0)).isXYSupportAt(9, 9);
		assertThat(ep.get(0)).isYZSupportAt(99, 99);
		assertThat(ep.get(0)).isXZSupportAt(99, 99);

		assertThat(ep.get(1)).isMin(0, 10, 0);
		assertThat(ep.get(1)).isXYSupportAt(99, 99);
		assertThat(ep.get(1)).isYZSupportAt(99, 99);
		assertThat(ep.get(1)).isXZSupportAt(9, 9);

		assertThat(ep.get(2)).isMin(20, 0, 0);
		assertThat(ep.get(2)).isXYSupportAt(99, 99);
		assertThat(ep.get(2)).isYZSupportAt(9, 9);
		assertThat(ep.get(2)).isXZSupportAt(99, 99);

		assertThat(ep.calculateUsedWeight()).isEqualTo(ep.getPlacements().size());
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testStackEqualItemsInYDirection(boolean copy) throws InterruptedException {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 9, 9, 9));

		// y
		// |
		// |
		// |-----|
		// |     |
		// |     |
		// |-----|---- x
		//

		// z
		// |
		// |
		// |-----|
		// |     |
		// |     |
		// |-----|---- x
		//

		ep.add(1, createStackPlacement(0, 10, 0, 9, 19, 9));

		// y
		// |
		// |
		// *-----|
		// |     |
		// |     |
		// |-----|
		// |     |
		// |     |
		// *-----*---- x
		//

		// z
		// |
		// |            
		// *-----|
		// |     |
		// |     |
		// *-----*---- x
		//

		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0)).isMin(0, 0, 10);
		assertThat(ep.get(0)).isXYSupportAt(9, 9);
		assertThat(ep.get(0)).isYZSupportAt(99, 99);
		assertThat(ep.get(0)).isXZSupportAt(99, 99);

		assertThat(ep.get(1)).isMin(0, 20, 0);
		assertThat(ep.get(1)).isXYSupportAt(99, 99);
		assertThat(ep.get(1)).isYZSupportAt(99, 99);
		assertThat(ep.get(1)).isXZSupportAt(9, 9);

		assertThat(ep.get(2)).isMin(10, 0, 0);
		assertThat(ep.get(2)).isXYSupportAt(99, 99);
		assertThat(ep.get(2)).isYZSupportAt(9, 9);
		assertThat(ep.get(2)).isXZSupportAt(99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testStackEqualItemsInZDirection(boolean copy) throws InterruptedException {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 9, 9, 9));

		ep.add(0, createStackPlacement(0, 0, 10, 9, 9, 19));

		// y
		// |
		// |
		// |
		// |
		// |-----|
		// |     |
		// |     |
		// |---------- x
		//

		// z
		// |
		// |
		// |-----|
		// |     |
		// |     |
		// |-----|
		// |     |
		// |     |
		// |---------- x
		//

		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0)).isMin(0, 0, 20);
		assertThat(ep.get(0)).isXYSupportAt(9, 9);
		assertThat(ep.get(0)).isYZSupportAt(99, 99);
		assertThat(ep.get(0)).isXZSupportAt(99, 99);

		assertThat(ep.get(1)).isMin(0, 10, 0);
		assertThat(ep.get(1)).isXYSupportAt(99, 99);
		assertThat(ep.get(1)).isYZSupportAt(99, 99);
		assertThat(ep.get(1)).isXZSupportAt(9, 9);

		assertThat(ep.get(2)).isMin(10, 0, 0);
		assertThat(ep.get(2)).isXYSupportAt(99, 99);
		assertThat(ep.get(2)).isYZSupportAt(9, 9);
		assertThat(ep.get(2)).isXZSupportAt(99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testStackHigherItemsInXDirection(boolean copy) throws InterruptedException {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 9, 9, 9));

		assertThat(ep.getAll()).hasSize(3);

		ep.add(2, createStackPlacement(10, 0, 0, 19, 19, 19));

		assertThat(ep.getAll()).hasSize(5);

		//    y
		//    |
		//    |     |----|
		//    |     |    |
		//    |     |    |
		//    |     |    |
		// 10 |-----|    |
		//    |     |    | 
		//    |     |    |
		//    |     |    |
		//    |-----|----|-- x
		//          10   19    

		//    z
		//    |
		//    |     |----|
		//    |     |    |
		//    |     |    |
		//    |     |    |
		// 10 |-----|    |
		//    |     |    | 
		//    |     |    |
		//    |     |    |
		//    |-----|----|-- x
		//          10   19    

		//    z
		//    |
		//    |-----------|
		//    |           |
		//    |           |
		//    |           |
		// 10 |-----|     |
		//    |     |     |
		//    |     |     |
		//    |     |     |
		//    |-----|-----|-- y
		//          10   19    

		assertThat(ep.get(0)).isMin(0, 0, 10);
		assertThat(ep.get(1)).isMin(0, 0, 20);
		assertThat(ep.get(2)).isMin(0, 10, 0);
		assertThat(ep.get(3)).isMin(0, 20, 0);

		assertThat(ep.get(4)).isMin(20, 0, 0);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testStackHigherItemsInYDirection(boolean copy) throws InterruptedException {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 9, 9, 9));

		assertThat(ep.getAll()).hasSize(3);

		ep.add(1, createStackPlacement(0, 10, 0, 19, 19, 19));

		//    y
		//    |
		//    |
		// 19 |-----|
		//    |     |     
		//    |     |
		//    |     | 
		//    |-----|------- x
		//          19    

		//    z
		//    |
		// 19 |-----------|
		//    |           |
		//    |           |
		//    |           |
		// 10 |-----|-----|
		//    |     |     
		//    |     |
		//    |     | 
		//    |-----|------- x
		//          10    
		//

		//    z
		//    |
		//    |
		// 19 |-----------|
		//    |           |
		//    |           |
		//    |           |
		// 10 |-----|-----|
		//    |     |     
		//    |     |
		//    |     | 
		//    |-----|------- y
		//          10    
		//

		assertThat(ep.getAll()).hasSize(5);

	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testStackHigherItemsInZDirection(boolean copy) throws InterruptedException {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(0, 0, 0, 9, 9, 9));

		assertThat(ep.getAll()).hasSize(3);

		ep.add(0, createStackPlacement(0, 0, 10, 19, 19, 19));
	}
	
	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testInitialPointOneLevelUp(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.setSize(100, 100, 100);
		
		Point levelPoint = new DefaultPoint3D(0, 0, 20, 99, 99, 99);
		ep.setPoints(Arrays.asList(levelPoint));
		ep.clear();
		
		ep.add(0, createStackPlacement(0, 0, 20, 9, 9, 29));
		assertThat(ep.getAll()).hasSize(3);

		// y
		// |
		// |
		// |-----|
		// |     |
		// |     |
		// |-----|---- x
		//

		// z
		// |
		// |
		// |-----|
		// |     |
		// |     |
		// |-----|
		// |
		// |
		// |
		// |--------- x
		//

		assertThat(ep.get(0)).isMin(0, 0, 10 + 20);
		assertThat(ep.get(0)).isMax(99, 99, 99);
		assertThat(ep.get(0)).isXYSupportAt(9, 9);
		assertThat(ep.get(0)).isYZSupportAt(99, 99);
		assertThat(ep.get(0)).isXZSupportAt(99, 99);

		// no xy support
		assertThat(ep.get(1)).isMin(0, 10, 20);
		assertThat(ep.get(1)).isMax(99, 99, 99);
		assertThat(ep.get(1)).isYZSupportAt(99, 99);
		assertThat(ep.get(1)).isXZSupportAt(9, 29);

		// no xy support
		assertThat(ep.get(2)).isMin(10, 0, 20);
		assertThat(ep.get(2)).isMax(99, 99, 99);
		assertThat(ep.get(2)).isYZSupportAt(9, 29);
		assertThat(ep.get(2)).isXZSupportAt(99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneMiddle(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(50, 50, 0, 54, 54, 4));
		assertThat(ep.getAll()).hasSize(5); // i.e. not below
		
		// y
		// |
		// |---------------------|
		// |                     |
		// |       |-----|       | 54
		// |       |     |       |
		// |       |-----|       | 50
		// |                     |
		// |---------------------|--- x
		//        50    54
		// Two extra parts
		//
		// y
		// |
		// |--------
		// |       |
		// |       |
		// |   0   |
		// |       |
		// |       |
		// |-------|--- x
		//
		// y
		// |
		// |---------------------|
		// |         1           |
		// |---------------------|--- x
		//
		// and xx, yy, zz components
		
		SimplePoint3D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0, 0);
		assertThat(point0).isMax(49, 99, 99);
		assertThat(point0).isXYSupportAt(99, 99);
		assertThat(point0).isYZSupportAt(99, 99);
		assertThat(point0).isXZSupportAt(99, 99);
		
		SimplePoint3D point1 = ep.get(1);
		assertThat(point1).isMin(0, 0, 0);
		assertThat(point1).isMax(99, 49, 99);
		assertThat(point1).isXYSupportAt(99, 99);
		assertThat(point1).isYZSupportAt(99, 99);
		assertThat(point1).isXZSupportAt(99, 99);

		// copy "regular" tests for a placement size 55x55x4
		// TOP
		assertThat(ep.get(2)).isMin(0, 0, 5);
		assertThat(ep.get(2)).isMax(99, 99, 99);
		
		// xy support is lost
		assertThat(ep.get(2)).isNoXYSupportAt(10, 10);
		assertThat(ep.get(2)).isNoXYSupportAt(51, 51);
		assertThat(ep.get(2)).isYZSupportAt(99, 99);
		assertThat(ep.get(2)).isXZSupportAt(99, 99);

		// y
		// |        
		// |---------------------|
		// |          3          |
		// *-------|═════|-------| <- double lined piece of support does not count
		// |       |     |
		// |       |-----| 
		// |              
		// |------------------------ x
		// 
		
		assertThat(ep.get(3)).isMin(0, 55, 0);
		assertThat(ep.get(3)).isMax(99, 99, 99);
		assertThat(ep.get(3)).isXYSupportAt(99, 99);
		assertThat(ep.get(3)).isYZSupportAt(99, 99);
		
		// xz support is lost
		assertThat(ep.get(3)).isNoXZSupportAt(9, 9);
		assertThat(ep.get(3)).isNoXZSupportAt(52, 3);

		// y
		// |
		// |             |-------|
		// |             |       |
		// |       |-----║       | 
		// |       |     ║   4   | double lined piece of support does not count
		// |       |-----║       | 
		// |             |       |
		// |-------------*-------|--- x
		// 
		
		assertThat(ep.get(4)).isMin(55, 0, 0);
		assertThat(ep.get(4)).isMax(99, 99, 99);
		assertThat(ep.get(4)).isXYSupportAt(99, 99);
		assertThat(ep.get(4)).isXZSupportAt(99, 99);

		// yz support is lost
		assertThat(ep.get(4)).isNoYZSupportAt(9, 9);
		assertThat(ep.get(4)).isNoYZSupportAt(52, 3);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneX(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(50, 0, 0, 54, 54, 4));
		assertThat(ep.getAll()).hasSize(4); // i.e. not below
		
		// y
		// |
		// |---------------------|
		// |                     |
		// |                     |
		// |                     |
		// |       |-----|       | 54
		// |       |     |       |
		// |-------|-----|-------|--- x
		//         50   54
		// y
		// |
		// |--------
		// |       |
		// |       |
		// |   0   |
		// |       |
		// |       |
		// |-------|--- x
		//
		
		SimplePoint3D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0, 0);
		assertThat(point0).isMax(49, 99, 99);
		assertThat(point0).isXYSupportAt(99, 99);
		assertThat(point0).isYZSupportAt(99, 99);
		assertThat(point0).isXZSupportAt(99, 99);

		// copy "regular" tests for a placement size 55x55x4
		assertThat(ep.get(1)).isMin(0, 0, 5);
		assertThat(ep.get(1)).isMax(99, 99, 99);
		
		// xy support is lost
		// TOP
		assertThat(ep.get(1)).isNoXYSupportAt(10, 10);
		assertThat(ep.get(1)).isNoXYSupportAt(51, 0);
		assertThat(ep.get(1)).isYZSupportAt(99, 99);
		assertThat(ep.get(1)).isXZSupportAt(99, 99);

		// y
		// |        
		// |---------------------|
		// |                     |
		// |          2          |
		// |                     |
		// *-------|═════|-------| 54
		// |       |     |       |
		// |-------|-----|---------- x
		//         50   54
		//
		//  Double lined piece of support does not count
		
		assertThat(ep.get(2)).isMin(0, 55, 0);
		assertThat(ep.get(2)).isMax(99, 99, 99);
		assertThat(ep.get(2)).isXYSupportAt(99, 99);
		assertThat(ep.get(2)).isYZSupportAt(99, 99);
		
		// xz support is lost
		assertThat(ep.get(2)).isNoXZSupportAt(9, 9);
		assertThat(ep.get(2)).isNoXZSupportAt(52, 3);

		// y
		// |
		// |             |-------|
		// |             |       |
		// |             |       |
		// |       |-----║       | 
		// |       |     ║   3   | 
		// |-------|-----║-------|--- x 
		// 
		
		assertThat(ep.get(3)).isMin(55, 0, 0);
		assertThat(ep.get(3)).isMax(99, 99, 99);
		assertThat(ep.get(3)).isXYSupportAt(99, 99);
		assertThat(ep.get(3)).isXZSupportAt(99, 99);

		// yz support is kept
		assertThat(ep.get(3)).isNoYZSupportAt(9, 9);
		assertThat(ep.get(3)).isYZSupportAt(1, 1);
	}
	
	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneY(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(0, 50, 0, 54, 54, 4));
		assertThat(ep.getAll()).hasSize(4); // i.e. not below
		
		// y
		// |
		// |-------------------|
		// |                   |
		// |-------|           | 54
		// |       |           |
		// |       |           |
		// |-------|           | 50
		// |                   |
		// |-------------------|--- x
		//        54
		// y
		// |
		// |
		// |
		// |
		// |---------------------|
		// |         0           |
		// |---------------------|--- x
		//
		
		SimplePoint3D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0, 0);
		assertThat(point0).isMax(99, 49, 99);
		assertThat(point0).isXYSupportAt(99, 99);
		assertThat(point0).isYZSupportAt(99, 99);
		assertThat(point0).isXZSupportAt(99, 99);

		// xy support is lost
		// TOP
		assertThat(ep.get(1)).isNoXYSupportAt(10, 10);
		assertThat(ep.get(1)).isNoXYSupportAt(51, 0);
		assertThat(ep.get(1)).isYZSupportAt(99, 99);
		assertThat(ep.get(1)).isXZSupportAt(99, 99);
	
		// y
		// |
		// |-------------------| 99
		// |                   |
		// *════════-----------| 55
		// |       |           |
		// |       |           |
		// |-------|           | 50
		// |
		// |
		// |---------------------- x
		//        54
		
		assertThat(ep.get(2)).isMin(0, 55, 0);
		assertThat(ep.get(2)).isMax(99, 99, 99);
		assertThat(ep.get(2)).isXYSupportAt(99, 99);
		assertThat(ep.get(2)).isYZSupportAt(99, 99);
		
		// xz support is kept
		assertThat(ep.get(2)).isXZSupportAt(1, 1);
		assertThat(ep.get(2)).isNoXZSupportAt(55, 1);
		
		// y
		// |
		// |-------------------|
		// |       |           |
		// |-------║           | 54
		// |       ║           |
		// |       ║           |
		// |-------║           | 50
		// |       |           |
		// |-------------------|--- x
		//        50 
		
		assertThat(ep.get(3)).isMin(55, 0, 0);
		assertThat(ep.get(3)).isMax(99, 99, 99);
		assertThat(ep.get(3)).isXYSupportAt(99, 99);
		assertThat(ep.get(3)).isXZSupportAt(99, 99);

		// yz support is kept
		assertThat(ep.get(3)).isNoYZSupportAt(9, 9);
		assertThat(ep.get(3)).isNoYZSupportAt(1, 1);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testTwoObstacleInXYPlaneX(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(50, 0, 0, 54, 24, 4));
		ep.addObstacle(createStackPlacement(50, 75, 0, 54, 99, 4));
		
		assertThat(ep.getAll()).hasSize(4); // i.e. not below
		
		// y
		// |
		// |-------|-----|-------|
		// |       |     |       |
		// |       |-----|       | 75
		// |                     |
		// |                     |
		// |                     |
		// |                     |
		// |                     |
		// |       |-----|       | 24
		// |       |     |       |
		// |-------|-----|-------|--- x
		//         50   54
		//
		// y
		// |
		// |-------|
		// |       |
		// |       |
		// |       |
		// |       |
		// |       |
		// |       |
		// |       |
		// |       |
		// |       |
		// |-------|--------------- x
		//         50  
		//
		// |
		// |             |-------|
		// |             |       |
		// |             |       |
		// |             |       |
		// |             |       |
		// |             |       |
		// |             |       |
		// |             |       |
		// |             |       |
		// |             |       |
		// |-------------|-------|--- x
		//         50   54
		//
		// y
		// |
		// |
		// |
		// |---------------------| 74
		// |                     |
		// |                     |
		// |                     |
		// |                     |
		// |---------------------| 25
		// |
		// |------------------------ x
		//
		//
		// and TOP
		SimplePoint3D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0, 0);
		assertThat(point0).isMax(49, 99, 99);
		assertThat(point0).isXYSupportAt(99, 99);
		assertThat(point0).isYZSupportAt(99, 99);
		assertThat(point0).isXZSupportAt(99, 99);
		
		// TOP
		assertThat(ep.get(1)).isMin(0, 0, 5);
		assertThat(ep.get(1)).isMax(99, 99, 99);

		// xy support is lost
		assertThat(ep.get(1)).isNoXYSupportAt(10, 10);
		assertThat(ep.get(1)).isNoXYSupportAt(51, 51);
		assertThat(ep.get(1)).isYZSupportAt(99, 99);
		assertThat(ep.get(1)).isXZSupportAt(99, 99);
		
		assertThat(ep.get(2)).isMin(0, 25, 0);
		assertThat(ep.get(2)).isMax(99, 74, 99);
		
		assertThat(ep.get(3)).isMin(55, 0, 0);
		assertThat(ep.get(3)).isMax(99, 99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneTop(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(50, 50, 0, 54, 99, 4));
		assertThat(ep.getAll()).hasSize(4); // i.e. not below

		// y
		// |
		// |-------|-----|-------|
		// |       |     |       |
		// |       |-----|       | 50
		// |                     |
		// |                     |
		// |                     |
		// |---------------------|--- x
		//        50    54
		// 
		//
		// y
		// |
		// |--------
		// |       |
		// |       |
		// |   0   |
		// |       |
		// |       |
		// |-------|--- x
		//
		// y
		// |
		// |
		// |
		// |---------------------|
		// |         1           |
		// |---------------------|--- x
		//
		// TOP
		// and xx, zz components
		
		SimplePoint3D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0, 0);
		assertThat(point0).isMax(49, 99, 99);
		assertThat(point0).isXYSupportAt(99, 99);
		assertThat(point0).isYZSupportAt(99, 99);
		assertThat(point0).isXZSupportAt(99, 99);
		
		SimplePoint3D point1 = ep.get(1);
		assertThat(point1).isMin(0, 0, 0);
		assertThat(point1).isMax(99, 49, 99);
		assertThat(point1).isXYSupportAt(99, 99);
		assertThat(point1).isYZSupportAt(99, 99);
		assertThat(point1).isXZSupportAt(99, 99);
		
		// TOP
		assertThat(ep.get(2)).isMin(0, 0, 5);
		assertThat(ep.get(2)).isMax(99, 99, 99);
		
		// yy
		assertThat(ep.get(3)).isMin(55, 0, 0);
		assertThat(ep.get(3)).isMax(99, 99, 99);
	}
	
	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneRight(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(50, 50, 0, 99, 54, 4));
		assertThat(ep.getAll()).hasSize(4); // i.e. not below
		
		// y
		// |
		// |---------------------|
		// |                     |
		// |             |-------| 54
		// |             |       |
		// |             |-------| 50
		// |                     |
		// |---------------------|--- x
		//            50
		// 
		//
		// y
		// |
		// |-------------|
		// |             |
		// |             |
		// |      0      |
		// |             |
		// |             |
		// |-------------|
		//      
		// y
		// |
		// |
		// |
		// |---------------------|
		// |         1           |
		// |---------------------|--- x
		//
		// TOP

		// y
		// |
		// |---------------------|
		// |         2           |
		// |---------------------|
		// |
		// |
		// |------------------------ x
		//
		
		SimplePoint3D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0, 0);
		assertThat(point0).isMax(49, 99, 99);
		assertThat(point0).isXYSupportAt(99, 99);
		assertThat(point0).isYZSupportAt(99, 99);
		assertThat(point0).isXZSupportAt(99, 99);
		
		SimplePoint3D point1 = ep.get(1);
		assertThat(point1).isMin(0, 0, 0);
		assertThat(point1).isMax(99, 49, 99);
		assertThat(point1).isXYSupportAt(99, 99);
		assertThat(point1).isYZSupportAt(99, 99);
		assertThat(point1).isXZSupportAt(99, 99);
		
		// TOP
		assertThat(ep.get(2)).isMin(0, 0, 5);
		assertThat(ep.get(2)).isMax(99, 99, 99);
		
		// yy
		assertThat(ep.get(3)).isMin(0, 55, 0);
		assertThat(ep.get(3)).isMax(99, 99, 99);
	}


	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInMiddleAir(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(50, 50, 5, 54, 54, 9));
		assertThat(ep.getAll()).hasSize(6); // i.e. not below

		// y
		// |
		// |---------------------|
		// |                     |
		// |       |-----|       | 54
		// |       |     |       |
		// |       |-----|       | 50
		// |                     |
		// |---------------------|--- x
		//        50    54
		// Two extra parts
		//
		// y
		// |
		// |--------
		// |       |
		// |       |
		// |   0   |
		// |       |
		// |       |
		// |-------|--- x
		//
		// y
		// |
		// |---------------------|
		// |         1           |
		// |---------------------|--- x
		//
		// and xx, yy, zz components
		
		SimplePoint3D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0, 0);
		assertThat(point0).isMax(49, 99, 99);
		assertThat(point0).isXYSupportAt(99, 99);
		assertThat(point0).isYZSupportAt(99, 99);
		assertThat(point0).isXZSupportAt(99, 99);
		
		SimplePoint3D point1 = ep.get(1);
		assertThat(point1).isMin(0, 0, 0);
		assertThat(point1).isMax(99, 49, 99);
		assertThat(point1).isXYSupportAt(99, 99);
		assertThat(point1).isYZSupportAt(99, 99);
		assertThat(point1).isXZSupportAt(99, 99);

		// copy "regular" tests for a placement size 55x55x4
		// BOTTOM
		assertThat(ep.get(2)).isMin(0, 0, 0);
		assertThat(ep.get(2)).isMax(99, 99, 4);
		
		// copy "regular" tests for a placement size 55x55x4
		// TOP
		assertThat(ep.get(3)).isMin(0, 0, 10);
		assertThat(ep.get(3)).isMax(99, 99, 99);
		
		// xy support is lost
		assertThat(ep.get(3)).isNoXYSupportAt(10, 10);
		assertThat(ep.get(3)).isNoXYSupportAt(51, 51);
		assertThat(ep.get(3)).isYZSupportAt(99, 99);
		assertThat(ep.get(3)).isXZSupportAt(99, 99);

		// y
		// |        
		// |---------------------|
		// |          3          |
		// *-------|═════|-------| <- double lined piece of support does not count
		// |       |     |
		// |       |-----| 
		// |              
		// |------------------------ x
		// 
		
		assertThat(ep.get(4)).isMin(0, 55, 0);
		assertThat(ep.get(4)).isMax(99, 99, 99);
		assertThat(ep.get(4)).isXYSupportAt(99, 99);
		assertThat(ep.get(4)).isYZSupportAt(99, 99);
		
		// xz support is lost
		assertThat(ep.get(4)).isNoXZSupportAt(9, 9);
		assertThat(ep.get(4)).isNoXZSupportAt(52, 3);

		// y
		// |
		// |             |-------|
		// |             |       |
		// |       |-----║       | 
		// |       |     ║   4   | double lined piece of support does not count
		// |       |-----║       | 
		// |             |       |
		// |-------------*-------|--- x
		// 
		
		assertThat(ep.get(5)).isMin(55, 0, 0);
		assertThat(ep.get(5)).isMax(99, 99, 99);
		assertThat(ep.get(5)).isXYSupportAt(99, 99);
		assertThat(ep.get(5)).isXZSupportAt(99, 99);

		// yz support is lost
		assertThat(ep.get(5)).isNoYZSupportAt(9, 9);
		assertThat(ep.get(5)).isNoYZSupportAt(52, 3);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneCorner(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(0, 50, 0, 54, 99, 4));
		assertThat(ep.getAll()).hasSize(3); // i.e. not below
		
		// y
		// |
		// |-------|-----------| 99
		// |       |           |
		// |       |           |
		// |-------|           | 50
		// |                   |
		// |                   |
		// |-------------------|--- x
		//        54
		// y
		// |
		// |
		// |
		// |
		// |---------------------| 50
		// |         0           |
		// |---------------------|--- x
		//
		
		SimplePoint3D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0, 0);
		assertThat(point0).isMax(99, 49, 99);
		assertThat(point0).isXYSupportAt(99, 99);
		assertThat(point0).isYZSupportAt(99, 99);
		assertThat(point0).isXZSupportAt(99, 99);

		// xy support is lost
		// TOP
		assertThat(ep.get(1)).isNoXYSupportAt(10, 10);
		assertThat(ep.get(1)).isNoXYSupportAt(51, 0);
		assertThat(ep.get(1)).isYZSupportAt(99, 99);
		assertThat(ep.get(1)).isXZSupportAt(99, 99);
	
		// y
		// |
		// |       |-----------|
		// |       |           |
		// |       |           |
		// |       |    2      | 50
		// |       |           |
		// |       |           |
		// |-------|-----------|--- x
		//        54
		
		assertThat(ep.get(2)).isMin(55, 0, 0);
		assertThat(ep.get(2)).isMax(99, 99, 99);
		assertThat(ep.get(2)).isXYSupportAt(99, 99);
		assertThat(ep.get(2)).isNoYZSupportAt(99, 99);
		
		// xz support is kept
		assertThat(ep.get(2)).isXZSupportAt(55, 1);
		assertThat(ep.get(2)).isXZSupportAt(99, 1);
	}


	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testOffsetInXYPlaneMiddle(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(50, 50, 0, 54, 54, 4));
		assertThat(ep.getAll()).hasSize(5); // i.e. not below
		
		// y
		// |
		// |---------------------|
		// |                     |
		// |       |-----|       | 54
		// |       |     |       |
		// |       |-----|       | 50
		// |                     |
		// |---------------------|--- x
		//        50    54
		// Two extra parts
		//
		// y
		// |
		// |--------
		// |       |
		// |       |
		// |   0   |
		// |       |
		// |       |
		// |-------|--- x
		//
		// y
		// |
		// |---------------------|
		// |         1           |
		// |---------------------|--- x
		//
		// and xx, yy, zz components
		
		SimplePoint3D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0, 0);
		assertThat(point0).isMax(49, 99, 99);
		assertThat(point0).isXYSupportAt(99, 99);
		assertThat(point0).isYZSupportAt(99, 99);
		assertThat(point0).isXZSupportAt(99, 99);
		
		SimplePoint3D point1 = ep.get(1);
		assertThat(point1).isMin(0, 0, 0);
		assertThat(point1).isMax(99, 49, 99);
		assertThat(point1).isXYSupportAt(99, 99);
		assertThat(point1).isYZSupportAt(99, 99);
		assertThat(point1).isXZSupportAt(99, 99);

		// copy "regular" tests for a placement size 55x55x4
		// TOP
		assertThat(ep.get(2)).isMin(0, 0, 5);
		assertThat(ep.get(2)).isMax(99, 99, 99);
		
		// xy support is lost
		assertThat(ep.get(2)).isNoXYSupportAt(10, 10);
		assertThat(ep.get(2)).isNoXYSupportAt(51, 51);
		assertThat(ep.get(2)).isYZSupportAt(99, 99);
		assertThat(ep.get(2)).isXZSupportAt(99, 99);

		// y
		// |        
		// |---------------------|
		// |          3          |
		// *-------|═════|-------| <- double lined piece of support does not count
		// |       |     |
		// |       |-----| 
		// |              
		// |------------------------ x
		// 
		
		assertThat(ep.get(3)).isMin(0, 55, 0);
		assertThat(ep.get(3)).isMax(99, 99, 99);
		assertThat(ep.get(3)).isXYSupportAt(99, 99);
		assertThat(ep.get(3)).isYZSupportAt(99, 99);
		
		// xz support is lost
		assertThat(ep.get(3)).isNoXZSupportAt(9, 9);
		assertThat(ep.get(3)).isNoXZSupportAt(52, 3);

		// y
		// |
		// |             |-------|
		// |             |       |
		// |       |-----║       | 
		// |       |     ║   4   | double lined piece of support does not count
		// |       |-----║       | 
		// |             |       |
		// |-------------*-------|--- x
		// 
		
		assertThat(ep.get(4)).isMin(55, 0, 0);
		assertThat(ep.get(4)).isMax(99, 99, 99);
		assertThat(ep.get(4)).isXYSupportAt(99, 99);
		assertThat(ep.get(4)).isXZSupportAt(99, 99);

		// yz support is lost
		assertThat(ep.get(4)).isNoYZSupportAt(9, 9);
		assertThat(ep.get(4)).isNoYZSupportAt(52, 3);
	}


	/**
	 * Placements refer to points by index, so the indexes must follow when points are removed.
	 */
	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	public void testIndexesFollowWhenPointsAreRemoved(boolean copy) {
		DefaultPointCalculator3D ep = new DefaultPointCalculator3D(copy, 16);
		ep.clearToSize(10, 10, 10);
		ep.add(0, createStackPlacement(0, 0, 0, 4, 4, 4));
		assertThat(ep.getAll()).hasSize(3);

		ep.remove(0);

		assertThat(ep.getAll()).hasSize(2);
		assertIndexes(ep);
	}

	private static void assertIndexes(DefaultPointCalculator3D ep) {
		for (int i = 0; i < ep.size(); i++) {
			assertThat(ep.get(i).getIndex()).isEqualTo(i);
		}
	}

	/**
	 * A point which a placement cuts in place (the points are not copied, as in the plain and largest area fit first packagers) is removed if it
	 * is now within a point before it, also the point just before it. The points are sorted by x, so that is where a point which is cut down to
	 * (or within) its neighbour usually is.
	 * <p>
	 * Box A (x 2..6, y 6..7, z 0..3) leaves point 1 in front of it (0,0,0 - 8,5,4) and point 2 on top of it (0,0,4 - 8,12,4). Box B (x 0..1,
	 * y 6..7, z 1..4) is beside A and reaches the top of the container, so it cuts point 2 to y 0..5: 0,0,4 - 8,5,4, which is within point 1.
	 * When the points are copied, the cut copy is removed, so both get the same free points. The figures show the container from the side, after
	 * A and after B, with the free points at their minimum corners.
	 */
	@Test
	public void testPointCutWithinThePreviousPointIsRemoved() {
		DefaultPointCalculator3D inPlace = new DefaultPointCalculator3D(false, 16);
		DefaultPointCalculator3D copying = new DefaultPointCalculator3D(true, 16);
		inPlace.clearToSize(9, 13, 5);
		copying.clearToSize(9, 13, 5);

		inPlace.add(0, createStackPlacement(2, 6, 0, 6, 7, 3));
		copying.add(0, createStackPlacement(2, 6, 0, 6, 7, 3));

		// <figure>
		// z
		// 4 .....................................................
		//   .2                                                  .
		// 3 .                       ┌───────┐                   .
		//   .                       │       │                   .
		//   .                       │       │                   .
		//   .                       │       │                   .
		//   .                       │   A   │                   .
		//   .                       │       │                   .
		//   .                       │       │                   .
		//   .0,1,4                  │       │3                  .
		// 0 ........................└───────┘....................
		//   0                       6       7                   12   y
		// </figure>
		FigureRecorder.record(sideView(inPlace));

		assertThat(inPlace.get(1)).isMin(0, 0, 0);
		assertThat(inPlace.get(1)).isMax(8, 5, 4);
		assertThat(inPlace.get(2)).isMin(0, 0, 4);
		assertThat(inPlace.get(2)).isMax(8, 12, 4);

		inPlace.add(0, createStackPlacement(0, 6, 1, 1, 7, 4));
		copying.add(0, createStackPlacement(0, 6, 1, 1, 7, 4));

		// <figure>
		// z
		// 4 ........................┌───────┐....................
		//   .5                      │   B   │                   .
		// 3 .                       ├───────┤                   .
		//   .                       │       │                   .
		//   .                       │       │                   .
		//   .                       │       │                   .
		//   .                       │   A   │                   .
		//   .                       │       │                   .
		// 1 .                       │       │                   .
		//   .0,1,2,6                │       │3,4                .
		// 0 ........................└───────┘....................
		//   0                       6       7                   12   y
		// </figure>
		FigureRecorder.record(sideView(inPlace));

		assertThat(describe(inPlace)).noneMatch(p -> p.startsWith("0,0,4 - 8,5,4 "));
		assertThat(describe(inPlace)).isEqualTo(describe(copying));
	}

	/**
	 * @return the view from the side (y and z) of the 9 x 13 x 5 container, with the boxes and the free points
	 */
	private static Figure sideView(DefaultPointCalculator3D ep) {
		return ContainerAsciiArt.newBuilder()
				.withPlacements(ep.getPlacements(), 9, 13, 5)
				.withPoints(ep.getAll())
				.withInclusiveCoordinates(true)
				.withContainerOutline(true)
				.build()
				.side();
	}

	/**
	 * @return one line per point: the coordinates, then S or - for whether the whole xy, xz and yz planes of the point are supported
	 */
	private static List<String> describe(DefaultPointCalculator3D ep) {
		List<String> points = new ArrayList<>();
		for (int i = 0; i < ep.size(); i++) {
			SimplePoint3D p = ep.get(i);
			points.add(p.getMinX() + "," + p.getMinY() + "," + p.getMinZ() + " - " + p.getMaxX() + "," + p.getMaxY() + "," + p.getMaxZ() + " "
					+ (p.isSupportedXYPlane(p.getMaxX(), p.getMaxY()) ? "S" : "-") + (p.isSupportedXZPlane(p.getMaxX(), p.getMaxZ()) ? "S" : "-")
					+ (p.isSupportedYZPlane(p.getMaxY(), p.getMaxZ()) ? "S" : "-"));
		}
		return points;
	}
}
