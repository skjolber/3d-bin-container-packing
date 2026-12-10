package com.github.skjolber.packing.points;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Random;

import org.junit.jupiter.api.Test;

import com.github.skjolber.packing.api.Box;
import com.github.skjolber.packing.api.Placement;
import com.github.skjolber.packing.ep.points2d.DefaultPointCalculator2D;
import com.github.skjolber.packing.ep.points2d.SimplePoint2D;
import com.github.skjolber.packing.ep.points3d.DefaultPointCalculator3D;
import com.github.skjolber.packing.ep.points3d.SimplePoint3D;

/**
 * Golden master for the point calculators: seeded random placement sequences, with the free-point
 * geometry and support flags folded into a checksum after every placement. The expected checksums were
 * recorded from the implementation before performance work; optimizations must preserve them exactly.
 *
 * <pre>
 *   +-----------------------+        each step: pick a free point, place a box at its corner
 *   |  +---+                |        or offset inside it (floating), sometimes change the
 *   |  | B |   +--+         |        minimum area/volume limits, then checksum all points
 *   |  +---+   |B |         |
 *   |          +--+         |
 *   +-----------------------+
 * </pre>
 *
 * <p>
 * The 3D checksums pin the <i>canonical order</i> of the moved points, as defined by the comparators ({@linkplain com.github.skjolber.packing.ep.points3d.CustomIntXComparator} and its
 * y and z counterparts): a total order which does not depend on the sorting algorithm, so the free points after every placement, and their order, are fully determined.
 * They were re-recorded when that order replaced the partial one of version 4, which left ties to a quicksort. The 2D checksums of the points cut in place were
 * re-recorded when a cut point was also compared with the point just before it (as in version 4.2.6), and again when the points cut in place were handled as
 * their copies are (as in version 4.2.7): they are now those of the copied points. The 3D checksums of the two are the same as well.
 * <p>
 * To re-record after an intentional behavior change, run with {@code -Dgolden.record=true}.
 */
public class PointCalculatorGoldenMasterTest {

	private static final int SEEDS = 24;
	private static final int STEPS = 200;

	// re-recorded when points cut in place and copied points were dropped by the same rule for the limits (below either): the two are the same
	private static final long[] EXPECTED_3D_MUTABLE = {
		-2804448252101321802L, -1197034617387684606L, 3217124421591111888L, -6064652695235130395L,
		-6806968500580463223L, -1850285542056928335L, -1857983793386443325L, -2204202557510313401L,
		-939221811499062171L, 8254587563709761150L, 2366837198984049318L, -6859905486812768123L,
		-2631409826007781662L, -7261939142640201670L, -8510995699055960933L, 3619442755493030035L,
		4099611338471283853L, 352986455812008057L, 8606508648694530259L, -8823324962925861773L,
		3821470932753829760L, 7059996478815261616L, -2664543591402651706L, -6992576890420879546L,
	};
	// re-recorded when points cut in place and copied points were dropped by the same rule for the limits (below either): the two are the same
	private static final long[] EXPECTED_3D_IMMUTABLE = {
		-2804448252101321802L, -1197034617387684606L, 3217124421591111888L, -6064652695235130395L,
		-6806968500580463223L, -1850285542056928335L, -1857983793386443325L, -2204202557510313401L,
		-939221811499062171L, 8254587563709761150L, 2366837198984049318L, -6859905486812768123L,
		-2631409826007781662L, -7261939142640201670L, -8510995699055960933L, 3619442755493030035L,
		4099611338471283853L, 352986455812008057L, 8606508648694530259L, -8823324962925861773L,
		3821470932753829760L, 7059996478815261616L, -2664543591402651706L, -6992576890420879546L,
	};
	// re-recorded when the 2D points cut in place were handled as their copies are: the two are the same
	private static final long[] EXPECTED_2D_MUTABLE = {
		5400140453997381053L, 6518580451192971286L, -4091428061526465044L, 8151442911684805321L,
		3598034177619272712L, 510675097974690725L, -1201060531409869174L, -1635275387096419665L,
		8226623571685856535L, -9189861780580928709L, 8097846019759335518L, 242662592723197006L,
		6871037548362121882L, -3988822388121629211L, 4911018785416659144L, 6781667666690919232L,
		7280740764397059383L, -1396954978587258679L, -7080499368477635481L, 7807306852238332788L,
		790960887361254188L, -6241564227597200807L, -4060761575220765607L, -4407809559709546367L,
	};
	private static final long[] EXPECTED_2D_IMMUTABLE = {
		5400140453997381053L, 6518580451192971286L, -4091428061526465044L, 8151442911684805321L,
		3598034177619272712L, 510675097974690725L, -1201060531409869174L, -1635275387096419665L,
		8226623571685856535L, -9189861780580928709L, 8097846019759335518L, 242662592723197006L,
		6871037548362121882L, -3988822388121629211L, 4911018785416659144L, 6781667666690919232L,
		7280740764397059383L, -1396954978587258679L, -7080499368477635481L, 7807306852238332788L,
		790960887361254188L, -6241564227597200807L, -4060761575220765607L, -4407809559709546367L,
	};

	@Test
	public void calculator3DMutable() {
		check("EXPECTED_3D_MUTABLE", EXPECTED_3D_MUTABLE, seed -> run3D(seed, false));
	}

	@Test
	public void calculator3DImmutable() {
		check("EXPECTED_3D_IMMUTABLE", EXPECTED_3D_IMMUTABLE, seed -> run3D(seed, true));
	}

