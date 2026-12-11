package com.github.skjolber.packing.points2d;

import static com.github.skjolber.packing.points2d.assertj.SimplePoint2DAssert.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.BoxItem;
import com.github.skjolber.packing.api.BoxStackValue;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.api.point.Point;
import com.github.skjolber.packing.ep.points2d.DefaultPoint2D;
import com.github.skjolber.packing.ep.points2d.DefaultXYSupportPoint2D;
import com.github.skjolber.packing.ep.points2d.DefaultPointCalculator2D;
import com.github.skjolber.packing.ep.points2d.Point2D;
import com.github.skjolber.packing.ep.points2d.SimplePoint2D;
import com.github.skjolber.packing.ep.points2d.XSupportPoint2D;
import com.github.skjolber.packing.ep.points2d.YSupportPoint2D;
import com.github.skjolber.packing.points.ValidatingPointCalculator2D;

public class DefaultPointCalculator2DTest {

	private Placement createStackPlacement(int x, int y, int endX, int endY) {
		return createStackPlacement(x, y, 0, endX, endY, 0);
	}
	
	private Placement createStackPlacement(int x, int y, int z, int endX, int endY, int endZ) {
		BoxStackValue stackValue = new BoxStackValue(endX + 1 - x, endY + 1 - y, 1, null, -1);
		
		Box box = Box.newBuilder().withSize(endX + 1 - x, endY + 1 - y, 1).withWeight(0).build();
		stackValue.setBox(box);
		
		BoxItem boxItem = new BoxItem(box, 1);
		
		return new Placement(stackValue, new DefaultPoint2D(x, y, z, 0, 0, 0));
	}
	
