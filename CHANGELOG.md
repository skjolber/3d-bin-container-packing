# Changelog

 * 5.3.1:
     * A container item with more than 16 initial points, for example the free points around the obstacles of its container, no longer makes the packagers throw an `ArrayIndexOutOfBoundsException`.
     * Obstacles which fill their container are refused with an `IllegalStateException`, rather than the container packed as if it were empty (with the boxes inside the obstacles).
     * Initial points given for a container with obstacles are refused with an `IllegalStateException` if the free space of one overlaps an obstacle. Before, a box could be placed inside the obstacle.
     * Brute-force packagers, also the accelerated ones: a container item without obstacles or initial points is packed as an empty container, rather than from the initial points (given, or around the obstacles) of a container item tried before it in the same packaging. `DefaultPointCalculator3D.clearToSize(dx, dy, dz, initialPoints)` clears to a container with or without initial points.
     * A container type takes the result packed for another container type (`PackagerSession.peek(..)`) only where the boxes can be put into it as they are: a container loaded from the top or through the door only a result packed for the same access, and none of its obstacles may rest on a box or be in its path. Before, a box could end up behind or under an obstacle of the container, or the boxes in an order in which they cannot be loaded ([insertion order](docs/insertion-order.md#another-container-type)).
     * Performance: the tree search of the brute-force packagers also rules out the loads which cannot fit the container wherever the boxes are placed (`BruteForceTreeGrid`), which makes searches of tight containers several times faster, and which of the arrangements of the best value is returned can change, see the [grid bound](docs/heuristics/brute-force.md#grid-bound).
     * The ordered, parallel and brute-force container packing strategies return the containers which hold all the boxes when a deadline (or another interrupt) ends their search for better ones, rather than a timeout without a result.
     * Performance: the positions of the boxes already placed count in the grid bound together, not only each on its own, so the tree search of the brute-force packagers takes fewer steps in tight containers.
     * New API: `withMaxSteps(..)` on the builders of the brute-force packagers ends a search after a number of steps, as a deadline which does not depend on the speed of the machine, see [complexity and limits](docs/heuristics/brute-force.md#complexity-and-limits).
     * Performance: in containers with equal sides, `BruteForcePackager` and `ParallelBruteForcePackager` search only one of the rotations of the first box which mirror each other, see [mirrored arrangements](docs/heuristics/brute-force.md#mirrored-arrangements).
     * Performance: `BruteForcePackager` shows much sooner that up to 10 boxes do not fit a single container (or the last one), from which boxes are beside each other rather than from their positions, and which arrangement of the boxes, or which of the containers of equal cost, is returned can change. With the container strategies which plan by allocation (`FewestContainersFitContainerPackingStrategy`, `LowestCostFitContainerPackingStrategy`) it also finds packings which were missed, since another container is tried when the last one does not hold all the boxes. New API: `withRelationSearch(false)` on its builder turns this off, see [relations](docs/heuristics/brute-force.md#relations).
     * Accelerators (experimental): the tree search of `FlatEngine` and of the TornadoVM accelerator prunes with the same bound.
     * Visualizer (experimental): a new application, `visualizer/instructions`, shows a result as packing instructions for a person: products with codes, pages of pictures, text only for the steps which need it, and one step alone with the boxes around it moved apart. See [docs/visualizer.md](docs/visualizer.md#packing-instructions).
     * Visualizer: the JSON has the picture and the vendor of each box, from the box properties `image` and `vendor` (`DefaultPackagingResultVisualizerFactory.IMAGE_PROPERTY` and `VENDOR_PROPERTY`), for example of a product in a web shop.
     * Visualizer: the JSON tells which sides of each box may face down the way it is placed (`sidesDown`), and the viewer shows which face to place up for the selected box (for example "front face up").
 * 5.3.0:
     * The LAFF packagers no longer throw a `RuntimeException` for a box item group which is heavier than the max load weight of a container with `Order.CHRONOLOGICAL`.
     * With full support, the LAFF packagers place the first box of a level on a box below, away from the corner of the level, when it is fully supported only there, instead of closing the container.
     * New API: the cost calculators of `com.github.skjolber.packing.cost` can be read back (`getVolume()`, `getBuckets()`, and the getters of `LinearBucketWeightContainerCostCalculator`).
     * The result builders refuse a box item with a count of zero or less, also within a box item group, with an `IllegalStateException`.
     * Accelerators (experimental): `AcceleratedBruteForcePackager` and `AcceleratedFastBruteForcePackager` check the boxes for load limits without copying the container.
     * The placement comparators which rank by support compare the supported share of the area exactly, not as a double.
     * Container costs: a container item refuses a cost calculator without a cost for every load the container can carry, as given by the new `ContainerCostCalculator.getMaximumWeight()` (inclusive, `Long.MAX_VALUE` unless a calculator overrides it) ([container costs](docs/container-costs.md#calculators)).
     * Documentation: the javadoc of `withMaxLoadWeight(..)` and `withMaxLoadPressure(..)` says that both limits are checked when both are set, and the pressure at each contact with a box on top.
     * New API: `FullSupportPlacementControls.createStackSupportIndex()` lets a subclass supply the index which support is checked with.
     * The `Box` and stack value builders refuse a negative max load weight, pressure or box count (other than -1, no limit), and a max load pressure which is not a number, with an `IllegalStateException`.
     * Plain, LAFF and fast LAFF packagers: a free point which a placement cuts in place is removed when it is then within the free point just before it, so some placements change.
     * Free points: a point which a placement cuts is removed when no remaining box fits in it by area or by volume, the same way whether the points are cut in place or copied, also in `accelerator-core` and `tornado-accelerator` ([point calculators](docs/point-calculators.md#minimum-area-and-volume)).
     * Fast LAFF packager (2D points): a point which a placement cuts in place is removed when another point contains it, so the points cut in place and the copied points are the same after every placement, as in 4.2.7.
     * 2D points, the copying variant (`DefaultPointCalculator2D(true, ..)`, used by no packager): the copies of the cut points beside or in front of a supported placement no longer throw an `ArrayIndexOutOfBoundsException`.
     * Identical-only (`withMaxLoadIdenticalBoxCount(..)`, `withMaxLoadIdenticalOnly(true)`) means that no box of another `Box` touches the top of the box, in the packagers and in `IdenticalBoxOnlyLoadValidator`, which now accepts the packagers' results.
     * Plain and LAFF packagers without load limits try each free point with every rotation of a box before the next point, as with load limits and in 4.x, so placements change where positions tie.
     * The allocation feasibility check of the ordered, parallel and brute-force container packing strategies stops after 100,000 steps and lets the packing go ahead, so an order which fills the containers almost exactly no longer keeps it busy until the deadline.
     * Plain and LAFF packagers with full support and load limits choose the positions on top of a single box below as without load limits, checking each for insertion before the best is chosen.
     * Performance: with full support required, the plain and LAFF packagers place boxes on top of a single box below faster, with the same results (new benchmark `FullSupportFallbackBenchmark`).
 * 5.2.1:
     * Accelerators (experimental): new artifact `accelerator-test-suite` with the tests of the flat search for ports of it, instead of a jar of the tests of `accelerator-core`.
     * Accelerators (experimental): the tree search of `FlatEngine` does not search a state twice when any best arrangement will do (`withStateCache(0)` switches it off), see [accelerated brute force](docs/heuristics/accelerated-brute-force.md#not-searching-a-state-twice).
     * Accelerators (experimental): `FlatEngine` closed during a search ends the search with an `IllegalStateException` instead of waiting forever.
     * `Box` and `Container` builders reject a size (or load size) below one in any direction with an `IllegalStateException`; before, such a box was packed.
     * `FlatProblem.of(..)` rejects a negative limit.
 * 5.2.0:
     * Brute force tree search, on by default, which returns any arrangement of the best value (`withTreeSearchAnyBest(false)` keeps the 5.1 result).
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