	@Test
	public void calculator2DMutable() {
		check("EXPECTED_2D_MUTABLE", EXPECTED_2D_MUTABLE, seed -> run2D(seed, false));
	}

	@Test
	public void calculator2DImmutable() {
		check("EXPECTED_2D_IMMUTABLE", EXPECTED_2D_IMMUTABLE, seed -> run2D(seed, true));
	}

	private interface Run {
		long run(long seed);
	}

	private static void check(String name, long[] expected, Run run) {
		long[] actual = new long[SEEDS];
		for(int i = 0; i < SEEDS; i++) {
			actual[i] = run.run(i);
		}
		if(Boolean.getBoolean("golden.record")) {
			StringBuilder builder = new StringBuilder("private static final long[] " + name + " = {");
			for(int i = 0; i < actual.length; i++) {
				builder.append(i % 4 == 0 ? "\n\t\t" : " ").append(actual[i]).append("L,");
			}
			System.out.println(builder.append("\n\t};"));
			return;
		}
		assertThat(actual).containsExactly(expected);
	}

	protected static long run3D(long seed, boolean immutable) {
		Random random = new Random(seed);
		DefaultPointCalculator3D calculator = new DefaultPointCalculator3D(immutable, STEPS);
		calculator.clearToSize(10 + random.nextInt(40), 10 + random.nextInt(40), 10 + random.nextInt(40));
		long hash = 17;
		for(int step = 0; step < STEPS && !calculator.isEmpty(); step++) {
			if(random.nextInt(10) == 0) {
				calculator.setMinimumAreaAndVolumeLimit(random.nextInt(4), random.nextInt(8));
				if(calculator.isEmpty()) {
					// the limits removed the last points
					break;
				}
			}
			int index = random.nextInt(calculator.size());
			SimplePoint3D point = calculator.get(index);
			int dx = 1 + random.nextInt(Math.min(point.getDx(), 8));
			int dy = 1 + random.nextInt(Math.min(point.getDy(), 8));
			int dz = 1 + random.nextInt(Math.min(point.getDz(), 8));
			int x = point.getMinX();
			int y = point.getMinY();
			int z = point.getMinZ();
			if(random.nextInt(4) == 0) {
				// floating: not at the point's corner
				x += random.nextInt(point.getDx() - dx + 1);
				y += random.nextInt(point.getDy() - dy + 1);
				z += random.nextInt(point.getDz() - dz + 1);
			}
			calculator.add(index, placement(dx, dy, dz, x, y, z));
			hash = hash * 31 + step;
			for(int i = 0; i < calculator.size(); i++) {
				SimplePoint3D p = calculator.get(i);
				hash = fold(hash, p.getMinX(), p.getMinY(), p.getMinZ(), p.getMaxX(), p.getMaxY(), p.getMaxZ());
				hash = fold(hash, p.isSupportedXYPlane() ? 1 : 0, p.isSupportedXZPlane() ? 1 : 0, p.isSupportedYZPlane() ? 1 : 0,
						p.isSupportedXYPlane(p.getMaxX(), p.getMaxY()) ? 1 : 0, p.isSupportedXZPlane(p.getMaxX(), p.getMaxZ()) ? 1 : 0,
						p.isSupportedYZPlane(p.getMaxY(), p.getMaxZ()) ? 1 : 0);
			}
		}
		return hash;
	}

	protected static long run2D(long seed, boolean immutable) {
		Random random = new Random(seed);
		DefaultPointCalculator2D calculator = new DefaultPointCalculator2D(immutable, STEPS);
		calculator.clearToSize(10 + random.nextInt(40), 10 + random.nextInt(40), 1);
		long hash = 17;
		for(int step = 0; step < STEPS && !calculator.isEmpty(); step++) {
			if(random.nextInt(10) == 0) {
				calculator.setMinimumAreaLimit(random.nextInt(4));
				if(calculator.isEmpty()) {
					// the limits removed the last points
					break;
				}
			}
			int index = random.nextInt(calculator.size());
			SimplePoint2D point = calculator.get(index);
			int dx = 1 + random.nextInt(Math.min(point.getDx(), 8));
			int dy = 1 + random.nextInt(Math.min(point.getDy(), 8));
			int x = point.getMinX();
			int y = point.getMinY();
			if(random.nextInt(4) == 0) {
				x += random.nextInt(point.getDx() - dx + 1);
				y += random.nextInt(point.getDy() - dy + 1);
			}
			calculator.add(index, placement(dx, dy, 1, x, y, 0));
			hash = hash * 31 + step;
			for(int i = 0; i < calculator.size(); i++) {
				SimplePoint2D p = calculator.get(i);
				hash = fold(hash, p.getMinX(), p.getMinY(), p.getMaxX(), p.getMaxY(), p.isXSupport(p.getMaxX()) ? 1 : 0, p.isYSupport(p.getMaxY()) ? 1 : 0);
			}
		}
		return hash;
	}

	private static long fold(long hash, int a, int b, int c, int d, int e, int f) {
		hash = hash * 31 + a;
		hash = hash * 31 + b;
		hash = hash * 31 + c;
		hash = hash * 31 + d;
		hash = hash * 31 + e;
		return hash * 31 + f;
	}

	private static Placement placement(int dx, int dy, int dz, int x, int y, int z) {
		return new Placement(Box.newBuilder()
				.withSize(dx, dy, dz)
				.withWeight(1)
				.build().getStackValue(0), -1, x, y, z, false);
	}
}