	@Test
	public void testSinglePoint() {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 10, 10));
		assertThat(ep.getAll()).hasSize(2);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(11);
		assertThat(ep.get(0)).isMax(99, 99);
		assertThat(ep.get(0)).isMaxXSupport(10);
		assertThat(ep.get(0)).isMaxYSupport(99);

		assertThat(ep.get(1).getMinX()).isEqualTo(11);
		assertThat(ep.get(1).getMinY()).isEqualTo(0);
		assertThat(ep.get(1)).isMax(99, 99);
		assertThat(ep.get(1)).isMaxXSupport(99);
		assertThat(ep.get(1)).isMaxYSupport(10);
	}

	@Test
	public void testSinglePointCornerCase() {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 0, 0));
		assertThat(ep.getAll()).hasSize(2);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(1);
		assertThat(ep.get(0)).isMax(99, 99);
		assertThat(ep.get(0)).isMaxXSupport(0);
		assertThat(ep.get(0)).isMaxYSupport(99);

		assertThat(ep.get(1).getMinX()).isEqualTo(1);
		assertThat(ep.get(1).getMinY()).isEqualTo(0);
		assertThat(ep.get(1)).isMax(99, 99);
		assertThat(ep.get(1)).isMaxXSupport(99);
		assertThat(ep.get(1)).isMaxYSupport(0);
	}

	@Test
	public void testSinglePointCoveringAllX() {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 99, 10));
		assertThat(ep.getAll()).hasSize(1);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(11);
	}

	@Test
	public void testSinglePointCoveringAllY() {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 10, 99));
		assertThat(ep.getAll()).hasSize(1);

		assertThat(ep.get(0).getMinX()).isEqualTo(11);
		assertThat(ep.get(0).getMinY()).isEqualTo(0);
	}

	@Test
	public void testSinglePointCoveringWholeContainer() {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 99, 99));
		assertThat(ep.getAll()).hasSize(0);
	}

	@Test
	public void testStackInXDirection() {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 9, 49));

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(50);

		assertThat(ep.get(1).getMinX()).isEqualTo(10);
		assertThat(ep.get(1).getMinY()).isEqualTo(0);

		ep.add(1, createStackPlacement(10, 0, 19, 24));

		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(50);
		assertThat(ep.get(0)).isMax(99, 99);
		assertThat(ep.get(0)).isMaxXSupport(9);
		assertThat(ep.get(0)).isMaxYSupport(99);

		assertThat(ep.get(1).getMinX()).isEqualTo(10);
		assertThat(ep.get(1).getMinY()).isEqualTo(25);
		assertThat(ep.get(1)).isMax(99, 99);
		assertThat(ep.get(1)).isMaxXSupport(19);
		assertThat(ep.get(1)).isMaxYSupport(49);

		assertThat(ep.get(2).getMinX()).isEqualTo(20);
		assertThat(ep.get(2).getMinY()).isEqualTo(0);
		assertThat(ep.get(2)).isMax(99, 99);
		assertThat(ep.get(2)).isMaxXSupport(99);
		assertThat(ep.get(2)).isMaxYSupport(24);

	}

	@Test
	public void testStackInYDirection() {

		//      |
		//      |
		//   74 |--|
		//      |  |
		//      |  |
		//   49 |-----|
		//      |     |
		//      |     |
		//      |     |   
		//      ------------
		//         4  9   

		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 9, 49));

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(50);

		assertThat(ep.get(1).getMinX()).isEqualTo(10);
		assertThat(ep.get(1).getMinY()).isEqualTo(0);

		ep.add(0, createStackPlacement(0, 50, 4, 74));

		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(75);
		assertThat(ep.get(0)).isMax(99, 99);

		assertThat(ep.get(1).getMinX()).isEqualTo(5);
		assertThat(ep.get(1).getMinY()).isEqualTo(50);
		assertThat(ep.get(1)).isMax(99, 99);

		assertThat(ep.get(2).getMinX()).isEqualTo(10);
		assertThat(ep.get(2).getMinY()).isEqualTo(0);
		assertThat(ep.get(2)).isMax(99, 99);

	}

	@Test
	public void testStackEqualItemsInXDirection() throws InterruptedException {

		//
		//      |   
		//      |   
		//    9 |---|----|
		//      |   |    |
		//      |   |    |
		//      -------------
		//          9   19

		ValidatingPointCalculator2D ep = new ValidatingPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 9, 9));

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(10);

		assertThat(ep.get(1).getMinX()).isEqualTo(10);
		assertThat(ep.get(1).getMinY()).isEqualTo(0);
		assertThat(ep.getAll()).hasSize(2);

		ep.add(1, createStackPlacement(10, 0, 19, 9));

		assertThat(ep.getAll()).hasSize(2);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(10);
		assertThat(ep.get(0)).isMax(99, 99);
		assertThat(ep.get(0)).isMaxXSupport(9); // XXX support is not extended to 19
		assertThat(ep.get(0)).isMaxYSupport(99);

		assertThat(ep.get(1).getMinX()).isEqualTo(20);
		assertThat(ep.get(1).getMinY()).isEqualTo(0);
		assertThat(ep.get(1)).isMax(99, 99);
		assertThat(ep.get(1)).isMaxXSupport(99);
		assertThat(ep.get(1)).isMaxYSupport(9);

	}

	@Test
	public void testStackEqualItemsInYDirection() throws InterruptedException {

		//
		//      |   
		//      |   
		//   19 |---|
		//      |   |
		//      |   |
		//    9 |---|
		//      |   |
		//      |   |
		//      ----------
		//          9 

		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 9, 9));

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(10);

		assertThat(ep.get(1).getMinX()).isEqualTo(10);
		assertThat(ep.get(1).getMinY()).isEqualTo(0);

		ep.add(0, createStackPlacement(0, 10, 9, 19));

		assertThat(ep.getAll()).hasSize(2);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(20);
		assertThat(ep.get(0)).isMax(99, 99);
		assertThat(ep.get(0)).isMaxXSupport(9);
		assertThat(ep.get(0)).isMaxYSupport(99);

		assertThat(ep.get(1).getMinX()).isEqualTo(10);
		assertThat(ep.get(1).getMinY()).isEqualTo(0);
		assertThat(ep.get(1)).isMax(99, 99);
		assertThat(ep.get(1)).isMaxXSupport(99);
		assertThat(ep.get(1)).isMaxYSupport(9); // XXX support is not extended to 19
	}

	@Test
	public void testStackHigherItemsInXDirection() throws InterruptedException {

		//
		//      |
		//      |
		//   19 |   |---|
		//      |   |   |
		//    9 |---|   |
		//      |   |   |
		//      |   |   |
		//      -------------
		//          9   19

		ValidatingPointCalculator2D ep = new ValidatingPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 9, 9));

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(10);

		assertThat(ep.get(1).getMinX()).isEqualTo(10);
		assertThat(ep.get(1).getMinY()).isEqualTo(0);

		ep.add(1, createStackPlacement(10, 0, 19, 19));

		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(10);
		assertThat(ep.get(0).getMaxY()).isEqualTo(99);
		assertThat(ep.get(0).getMaxX()).isEqualTo(9);
		assertThat(ep.get(0)).isMaxXSupport(9);
		assertThat(ep.get(0)).isMaxYSupport(99);

		assertThat(ep.get(1).getMinX()).isEqualTo(0);
		assertThat(ep.get(1).getMinY()).isEqualTo(20);
		assertThat(ep.get(1)).isMaxYSupport(99);
		assertThat(ep.get(1)).isXSupport(10);
		assertThat(ep.get(1)).isNoXSupport(0);

		assertThat(ep.get(2).getMinX()).isEqualTo(20);
		assertThat(ep.get(2).getMinY()).isEqualTo(0);
		assertThat(ep.get(2)).isMaxXSupport(99);
		assertThat(ep.get(2)).isMaxYSupport(19);
	}

	@Test
	public void testStackWiderItemsInYDirection() throws InterruptedException {

		//
		//      |
		//   19 |-------|
		//      |       |
		//      |       |
		//    9 |-------|
		//      |   |    
		//      |   |    
		//      |   |    
		//      -------------
		//          9   19

		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 9, 9));

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(10);

		assertThat(ep.get(1).getMinX()).isEqualTo(10);
		assertThat(ep.get(1).getMinY()).isEqualTo(0);

		assertThat(ep.getAll()).hasSize(2);

		ep.add(0, createStackPlacement(0, 10, 19, 19));

		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(20);
		assertThat(ep.get(0)).isMaxXSupport(19);
		assertThat(ep.get(0)).isMaxYSupport(99);

		assertThat(ep.get(1).getMinX()).isEqualTo(10);
		assertThat(ep.get(1).getMinY()).isEqualTo(0);
		assertThat(ep.get(1).getMaxX()).isEqualTo(99);
		assertThat(ep.get(1).getMaxY()).isEqualTo(9);
		assertThat(ep.get(1)).isMaxXSupport(99);
		assertThat(ep.get(1)).isMaxYSupport(9);

		assertThat(ep.get(2).getMinX()).isEqualTo(20);
		assertThat(ep.get(2).getMinY()).isEqualTo(0);
		assertThat(ep.get(2)).isNoYSupport(0);
		assertThat(ep.get(2)).isYSupport(10);
		assertThat(ep.get(2)).isMaxXSupport(99);
		assertThat(ep.get(2)).isMax(99, 99);
	}

	@Test
	public void testSwallowedInXDirection1() throws InterruptedException {
		ValidatingPointCalculator2D ep = new ValidatingPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 9, 9));
		ep.add(1, createStackPlacement(10, 0, 19, 19));

		//    |
		//    |
		//    |    
		// 20 x          |-------|
		//    |          |       |
		//    |          |       |
		// 10 x----------|       | 
		//    |          |       |
		//    |          |       |
		//    |----------|-------x---------
		//              10       20 
		assertThat(ep.getAll()).hasSize(3);

		ep.add(0, createStackPlacement(0, 10, 4, 24));

		//    |
		// 25 x---|
		//    |   |
		// 20 |   x      |-------|
		//    |   |      |       |
		//    |   |      |       |
		// 10 |---x------|       | 
		//    |          |       |
		//    |          |       |
		//    |----------|-------x---------
		//        5     10       20 

		assertThat(ep.get(0)).isMin(0, 25);
		assertThat(ep.get(0).getMaxX()).isEqualTo(99);
		assertThat(ep.get(0).getMaxY()).isEqualTo(99);
		assertThat(ep.get(0)).isMaxXSupport(4);
		assertThat(ep.get(0)).isMaxYSupport(99);

		assertThat(ep.get(1)).isMin(5, 10);
		assertThat(ep.get(1).getMaxX()).isEqualTo(9);
		assertThat(ep.get(1).getMaxY()).isEqualTo(99);
		assertThat(ep.get(1)).isMaxXSupport(9);
		assertThat(ep.get(1)).isMaxYSupport(24);

		assertThat(ep.get(2)).isMin(5, 20);
		assertThat(ep.get(2).getMaxX()).isEqualTo(99);
		assertThat(ep.get(2).getMaxY()).isEqualTo(99);

		assertThat(ep.get(3)).isMin(20, 0);
		assertThat(ep.get(3).getMaxX()).isEqualTo(99);
		assertThat(ep.get(3).getMaxY()).isEqualTo(99);

		assertThat(ep.getAll()).hasSize(4);
	}

	@Test
	public void testSwallowedInXDirection2() throws InterruptedException {
		ValidatingPointCalculator2D ep = new ValidatingPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 9, 9));
		ep.add(1, createStackPlacement(10, 0, 19, 19));

		//    |
		//    |
		//    |    
		// 20 x          |-------|
		//    |          |       |
		//    |          |       |
		// 10 x----------|       | 
		//    |          |       |
		//    |          |       |
		//    |----------|-------x---------
		//              10       20
		//
		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0)).isMin(0, 10);
		assertThat(ep.get(1)).isMin(0, 20);
		assertThat(ep.get(2)).isMin(20, 0);

		ep.add(2, createStackPlacement(20, 0, 24, 24));

		//    |
		//    |
		// 25 x                  |----|
		//    |                  |    |
		// 20 x          |-------|    |
		//    |          |       |    |
		//    |          |       |    |
		// 10 x----------|       |    |
		//    |          |       |    |
		//    |          |       |    |
		//    |----------|-------|----x----
		//              10       20   25
		//

		assertThat(ep.getAll()).hasSize(4);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(10);
		assertThat(ep.get(0)).isMax(9, 99);

		assertThat(ep.get(1).getMinX()).isEqualTo(0);
		assertThat(ep.get(1).getMinY()).isEqualTo(20);
		assertThat(ep.get(1)).isMax(19, 99);
		assertThat(ep.get(1)).isNoXSupport(0);
		assertThat(ep.get(1)).isXSupport(19);
		assertThat(ep.get(1)).isMaxYSupport(99);

		assertThat(ep.get(2).getMinX()).isEqualTo(0);
		assertThat(ep.get(2).getMinY()).isEqualTo(25);
		assertThat(ep.get(2)).isMax(99, 99);
		assertThat(ep.get(2)).isNoXSupport(0);
		assertThat(ep.get(2)).isXSupport(24);
		assertThat(ep.get(2)).isMaxYSupport(99);

		assertThat(ep.get(3).getMinX()).isEqualTo(25);
		assertThat(ep.get(3).getMinY()).isEqualTo(0);
		assertThat(ep.get(3)).isMax(99, 99);

		ep.add(0, createStackPlacement(0, 10, 4, 29));

		//    |
		//    |
		//    x----|
		//    |    |
		//    |    x             |----|
		//    |    |             |    |
		// 20 |    x     |-------|    |
		//    |    |     |       |    |
		//    |    |     |       |    |
		// 10 |----x-----|       |    |
		//    |          |       |    |
		//    |          |       |    |
		//    |----------|-------|----x----
		//              10       20
		//

		assertThat(ep.getAll()).hasSize(5);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(30);
		assertThat(ep.get(0)).isMax(99, 99);

		assertThat(ep.get(1).getMinX()).isEqualTo(5);
		assertThat(ep.get(1).getMinY()).isEqualTo(10);
		assertThat(ep.get(1)).isXSupport(9);
		assertThat(ep.get(1)).isMaxYSupport(29);

		assertThat(ep.get(2).getMinX()).isEqualTo(5);
		assertThat(ep.get(2).getMinY()).isEqualTo(20);
		assertThat(ep.get(2)).isNoXSupport(0);
		assertThat(ep.get(2)).isXSupport(19);
		assertThat(ep.get(2)).isMaxYSupport(29);

		assertThat(ep.get(3).getMinX()).isEqualTo(5);
		assertThat(ep.get(3).getMinY()).isEqualTo(25);
		assertThat(ep.get(3)).isMax(99, 99);
		assertThat(ep.get(3)).isNoXSupport(0);
		assertThat(ep.get(3)).isXSupport(24);
		assertThat(ep.get(3)).isMaxYSupport(29);

		assertThat(ep.get(4)).isMin(25, 0);
		assertThat(ep.get(4)).isMax(99, 99);
	}

	@Test
	public void testSwallowedInYDirection1() throws InterruptedException {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 9, 9));
		ep.add(0, createStackPlacement(0, 10, 19, 19));

		//    |
		// 20 x------------------|
		//    |                  |
		//    |                  |
		//    |                  |
		// 10 |------------------| 
		//    |          |       
		//    |          |       
		//    |          |
		//    |          |           
		//    |----------x-------x---------
		//              10       20 

		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0)).isMin(0, 20);
		assertThat(ep.get(0)).isMaxXSupport(19);
		assertThat(ep.get(0)).isMaxYSupport(99);

		assertThat(ep.get(1)).isMin(10, 0);
		assertThat(ep.get(1)).isMaxXSupport(99);
		assertThat(ep.get(1)).isMaxYSupport(9);

		assertThat(ep.get(2)).isMin(20, 0);
		assertThat(ep.get(2)).isMaxXSupport(99);
		assertThat(ep.get(2)).isNoYSupport(0);
		assertThat(ep.get(2)).isYSupport(19);

		ep.add(1, createStackPlacement(10, 0, 24, 4));

		//    |
		// 20 x------------------|
		//    |                  |
		//    |                  |
		//    |                  |
		// 10 |------------------| 
		//    |          |       
		//    |          |       
		//  5 |          x-------x---|
		//    |          |           |
		//    |----------|-----------x-----
		//             10       20   25

		assertThat(ep.getAll()).hasSize(4);

		assertThat(ep.get(0)).isMin(0, 20);
		assertThat(ep.get(0)).isMax(99, 99);
		assertThat(ep.get(0)).isMaxXSupport(19);
		assertThat(ep.get(0)).isMaxYSupport(99);

		assertThat(ep.get(1)).isMin(10, 5);
		assertThat(ep.get(1)).isMax(99, 9);
		assertThat(ep.get(1)).isXSupport(24);
		assertThat(ep.get(1)).isMaxYSupport(9);

		assertThat(ep.get(2)).isMin(20, 5);
		assertThat(ep.get(2)).isMax(99, 99);
		assertThat(ep.get(2)).isXSupport(24);
		assertThat(ep.get(2)).isNoYSupport(0);
		assertThat(ep.get(2)).isYSupport(19);

		assertThat(ep.get(3)).isMin(25, 0);
		assertThat(ep.get(3)).isMax(99, 99);
		assertThat(ep.get(3)).isMaxXSupport(99);
		assertThat(ep.get(3)).isMaxYSupport(4);

		assertThat(ep.getAll()).hasSize(4);
	}

	@Test
	public void testSwallowedInYDirection2() throws InterruptedException {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(100, 100, 0);
		ep.add(0, createStackPlacement(0, 0, 9, 9));
		ep.add(0, createStackPlacement(0, 10, 19, 19));

		//    |
		// 20 x------------------|
		//    |                  |
		//    |                  |
		//    |                  |
		// 10 |------------------| 
		//    |          |       
		//    |          |       
		//    |          |
		//    |          |           
		//    |----------x-------x---------
		//              10       20 

		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(20);
		assertThat(ep.get(1).getMinX()).isEqualTo(10);
		assertThat(ep.get(1).getMinY()).isEqualTo(0);
		assertThat(ep.get(2).getMinX()).isEqualTo(20);
		assertThat(ep.get(2).getMinY()).isEqualTo(0);

		ep.add(0, createStackPlacement(0, 20, 24, 24));

		//    |
		//    x-----------------------|
		//    |                       |
		// 20 |------------------|----|
		//    |                  |
		//    |                  |
		//    |                  |
		// 10 |------------------| 
		//    |          |       
		//    |          |       
		//    |          |
		//    |          |           
		//    |----------x-------x----x-----
		//              10       20   25

		assertThat(ep.getAll()).hasSize(4);
		assertThat(ep.get(0)).isMin(0, 25);
		assertThat(ep.get(0)).isMax(99, 99);
		assertThat(ep.get(0)).isSupport(24, 99);

		assertThat(ep.get(1).getMinX()).isEqualTo(10);
		assertThat(ep.get(1).getMinY()).isEqualTo(0);
		assertThat(ep.get(1)).isSupport(99, 9);

		assertThat(ep.get(2).getMinX()).isEqualTo(20);
		assertThat(ep.get(2).getMinY()).isEqualTo(0);
		assertThat(ep.get(2)).isMaxXSupport(99);
		assertThat(ep.get(2)).isYSupport(19);
		assertThat(ep.get(2)).isNoYSupport(0);

		assertThat(ep.get(3).getMinX()).isEqualTo(25);
		assertThat(ep.get(3).getMinY()).isEqualTo(0);
		assertThat(ep.get(3)).isMax(99, 99);
		assertThat(ep.get(3)).isMaxXSupport(99);
		assertThat(ep.get(3)).isNoYSupport(0);
		assertThat(ep.get(3)).isYSupport(24);

		ep.add(1, createStackPlacement(10, 0, 29, 4));

		//    |
		//    x-----------------------|
		//    |                       |
		// 20 |------------------|----|
		//    |                  |
		//    |                  |
		//    |                  |
		// 10 |------------------| 
		//    |          |       
		//    |          |       
		//  5 |          x-------x----x---|
		//    |          |                | 
		//    |----------|----------------x----
		//             10       20   25   30

		assertThat(ep.getAll()).hasSize(5);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(25);
		assertThat(ep.get(1).getMinX()).isEqualTo(10);
		assertThat(ep.get(1).getMinY()).isEqualTo(5);
		assertThat(ep.get(2).getMinX()).isEqualTo(20);
		assertThat(ep.get(2).getMinY()).isEqualTo(5);
		assertThat(ep.get(3).getMinX()).isEqualTo(25);
		assertThat(ep.get(3).getMinY()).isEqualTo(5);
		assertThat(ep.get(4).getMinX()).isEqualTo(30);
		assertThat(ep.get(4).getMinY()).isEqualTo(0);
	}

	@Test
	public void testStacking() {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(3, 2, 0);
		ep.add(0, createStackPlacement(0, 0, 0, 1));

		assertThat(ep.getAll()).hasSize(1);

		assertThat(ep.get(0).getMinX()).isEqualTo(1);
		assertThat(ep.get(0).getMinY()).isEqualTo(0);

		ep.add(0, createStackPlacement(1, 0, 1, 1));

		assertThat(ep.getAll()).hasSize(1);

		assertThat(ep.get(0).getMinX()).isEqualTo(2);
		assertThat(ep.get(0).getMinY()).isEqualTo(0);

		ep.add(0, createStackPlacement(2, 0, 2, 1));

		assertThat(ep.getAll()).hasSize(0);
	}

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	public void testFloatingX(boolean b) {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(b, 16);
		ep.clearToSize(1000, 1000, 0);
		ep.add(0, createStackPlacement(0, 0, 49, 99));
		assertThat(ep.get(0)).isInstanceOf(DefaultXYSupportPoint2D.class);

		ep.add(1, createStackPlacement(50, 0, 99, 49));
		assertThat(ep.get(0)).isInstanceOf(DefaultXYSupportPoint2D.class);
		assertThat(ep.get(1)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(100);

		assertThat(ep.get(1).getMinX()).isEqualTo(50);
		assertThat(ep.get(1).getMinY()).isEqualTo(50);

		assertThat(ep.get(2).getMinX()).isEqualTo(100);
		assertThat(ep.get(2).getMinY()).isEqualTo(0);

		for (Point point : ep.getAll()) {
			assertThat(point.getMaxX()).isEqualTo(999);
			assertThat(point.getMaxY()).isEqualTo(999);
		}

		ep.add(1, createStackPlacement(50, 50, 149, 149));

		//    |           
		//    |           
		// 150x          |--------------------|
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    | 
		// 100x----------|                    |
		//    |          |                    |       
		//    |          |                    |
		//    |          |                    |
		//    |          |                    |
		// 50 |          |--------------------|
		//    |          |         |
		//    |          |         |
		//    |          |         |
		//    |          |         |
		//    |          |         |       
		//    |----------|---------x----------x----------
		//               50       100        150
		assertThat(ep.getAll()).hasSize(4);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(100);
		assertThat(ep.get(0)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(1).getMinX()).isEqualTo(0);
		assertThat(ep.get(1).getMinY()).isEqualTo(150);
		assertThat(ep.get(1)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(2).getMinX()).isEqualTo(100);
		assertThat(ep.get(2).getMinY()).isEqualTo(0);
		assertThat(ep.get(2)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(3).getMinX()).isEqualTo(150);
		assertThat(ep.get(3).getMinY()).isEqualTo(0);
		assertThat(ep.get(3)).isInstanceOf(DefaultXYSupportPoint2D.class);

		ep.add(3, createStackPlacement(150, 0, 169, 19));

		//    |           
		//    |           
		// 150x          |--------------------|
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    | 
		// 100x----------|                    |
		//    |          |                    |       
		//    |          |                    |
		//    |          |                    |
		//    |          |                    |
		// 50 |          |--------------------|
		//    |          |         |
		//    |          |         |
		//    |          |         |
		// 20 |          |         x          x-----|      
		//    |          |         |          |     |
		//    |----------|---------x----------|-----x----------------------
		//               50       100        150   170

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(100);
		assertThat(ep.get(0)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(1).getMinX()).isEqualTo(0);
		assertThat(ep.get(1).getMinY()).isEqualTo(150);
		assertThat(ep.get(1)).isInstanceOf(DefaultXYSupportPoint2D.class);
		assertThat(ep.get(1)).isMax(999, 999);

		assertThat(ep.get(2).getMinX()).isEqualTo(100);
		assertThat(ep.get(2).getMinY()).isEqualTo(0);
		assertThat(ep.get(2)).isInstanceOf(DefaultXYSupportPoint2D.class);
		assertThat(ep.get(2)).isMax(149, 49);

		assertThat(ep.get(3).getMinX()).isEqualTo(100);
		assertThat(ep.get(3).getMinY()).isEqualTo(20);
		assertThat(ep.get(3)).isInstanceOf(DefaultXYSupportPoint2D.class);
		assertThat(ep.get(3)).isMax(999, 49);

		assertThat(ep.get(4).getMinX()).isEqualTo(150);
		assertThat(ep.get(4).getMinY()).isEqualTo(20);
		assertThat(ep.get(4)).isInstanceOf(DefaultXYSupportPoint2D.class);
		assertThat(ep.get(4)).isMax(999, 999);
		assertThat(ep.get(4)).isXSupport(169);
		assertThat(ep.get(4)).isNoYSupport(0);
		assertThat(ep.get(4)).isYSupport(149);

		assertThat(ep.get(5).getMinX()).isEqualTo(170);
		assertThat(ep.get(5).getMinY()).isEqualTo(0);
		assertThat(ep.get(5)).isInstanceOf(DefaultXYSupportPoint2D.class);
		assertThat(ep.get(5)).isMax(999, 999);

		assertThat(ep.getAll()).hasSize(6);

		ep.add(5, createStackPlacement(170, 0, 189, 29));

		//    |           
		//    |           
		// 150x          |--------------------|
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    | 
		// 100x----------|                    |
		//    |          |                    |       
		//    |          |                    |
		//    |          |                    |
		//    |          |                    |
		// 50 |          |--------------------|
		//    |          |         |
		// 30 |          |         x          x     |-----| 
		//    |          |         |                |     |
		// 20 |          |         x          x-----|     |  
		//    |          |         |          |     |     |
		//    |----------|---------x----------|-----|-----x----------------
		//               50       100        150   170

		assertThat(ep.getAll()).hasSize(8);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(100);
		assertThat(ep.get(0)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(1).getMinX()).isEqualTo(0);
		assertThat(ep.get(1).getMinY()).isEqualTo(150);
		assertThat(ep.get(1)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(2).getMinX()).isEqualTo(100);
		assertThat(ep.get(2).getMinY()).isEqualTo(0);
		assertThat(ep.get(2)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(3).getMinX()).isEqualTo(100);
		assertThat(ep.get(3).getMinY()).isEqualTo(20);
		assertThat(ep.get(3)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(4).getMinX()).isEqualTo(100);
		assertThat(ep.get(4).getMinY()).isEqualTo(30);
		assertThat(ep.get(4)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(5).getMinX()).isEqualTo(150);
		assertThat(ep.get(5).getMinY()).isEqualTo(20);
		assertThat(ep.get(5)).isInstanceOf(DefaultXYSupportPoint2D.class);
		assertThat(ep.get(5)).isMax(169, 999);

		assertThat(ep.get(6).getMinX()).isEqualTo(150);
		assertThat(ep.get(6).getMinY()).isEqualTo(30);
		assertThat(ep.get(6)).isInstanceOf(DefaultXYSupportPoint2D.class);
		assertThat(ep.get(6)).isMax(999, 999);

		assertThat(ep.get(7).getMinX()).isEqualTo(190);
		assertThat(ep.get(7).getMinY()).isEqualTo(0);
		assertThat(ep.get(7)).isInstanceOf(DefaultXYSupportPoint2D.class);
		assertThat(ep.get(7)).isMax(999, 999);

		ep.add(6, createStackPlacement(150, 30, 189, 69));

		//    |           
		//    |           
		// 150x          |--------------------|
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    | 
		// 100x----------|                    |
		//    |          |                    |       
		//    |          |                    |
		//    |          |                    x-----------|
		//    |          |                    |           |
		//    |          |                    |           | 
		// 50 |          |--------------------|           |
		//    |          |         |          |           |
		//    |          |         |          |-----------|
		//    |          |         |                |     |
		// 20 |          |         x          |-----|     |  
		//    |          |         |          |     |     |
		//    |----------|---------x----------|-----|-----x----------------
		//               50       100        150   170

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(100);

		assertThat(ep.get(1).getMinX()).isEqualTo(0);
		assertThat(ep.get(1).getMinY()).isEqualTo(150);

		assertThat(ep.get(2).getMinX()).isEqualTo(100);
		assertThat(ep.get(2).getMinY()).isEqualTo(0);

		assertThat(ep.get(3).getMinX()).isEqualTo(100);
		assertThat(ep.get(3).getMinY()).isEqualTo(20);

		assertThat(ep.get(4).getMinX()).isEqualTo(150);
		assertThat(ep.get(4).getMinY()).isEqualTo(70);

		assertThat(ep.get(5).getMinX()).isEqualTo(190);
		assertThat(ep.get(5).getMinY()).isEqualTo(0);

		assertThat(ep.getAll()).hasSize(6);

		ep.add(3, createStackPlacement(100, 20, 139, 24));

		//    |           
		//    |           
		// 150x          |--------------------|
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    | 
		// 100x----------|                    |
		//    |          |                    |       
		//    |          |                    |
		//    |          |                    x-----------|
		//    |          |                    |           |
		//    |          |                    |           | 
		// 50 |          |--------------------|           |
		//    |          |         |          |           |
		//    |          |         |          |-----------|
		//    |          |         x-------|        |     |
		// 20 |          |         |-------x  |-----|     |  
		//    |          |         |          |     |     |
		//    |----------|---------x-------x--|-----|-----x----------------
		//               50       100        150   170

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(100);
		assertThat(ep.get(0)).isSupport(49, 999);

		assertThat(ep.get(1).getMinX()).isEqualTo(0);
		assertThat(ep.get(1).getMinY()).isEqualTo(150);

		assertThat(ep.get(2).getMinX()).isEqualTo(100);
		assertThat(ep.get(2).getMinY()).isEqualTo(0);
		assertThat(ep.get(2)).isSupport(999, 19);

		// split point
		assertThat(ep.get(3).getMinX()).isEqualTo(100);
		assertThat(ep.get(3).getMinY()).isEqualTo(25);
		assertThat(ep.get(3)).isMax(169, 29);
		assertThat(ep.get(3)).isSupport(139, 49);

		assertThat(ep.get(4).getMinX()).isEqualTo(100);
		assertThat(ep.get(4).getMinY()).isEqualTo(25);
		assertThat(ep.get(4)).isMax(149, 49);
		assertThat(ep.get(4)).isSupport(139, 49);

		assertThat(ep.get(5).getMinX()).isEqualTo(140);
		assertThat(ep.get(5).getMinY()).isEqualTo(0);
		assertThat(ep.get(5)).isMax(149, 49);

		assertThat(ep.get(6).getMinX()).isEqualTo(140);
		assertThat(ep.get(6).getMinY()).isEqualTo(20);
		assertThat(ep.get(6)).isMax(169, 29);

		assertThat(ep.get(7).getMinX()).isEqualTo(150);
		assertThat(ep.get(7).getMinY()).isEqualTo(70);
		assertThat(ep.get(7)).isMax(999, 999);

		assertThat(ep.get(8).getMinX()).isEqualTo(190);
		assertThat(ep.get(8).getMinY()).isEqualTo(0);
		assertThat(ep.get(8)).isMax(999, 999);

		assertThat(ep.getAll()).hasSize(9);

	}

	@ParameterizedTest
	@ValueSource(booleans = { true, false })
	public void testFloatingY(boolean b) {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(b, 16);
		ep.clearToSize(1000, 1000, 100);
		ep.add(0, createStackPlacement(0, 0, 49, 99));
		assertThat(ep.get(0)).isInstanceOf(DefaultXYSupportPoint2D.class);

		ep.add(1, createStackPlacement(50, 0, 99, 49));
		assertThat(ep.get(0)).isInstanceOf(DefaultXYSupportPoint2D.class);
		assertThat(ep.get(1)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.getAll()).hasSize(3);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(100);

		assertThat(ep.get(1).getMinX()).isEqualTo(50);
		assertThat(ep.get(1).getMinY()).isEqualTo(50);

		assertThat(ep.get(2).getMinX()).isEqualTo(100);
		assertThat(ep.get(2).getMinY()).isEqualTo(0);

		for (Point point : ep.getAll()) {
			assertThat(point.getMaxX()).isEqualTo(999);
			assertThat(point.getMaxY()).isEqualTo(999);
		}

		ep.add(1, createStackPlacement(50, 50, 149, 149));

		//    |           
		//    |           
		// 150x          |--------------------|
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    | 
		// 100x----------|                    |
		//    |          |                    |       
		//    |          |                    |
		//    |          |                    |
		//    |          |                    |
		// 50 |          |--------------------|
		//    |          |         |
		//    |          |         |
		//    |          |         |
		//    |          |         |
		//    |          |         |       
		//    |----------|---------x----------x----------
		//               50       100        150
		assertThat(ep.getAll()).hasSize(4);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(100);
		assertThat(ep.get(0)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(1).getMinX()).isEqualTo(0);
		assertThat(ep.get(1).getMinY()).isEqualTo(150);
		assertThat(ep.get(1)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(2).getMinX()).isEqualTo(100);
		assertThat(ep.get(2).getMinY()).isEqualTo(0);
		assertThat(ep.get(2)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(3).getMinX()).isEqualTo(150);
		assertThat(ep.get(3).getMinY()).isEqualTo(0);
		assertThat(ep.get(3)).isInstanceOf(DefaultXYSupportPoint2D.class);

		ep.add(1, createStackPlacement(0, 150, 19, 169));

		//    |           
		//    |           
		// 170x---|       
		//    |   |       
		// 150|---x      |--------------------|
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    | 
		// 100x---x------|                    |
		//    |          |                    |       
		//    |          |                    |
		//    |          |                    |
		//    |          |                    |
		// 50 |          |--------------------|
		//    |          |         |
		//    |          |         |
		//    |          |         |
		//    |          |         |
		//    |          |         |       
		//    |----------|---------x----------x----------
		//               50       100        150

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(100);
		assertThat(ep.get(0)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(1).getMinX()).isEqualTo(0);
		assertThat(ep.get(1).getMinY()).isEqualTo(170);
		assertThat(ep.get(1)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(2).getMinX()).isEqualTo(20);
		assertThat(ep.get(2).getMinY()).isEqualTo(100);
		assertThat(ep.get(2)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(3).getMinX()).isEqualTo(20);
		assertThat(ep.get(3).getMinY()).isEqualTo(150);
		assertThat(ep.get(3)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(4).getMinX()).isEqualTo(100);
		assertThat(ep.get(4).getMinY()).isEqualTo(0);
		assertThat(ep.get(4)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(5).getMinX()).isEqualTo(150);
		assertThat(ep.get(5).getMinY()).isEqualTo(0);
		assertThat(ep.get(5)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.getAll()).hasSize(6);

		ep.add(1, createStackPlacement(0, 170, 29, 189));

		//    |           
		//    |           
		// 190x-------|           
		//    |       |    
		// 170|---|---|       
		//    |   |       
		// 150|---x   x  |--------------------|
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    |
		//    |          |                    | 
		//    |          |                    | 
		// 100x---x---x--|                    |
		//    |          |                    |       
		//    |          |                    |
		//    |          |                    |
		//    |          |                    |
		// 50 |          |--------------------|
		//    |          |         |
		//    |          |         |
		//    |          |         |
		//    |          |         |
		//    |          |         |       
		//    |----------|---------x----------x----------
		//               50       100        150

		assertThat(ep.getAll()).hasSize(8);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(100);
		assertThat(ep.get(0)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(1).getMinX()).isEqualTo(0);
		assertThat(ep.get(1).getMinY()).isEqualTo(190);
		assertThat(ep.get(1)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(2).getMinX()).isEqualTo(20);
		assertThat(ep.get(2).getMinY()).isEqualTo(100);
		assertThat(ep.get(2)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(3).getMinX()).isEqualTo(20);
		assertThat(ep.get(3).getMinY()).isEqualTo(150);
		assertThat(ep.get(3)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(4).getMinX()).isEqualTo(30);
		assertThat(ep.get(4).getMinY()).isEqualTo(100);
		assertThat(ep.get(4)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(5).getMinX()).isEqualTo(30);
		assertThat(ep.get(5).getMinY()).isEqualTo(150);
		assertThat(ep.get(5)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(6).getMinX()).isEqualTo(100);
		assertThat(ep.get(6).getMinY()).isEqualTo(0);
		assertThat(ep.get(6)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(7).getMinX()).isEqualTo(150);
		assertThat(ep.get(7).getMinY()).isEqualTo(0);
		assertThat(ep.get(7)).isInstanceOf(DefaultXYSupportPoint2D.class);

		ep.add(5, createStackPlacement(30, 150, 69, 189));

		//    |           
		//    |           
		// 190x---------|--------|           
		//    |         |        |
		// 170|---|-----|        |
		//    |   |     |        |
		// 150|---|     |--|-----x--------------|
		//    |            |                    |
		//    |            |                    | 
		//    |            |                    |
		//    |            |                    | 
		//    |            |                    | 
		// 100x---x--------|                    |
		//    |            |                    |       
		//    |            |                    |
		//    |            |                    |
		//    |            |                    |
		// 50 |            |--------------------|
		//    |            |         |
		//    |            |         |
		//    |            |         |
		//    |            |         |
		//    |            |         |       
		//    |------------|---------x----------x----------
		//               50       100        150

		assertThat(ep.getAll()).hasSize(6);

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(100);
		assertThat(ep.get(0)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(1).getMinX()).isEqualTo(0);
		assertThat(ep.get(1).getMinY()).isEqualTo(190);
		assertThat(ep.get(1)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(2).getMinX()).isEqualTo(20);
		assertThat(ep.get(2).getMinY()).isEqualTo(100);

		assertThat(ep.get(3).getMinX()).isEqualTo(70);
		assertThat(ep.get(3).getMinY()).isEqualTo(150);
		assertThat(ep.get(3)).isMaxYSupport(189);

		assertThat(ep.get(4).getMinX()).isEqualTo(100);
		assertThat(ep.get(4).getMinY()).isEqualTo(0);
		assertThat(ep.get(4)).isInstanceOf(DefaultXYSupportPoint2D.class);

		assertThat(ep.get(5).getMinX()).isEqualTo(150);
		assertThat(ep.get(5).getMinY()).isEqualTo(0);
		assertThat(ep.get(5)).isInstanceOf(DefaultXYSupportPoint2D.class);

		ep.add(2, createStackPlacement(20, 100, 24, 139));

		//    |           
		//    |           
		// 190x---------|--------|           
		//    |         |        |
		// 170|---|-----|        |
		//    |   |     |        |
		// 150|---|     |--|-----x--------------|
		//    |            |                    |
		// 140x   x--|     |                    | 
		//    |   |  |     |                    |
		//    |   |  |     |                    | 
		//    |   |  |     |                    | 
		// 100x---|--x-----|                    |
		//    |            |                    |       
		//    |            |                    |
		//    |            |                    |
		//    |            |                    |
		// 50 |            |--------------------|
		//    |            |         |
		//    |            |         |
		//    |            |         |
		//    |            |         |
		//    |            |         |       
		//    |------------|---------x----------x----------
		//               50       100        150

		assertThat(ep.get(0).getMinX()).isEqualTo(0);
		assertThat(ep.get(0).getMinY()).isEqualTo(100);
		assertThat(ep.get(0)).isMax(19, 149);

		assertThat(ep.get(1).getMinX()).isEqualTo(0);
		assertThat(ep.get(1).getMinY()).isEqualTo(140);

		assertThat(ep.get(2).getMinX()).isEqualTo(0);
		assertThat(ep.get(2).getMinY()).isEqualTo(190);

		// split point
		assertThat(ep.get(3).getMinX()).isEqualTo(20);
		assertThat(ep.get(3).getMinY()).isEqualTo(140);

		assertThat(ep.get(4).getMinX()).isEqualTo(25);
		assertThat(ep.get(4).getMinY()).isEqualTo(100);

		assertThat(ep.get(5).getMinX()).isEqualTo(25);
		assertThat(ep.get(5).getMinY()).isEqualTo(100);

		assertThat(ep.get(6).getMinX()).isEqualTo(70);
		assertThat(ep.get(6).getMinY()).isEqualTo(150);
		assertThat(ep.get(6)).isMaxYSupport(189);

		assertThat(ep.get(7).getMinX()).isEqualTo(100);
		assertThat(ep.get(7).getMinY()).isEqualTo(0);
		assertThat(ep.get(7)).isSupport(999, 49);

		assertThat(ep.get(8).getMinX()).isEqualTo(150);
		assertThat(ep.get(8).getMinY()).isEqualTo(0);
		assertThat(ep.get(8)).isInstanceOf(DefaultXYSupportPoint2D.class);
		assertThat(ep.get(8)).isMaxXSupport(999);

		assertThat(ep.getAll()).hasSize(9);

	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneMiddle(boolean clone) {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(clone, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(50, 50, 0, 54, 54, 4));
		assertThat(ep.getAll()).hasSize(4); // i.e. not below
		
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
		// and xx, yy components
		
		SimplePoint2D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0);
		assertThat(point0).isMax(99, 49);
		
		SimplePoint2D point1 = ep.get(1);
		assertThat(point1).isMin(0, 0);
		assertThat(point1).isMax(49, 99);

		// y
		// |        
		// |---------------------|
		// |          2          |
		// *-------|═════|-------| <- double lined piece of support does not count
		// |       |     |
		// |       |-----| 
		// |              
		// |------------------------ x
		// 
		
		assertThat(ep.get(2)).isMin(0, 55);
		assertThat(ep.get(2)).isMax(99, 99);
		
		// y
		// |
		// |             |-------|
		// |             |       |
		// |       |-----║       | 
		// |       |     ║   3   | double lined piece of support does not count
		// |       |-----║       | 
		// |             |       |
		// |-------------*-------|--- x
		// 
		
		assertThat(ep.get(3)).isMin(55, 0);
		assertThat(ep.get(3)).isMax(99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneX(boolean clone) {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(clone, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(50, 0, 0, 54, 54, 4));
		assertThat(ep.getAll()).hasSize(3);

		SimplePoint2D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0);
		assertThat(point0).isMax(49, 99);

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
		
		assertThat(ep.get(1)).isMin(0, 55);
		assertThat(ep.get(1)).isMax(99, 99);
		
		// y
		// |
		// |             |-------|
		// |             |       |
		// |             |       |
		// |       |-----║       | 
		// |       |     ║   3   | 
		// |-------|-----║-------|--- x 
		// 
		
		assertThat(ep.get(2)).isMin(55, 0);
		assertThat(ep.get(2)).isMax(99, 99);
	}
	
	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneY(boolean clone) {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(clone, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(0, 50, 0, 54, 54, 4));
		assertThat(ep.getAll()).hasSize(3); // no left (x=0), no z in 2D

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

		SimplePoint2D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0);
		assertThat(point0).isMax(99, 49);

		assertThat(ep.get(1)).isMin(0, 55);
		assertThat(ep.get(1)).isMax(99, 99);

		assertThat(ep.get(2)).isMin(55, 0);
		assertThat(ep.get(2)).isMax(99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testTwoObstacleInXYPlaneX(boolean clone) {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(clone, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(50, 0, 0, 54, 24, 4));
		ep.addObstacle(createStackPlacement(50, 75, 0, 54, 99, 4));
		
		assertThat(ep.getAll()).hasSize(3);
		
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
		SimplePoint2D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0);
		assertThat(point0).isMax(49, 99);
		
		assertThat(ep.get(1)).isMin(0, 25);
		assertThat(ep.get(1)).isMax(99, 74);
		
		assertThat(ep.get(2)).isMin(55, 0);
		assertThat(ep.get(2)).isMax(99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneTop(boolean clone) {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(clone, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(50, 50, 0, 54, 99, 4));
		assertThat(ep.getAll()).hasSize(3); // no above (y=99), no z in 2D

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
		
		SimplePoint2D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0);
		assertThat(point0).isMax(99, 49);

		SimplePoint2D point1 = ep.get(1);
		assertThat(point1).isMin(0, 0);
		assertThat(point1).isMax(49, 99);

		assertThat(ep.get(2)).isMin(55, 0);
		assertThat(ep.get(2)).isMax(99, 99);
	}
	
	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneRight(boolean clone) {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(clone, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(50, 50, 0, 99, 54, 4));
		assertThat(ep.getAll()).hasSize(3);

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
		
		SimplePoint2D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0);
		assertThat(point0).isMax(99, 49);

		SimplePoint2D point1 = ep.get(1);
		assertThat(point1).isMin(0, 0);
		assertThat(point1).isMax(49, 99);

		assertThat(ep.get(2)).isMin(0, 55);
		assertThat(ep.get(2)).isMax(99, 99);
	}


	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInMiddleAir(boolean clone) {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(clone, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(50, 50, 5, 54, 54, 9));
		assertThat(ep.getAll()).hasSize(4); // same as middle in 2D (z is irrelevant)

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
		// and xx, yy components
		SimplePoint2D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0);
		assertThat(point0).isMax(99, 49);

		SimplePoint2D point1 = ep.get(1);
		assertThat(point1).isMin(0, 0);
		assertThat(point1).isMax(49, 99);

		assertThat(ep.get(2)).isMin(0, 55);
		assertThat(ep.get(2)).isMax(99, 99);

		assertThat(ep.get(3)).isMin(55, 0);
		assertThat(ep.get(3)).isMax(99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneCorner(boolean clone) {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(clone, 16);
		ep.clearToSize(100, 100, 100);
		ep.addObstacle(createStackPlacement(0, 50, 0, 54, 99, 4));
		assertThat(ep.getAll()).hasSize(2); // i.e. not below
		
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
		
		SimplePoint2D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0);
		assertThat(point0).isMax(99, 49);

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
		
		assertThat(ep.get(1)).isMin(55, 0);
		assertThat(ep.get(1)).isMax(99, 99);
		
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testOffsetInXYPlaneMiddle(boolean clone) {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(clone, 16);
		ep.clearToSize(100, 100, 100);
		ep.add(0, createStackPlacement(50, 50, 0, 54, 54, 4));
		assertThat(ep.getAll()).hasSize(4); // i.e. not below
		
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
		// and xx, yy components
		
		SimplePoint2D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0);
		assertThat(point0).isMax(99, 49);
		
		SimplePoint2D point1 = ep.get(1);
		assertThat(point1).isMin(0, 0);
		assertThat(point1).isMax(49, 99);

		// y
		// |        
		// |---------------------|
		// |          2          |
		// *-------|═════|-------| <- double lined piece of support does not count
		// |       |     |
		// |       |-----| 
		// |              
		// |------------------------ x
		// 
		
		assertThat(ep.get(2)).isMin(0, 55);
		assertThat(ep.get(2)).isMax(99, 99);
		
		// y
		// |
		// |             |-------|
		// |             |       |
		// |       |-----║       | 
		// |       |     ║   3   | double lined piece of support does not count
		// |       |-----║       | 
		// |             |       |
		// |-------------*-------|--- x
		// 
		
		assertThat(ep.get(3)).isMin(55, 0);
		assertThat(ep.get(3)).isMax(99, 99);
	}

	// --- Tests using the standard 2D clearToSize(..., 0) configuration ---

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneMiddleZeroZ(boolean clone) {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(clone, 16);
		ep.clearToSize(100, 100, 0);
		ep.addObstacle(createStackPlacement(50, 50, 54, 54));
		assertThat(ep.getAll()).hasSize(4);

		SimplePoint2D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0);
		assertThat(point0).isMax(99, 49);

		SimplePoint2D point1 = ep.get(1);
		assertThat(point1).isMin(0, 0);
		assertThat(point1).isMax(49, 99);

		assertThat(ep.get(2)).isMin(0, 55);
		assertThat(ep.get(2)).isMax(99, 99);

		assertThat(ep.get(3)).isMin(55, 0);
		assertThat(ep.get(3)).isMax(99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneXZeroZ(boolean clone) {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(clone, 16);
		ep.clearToSize(100, 100, 0);
		ep.addObstacle(createStackPlacement(50, 0, 54, 54));
		assertThat(ep.getAll()).hasSize(3);

		SimplePoint2D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0);
		assertThat(point0).isMax(49, 99);

		assertThat(ep.get(1)).isMin(0, 55);
		assertThat(ep.get(1)).isMax(99, 99);

		assertThat(ep.get(2)).isMin(55, 0);
		assertThat(ep.get(2)).isMax(99, 99);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	public void testObstacleInXYPlaneYZeroZ(boolean clone) {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(clone, 16);
		ep.clearToSize(100, 100, 0);
		ep.addObstacle(createStackPlacement(0, 50, 54, 54));
		assertThat(ep.getAll()).hasSize(3);

		SimplePoint2D point0 = ep.get(0);
		assertThat(point0).isMin(0, 0);
		assertThat(point0).isMax(99, 49);

		assertThat(ep.get(1)).isMin(0, 55);
		assertThat(ep.get(1)).isMax(99, 99);

		assertThat(ep.get(2)).isMin(55, 0);
		assertThat(ep.get(2)).isMax(99, 99);
	}

	private static void assertIndexes(DefaultPointCalculator2D ep) {
		for (int i = 0; i < ep.size(); i++) {
			assertThat(ep.get(i).getIndex()).isEqualTo(i);
		}
	}

	/**
	 * Placements refer to points by index, so the indexes must follow when points are removed.
	 *
	 * <pre>
	 * y
	 * 9 |---------------|
	 *   |       0       |   point 0 is 14 x 2: too small for a minimum area of 56
	 * 8 |-------|       |
	 *   |       |   1   |   point 1 is 7 x 10
	 *   |   A   |       |
	 * 0 |-------|-------|-- x
	 *   0       7      13
	 * </pre>
	 */
	@Test
	public void testIndexesFollowWhenTheMinimumAreaRemovesPoints() {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(14, 10, 1);
		ep.add(0, createStackPlacement(0, 0, 6, 7));
		assertThat(ep.getAll()).hasSize(2);
		assertIndexes(ep);

		ep.setMinimumAreaLimit(56);

		assertThat(ep.getAll()).hasSize(1);
		assertThat(ep.get(0)).isMin(7, 0);
		assertIndexes(ep);
	}

	@Test
	public void testIndexesFollowWhenPointsAreRemoved() {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(14, 10, 1);
		ep.add(0, createStackPlacement(0, 0, 6, 7));
		assertThat(ep.getAll()).hasSize(2);

		ep.remove(0);

		assertThat(ep.getAll()).hasSize(1);
		assertThat(ep.get(0)).isMin(7, 0);
		assertIndexes(ep);
	}

	@Test
	public void testIndexesFollowWhenPointsAreRemovedByPredicate() {
		DefaultPointCalculator2D ep = new DefaultPointCalculator2D(false, 16);
		ep.clearToSize(14, 10, 1);
		ep.add(0, createStackPlacement(0, 0, 6, 7));
		assertThat(ep.getAll()).hasSize(2);

		// removes the points which match
		ep.remove(p -> p.getMinX() == 0);

		assertThat(ep.getAll()).hasSize(1);
		assertThat(ep.get(0)).isMin(7, 0);
		assertIndexes(ep);
	}

	/**
	 * A point which a placement cuts in place (the points are not copied, as in the fast largest area fit first packager) is removed if it is
	 * now within a point before it, also the point just before it. The points are sorted by x, so that is where a point which is cut down to
	 * (or within) its neighbour usually is.
	 * <p>
	 * Box A (x 1..2, y 0..2) leaves the point 0,0 - 0,8 left of it and, right after it, the point 0,3 - 11,8 above it. Box B (x 1..2, y 3..6) on
	 * top of A cuts that point to x 0..0: 0,3 - 0,8, which is within the point before it. When the points are copied, the cut copy is removed, so
	 * both get the same free points.
	 *
	 * <pre>
	 *   y
	 *   8 |
	 *   6 |  |----|
	 *     |  | B  |
	 *   3 |  |----|
	 *   2 |  |----|
	 *     |  | A  |
	 *   0 |--|----|---------------
	 *     0  1    2              11  x
	 * </pre>
	 */
	@Test
	public void testPointCutWithinThePreviousPointIsRemoved() {
		DefaultPointCalculator2D inPlace = new DefaultPointCalculator2D(false, 16);
		DefaultPointCalculator2D copying = new DefaultPointCalculator2D(true, 16);
		inPlace.clearToSize(12, 9, 1);
		copying.clearToSize(12, 9, 1);

		inPlace.add(0, createStackPlacement(1, 0, 2, 2));
		copying.add(0, createStackPlacement(1, 0, 2, 2));

		assertThat(describe(inPlace)).containsExactly("0,0 - 0,8", "0,3 - 11,8", "3,0 - 11,8");

		inPlace.add(1, createStackPlacement(1, 3, 2, 6));
		copying.add(1, createStackPlacement(1, 3, 2, 6));

		assertThat(describe(inPlace)).doesNotContain("0,3 - 0,8");
		assertThat(describe(inPlace)).isEqualTo(describe(copying));
	}

	/**
	 * The copying variant adds the copies of the points which a placement cuts after the moved points, so that there can be more new points
	 * than points before the placement: here 17 new points from 14 (the last placement), more than the 16 which the list of new points
	 * held, which then threw an {@link ArrayIndexOutOfBoundsException}. The points cut in place and the copied points stay the same.
	 */
	@Test
	public void testMoreNewPointsThanPointsBeforeThePlacement() {
		// point index, box dx and dy, then x and y
		int[][] placements = {
				{0, 3, 3, 8, 0},
				{0, 3, 2, 5, 0},
				{3, 3, 2, 11, 5},
				{6, 4, 4, 15, 13},
				{6, 4, 3, 11, 0},
				{6, 3, 4, 14, 4},
				{11, 1, 4, 19, 5},
				{9, 2, 3, 0, 10}
		};
		DefaultPointCalculator2D inPlace = new DefaultPointCalculator2D(false, 16);
		DefaultPointCalculator2D copying = new DefaultPointCalculator2D(true, 16);
		inPlace.clearToSize(20, 17, 1);
		copying.clearToSize(20, 17, 1);
		for (int i = 0; i < placements.length; i++) {
			int[] p = placements[i];
			inPlace.add(p[0], createStackPlacement(p[3], p[4], p[3] + p[1] - 1, p[4] + p[2] - 1));
			copying.add(p[0], createStackPlacement(p[3], p[4], p[3] + p[1] - 1, p[4] + p[2] - 1));

			assertThat(describeWithSupports(copying)).as("after placement " + i).isEqualTo(describeWithSupports(inPlace));
		}
	}

	/**
	 * Random placements, at the corner of a free point or floating inside it, with random minimum area limits: the points cut in place and
	 * the points copied are the same after every placement, with the same supports, in the same order.
	 */
	@Test
	public void testPointsCutInPlaceAndCopiedAreTheSame() {
		for (long seed = 0; seed < 500; seed++) {
			Random random = new Random(seed);
			DefaultPointCalculator2D inPlace = new DefaultPointCalculator2D(false, 64);
			DefaultPointCalculator2D copying = new DefaultPointCalculator2D(true, 64);
			int dx = 5 + random.nextInt(20);
			int dy = 5 + random.nextInt(20);
			inPlace.clearToSize(dx, dy, 1);
			copying.clearToSize(dx, dy, 1);
			List<String> history = new ArrayList<>();
			for (int step = 0; step < 60 && !inPlace.isEmpty(); step++) {
				if(random.nextInt(10) == 0) {
					long area = random.nextInt(4);
					inPlace.setMinimumAreaLimit(area);
					copying.setMinimumAreaLimit(area);
					history.add("limit area " + area);
					if(inPlace.isEmpty()) {
						break;
					}
				}
				int index = random.nextInt(inPlace.size());
				SimplePoint2D point = inPlace.get(index);
				int boxDx = 1 + random.nextInt(Math.min(point.getDx(), 6));
				int boxDy = 1 + random.nextInt(Math.min(point.getDy(), 6));
				int x = point.getMinX();
				int y = point.getMinY();
				if(random.nextInt(3) == 0) {
					// floating: not at the corner of the point
					x += random.nextInt(point.getDx() - boxDx + 1);
					y += random.nextInt(point.getDy() - boxDy + 1);
				}
				history.add("point " + index + ": box " + boxDx + "x" + boxDy + " at " + x + "," + y);
				inPlace.add(index, createStackPlacement(x, y, x + boxDx - 1, y + boxDy - 1));
				copying.add(index, createStackPlacement(x, y, x + boxDx - 1, y + boxDy - 1));

				assertThat(describeWithSupports(inPlace)).as("seed " + seed + ", container " + dx + "x" + dy + ", after " + history)
						.isEqualTo(describeWithSupports(copying));
			}
		}
	}

	/**
	 * @return one line per point: the coordinates, then the x support and the y support, each as the range which it covers (or - for none)
	 */
	private static List<String> describeWithSupports(DefaultPointCalculator2D ep) {
		List<String> points = new ArrayList<>();
		for (int i = 0; i < ep.size(); i++) {
			SimplePoint2D p = ep.get(i);
			String xSupport = p instanceof XSupportPoint2D x ? x.getSupportedMinX() + ".." + x.getSupportedMaxX() : "-";
			String ySupport = p instanceof YSupportPoint2D y ? y.getSupportedMinY() + ".." + y.getSupportedMaxY() : "-";
			points.add(p.getMinX() + "," + p.getMinY() + " - " + p.getMaxX() + "," + p.getMaxY() + " x " + xSupport + " y " + ySupport);
		}
		return points;
	}

	/**
	 * @return one line per point: the coordinates
	 */
	private static List<String> describe(DefaultPointCalculator2D ep) {
		List<String> points = new ArrayList<>();
		for (int i = 0; i < ep.size(); i++) {
			SimplePoint2D p = ep.get(i);
			points.add(p.getMinX() + "," + p.getMinY() + " - " + p.getMaxX() + "," + p.getMaxY());
		}
		return points;
	}
}
