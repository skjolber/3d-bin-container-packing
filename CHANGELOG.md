# Changelog

 * 5.2.3:
     * A box item group which is heavier than the max load weight of a container does not fit the container with `Order.CHRONOLOGICAL` either; before, the LAFF packagers threw a `RuntimeException` without a message when it was the only group left for the container.
     * With full support (`withRequireFullSupport(true)`), the LAFF packagers place the first box of a level on a box below, away from the corner of the level, when it is fully supported only there; before, the container was closed (or the box item group did not fit) though the box fitted and boxes were left. The boxes of a level which is raised are found the same way.
     * New API: the cost calculators of `com.github.skjolber.packing.cost` can be read back: `getVolume()`, `getBuckets()` of the bucket calculators, and `getMinimumWeight()`, `getMaximumWeight()`, `getStepCost()` and `getStepWeight()` of `LinearBucketWeightContainerCostCalculator`. Before, their definition could only be read by reflection, which fails on the module path (the package is exported, not opened).
     * The result builders refuse a box item with a count of zero or less, also within a box item group, with an `IllegalStateException` (as for a container item with a count of zero); before, the plain and LAFF packagers placed one of its boxes (most often failing with an `ArrayIndexOutOfBoundsException`), and the packagers could reject their own result for a group with such an item (`Result does not contain complete box item group`).
     * Accelerators (experimental): `AcceleratedBruteForcePackager` and `AcceleratedFastBruteForcePackager` check the boxes for load limits before preparing a container for the accelerator, and no longer copy the container for that; before, they copied the container and created a load placement utility only to find a load limit and leave the container to the packager.
     * The placement comparators which rank by support (`higherSupportIsBetter()`, `lowerSupportIsBetter()`) compare the supported share of the area exactly; before, it was compared as a double, so two different shares could compare as equal (and the next dimension decide) when the product of the two areas is above 2^53, for example boxes of about one square inch in units of 1/10000 inch.
     * Container costs: a container item refuses a cost calculator which has no cost for some load the container can carry (its maximum weight below the container's max load weight), with an `IllegalArgumentException`; before, the cost-aware strategies threw while packing, as soon as such a container was tried with a heavier load, also a container type which was not chosen. New API: `ContainerCostCalculator.getMaximumWeight()`, the largest load weight which has a cost (inclusive), which custom calculators must implement; every built-in calculator takes a maximum weight, `Long.MAX_VALUE` unless given (`LinearBucketWeightContainerCostCalculator` has a builder for it). The bucket calculators' `getMaximumWeight()` now returns at most one less than the end of the last bucket (before, the exclusive end). See [container costs](docs/container-costs.md#calculators).
     * Documentation: the javadoc of `withMaxLoadWeight(..)` and `withMaxLoadPressure(..)` (`Box` and `BoxStackValue` builders) said that a max load pressure takes precedence over a max load weight, and that the pressure gives a weight limit of pressure × area of the top. The packagers and the validators check both limits when both are set, and the pressure at each contact with a box on top; the javadoc, `README.md` and `FEATURES.md` now say so. Results do not change.
     * New API: `FullSupportPlacementControls.createStackSupportIndex()` lets a subclass supply the index which the support of candidates is checked with (for example one which counts or caches); before, the index was a final field set to a `new StackSupportIndex()`.
     * The `Box` and stack value builders refuse a negative max load weight, pressure or box count (other than -1, no limit), and a max load pressure which is not a number, when they build, with an `IllegalStateException` naming the value. Before, such a limit was accepted: a box with a negative max load pressure or box count was placed with nothing on it and still rejected by the validators, and a box with a negative max load weight was never placed.
     * Plain and largest area fit first packagers, and the fast largest area fit first packager (2D points): a free point which a placement cuts in place is removed when it is then within the free point just before it, as it already was when within an earlier point. Such points survived, so the free points differed from those of the same placements with copied points (as with groups), and some placements change.
     * Free points: a point which a placement cuts is removed when no remaining box fits in it (less area, or less volume, than the smallest remaining box), whether the points are cut in place (plain and largest area fit first packagers) or copied (brute force packagers, and groups). Before, the two applied the limits differently, so they kept different points for the same placements (no box fitted in the extra points). The flat search of `accelerator-core` and the OpenCL kernel of `tornado-accelerator` apply the same rule (the kernel change is untested here: it needs a run on a device). See [point calculators](docs/point-calculators.md#minimum-area-and-volume).
     * Fast largest area fit first packager (2D points): a point which a placement cuts in place is removed when another point contains it, as its copy is (the copying variant, `DefaultPointCalculator2D(true, ..)`, is unchanged), also beside a supported placement and when a placement cuts it in two. The 2D points cut in place and the copied points are now the same after every placement; before, they differed for the same placements. Version 4 does the same from 4.2.7.
     * 2D points, the copying variant (`DefaultPointCalculator2D(true, ..)`): beside or in front of a supported placement, the copies of the cut points no longer overflow the list of new points; before, more new points than there were points before the placement (possible, as the copies come after the moved points) threw an `ArrayIndexOutOfBoundsException`. No packager uses this variant.
     * Identical-only (`withMaxLoadIdenticalBoxCount(..)`, `withMaxLoadIdenticalOnly(true)`) means that no box of another `Box` touches the top of the box, in the packagers and in `IdenticalBoxOnlyLoadValidator`; boxes higher up are not restricted by it. Before, the validator compared box items, so it rejected the packagers' results which stack two box items (or box item groups) of one box, and it checked the whole stack above, so it rejected results where a box of another type rests on a box of the same type, in a rotation without the limit, on an identical-only box. The packagers no longer refuse to put a box on an identical-only box of its type when the boxes it would carry are of another type (they rest on the new box, not on the identical-only box). Results change only for boxes whose rotations differ in the limit.
     * Plain and LAFF packagers without load limits: each free point is tried with every rotation of a box before the next point, as with load limits (and as in 4.x); before, each rotation was tried at every point before the next rotation. Ties between positions are decided by this order, so placements change for many orders (over 1200 random orders, about as many orders are fully placed as before), and a load limit which never binds no longer changes where boxes are placed.
     * The allocation feasibility check of the ordered, parallel and brute-force container packing strategies (`ContainerAllocationPlanner.canAllocate(..)`) stops its search after 100,000 steps, and then lets the packing go ahead, as without the check; before, an order which fills the containers almost exactly (for example 54 boxes of 37 sizes, 6239 of the 6240 volume units of four containers) could keep it busy until the deadline, or forever without one.
     * Plain and LAFF packagers with full support and load limits: the positions on top of a single box below (tried when no box is fully supported at a free point) are chosen as without load limits. Each position is now checked for insertion (box item order, groups, extraction orders, obstacles) before the best one is chosen, so a better position which cannot be inserted no longer hides one which can; and a placement ranking which reads the box item of a candidate no longer gets none.
     * Performance: with full support required, the plain and LAFF packagers place boxes on top of a single box below (when no box is fully supported at a free point) faster: candidates are compared before their support is checked, and only the boxes with their top at the right height are visited. Results do not change. New benchmark `FullSupportFallbackBenchmark`.
 * 5.2.1:
     * Accelerators (experimental): new artifact `accelerator-test-suite` with the tests of the flat search, for ports of it; `accelerator-core` no longer has a jar of its tests.
     * Accelerators (experimental): the tree search of `FlatEngine` does not search a state twice when any best arrangement will do (`withStateCache(0)` switches it off), see [accelerated brute force](docs/heuristics/accelerated-brute-force.md#not-searching-a-state-twice). The packagers confirm such a winner by its count, volume and weight. A state is the free points and the boxes remaining; `withStateCachePlanes(true)` adds the placements which support the points, which is slower and the same value by construction.
     * Accelerators (experimental): `FlatEngine` closed during a search (by the interrupt of the search, or by another thread) ends the search with an `IllegalStateException`; before, the search could wait forever for work which no longer ran. The contract of `BruteForceAccelerator.close()` says so, and the test suite checks it for ports.
     * `Box` and `Container` builders reject a size (or load size) below one in any direction with an `IllegalStateException`; before, such a box was packed.
     * `FlatProblem.of(..)` rejects a negative limit.
 * 5.2.0:
     * Brute force tree search, on by default. Returns any arrangement of the best value; `withTreeSearchAnyBest(false)` keeps the 5.1 result.
     * New API: `FastBruteForcePackager.withThreads(..)`.
     * Performance: Brute force packagers 2-3x faster, far more where the first box orders do not place all boxes.
     * Accelerators (experimental): new `accelerator-core` and `tornado-accelerator` modules run the brute force search on threads or a GPU.
 * 5.1.0:
     * New API: `PointCalculator.addLast(..)` places the final box without updating the free points.
     * Performance: Packagers are up to 6% faster, validation up to 16%, and point calculation up to 17%.
 * 5.0.0: Major release. Breaking changes. A ton of new features. Assisted by AI. 
     * Box load constraints: 
        * max load weight
        * pressure
        * box count
        * identical boxes only
     * Support calculation + full support for plain and LAFF packagers; full support for the brute-force packagers
     * Container costs and container packing strategies (ordered, parallel, allocation, brute force), and custom container packing strategies
     * Deliveries: 
        * extraction order (for example the stops of a route) 
        * container priority (for example urgent boxes in the first containers) of box items and groups
     * Visualizer: result summaries and comparison of several results, validation reasons on the boxes, colour modes for groups, support, load and extraction order, and the centre of gravity
     * Composite packager: Cheap packagers first, costly packagers only where needed
     * Virtual box: Combine multiple boxes into one to simplify the packaging.
     * Substantially faster point calculation, placement search, support calculation and load validation (see [jmh/PERFORMANCE.md](jmh/PERFORMANCE.md))
     * The 4.x implementation is [retained for testing](legacy/v4/README.md): 5.0 is verified against it with equivalence and golden-master tests and 10,000-order comparisons
     * Breaking changes and behaviour changes against 4.x: see [legacy/MIGRATION-v4-TO-v5.md](legacy/MIGRATION-v4-TO-v5.md)
 * 4.2.1: `Placement` can now be added anywhere within a `Point` (not only at the point origin).
 * 4.2.0: Obstacles.
 * 4.1.x: Validator.
 * 4.0.x: Major rewrite. Breaking changes.
     * Support for packaging groups
     * Various ways to control packaging:
        * Manifest controls (box vs box, box vs container)
        * Point controls (points per box)
        * Placement controls (select best box + point)
     * Minor visualizer improvements
 * 3.0.11: Use `BigInteger` to sanity-check max volume / max weight, calculate real remaining max volume.
 * 3.0.10: Fix module info, bump dependencies.
 * 3.0.9: Fix point support bug which resulted in invalid packaging result
 * 3.0.8: Visualization fix
 * 3.0.4-3.0.6: Fix issue #689
 * 3.0.3: Fix module info
 * 3.0.2: Make Plain Packager prefer low z coordinate over supported area.
 * 3.0.1: Various performance improvements.
 * 3.0.0: Support max number of containers (i.e. per container type). Use builders from now on. Various optimizations.
 * 2.1.4: Fix issue #574
 * 2.1.3: Fix null-pointer
 * 2.1.2: Tidy up, i.e. remove warnings, nuke some dependencies.
 * 2.1.1: Improve free space calculation performance
 * 2.1.0: Improve brute force iterators, respect deadlines in brute for packagers.
