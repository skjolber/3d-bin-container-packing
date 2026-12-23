# Brute-force packagers

`BruteForcePackager` and `FastBruteForcePackager` search the box orders and rotations of each container. The best arrangement
they find wins, but the work grows exponentially, so they are for a low number of boxes.

 * [Algorithm](#algorithm): what is searched
 * [Tree search](#tree-search): how the search avoids placing the same boxes twice
 * [Pruning](#pruning): how the search skips what cannot give a better result
 * [Variants](#variants): which packager to use
 * [Complexity and limits](#complexity-and-limits): deadlines and step limits

## Algorithm

There is no logic for selecting the best box or rotation. The packagers run through all permutations of the boxes, and for
each permutation through all rotations:

 * `BruteForcePackager` tries each box in each rotation at each free point.
 * `FastBruteForcePackager` tries each box in each rotation, at the best free point for that rotation only.

```
orders:        a b c   a c b   b a c   b c a   c a b   c b a       every permutation of the boxes a, b, c

one order:     a  in each rotation, at each free point              (the fast packager: at the best free point of the rotation)
               └─ b  in each rotation, at each free point left
                  └─ c  in each rotation, at each free point left   a leaf is an arrangement; the best by the result comparator wins
```

The free points are where the boxes placed so far leave room for another one. For one step of an order:

![Box a leaves two free points. BruteForcePackager tries box b in both rotations at both, FastBruteForcePackager in both rotations at the best one](../images/brute-force-free-points.svg)

A container gets the best arrangement by the result comparator. Which orders are searched depends on the box item order:

| Box item order | Orders searched |
|---|---|
| `Order.NONE` | Every permutation of the boxes. With container priorities, the boxes are only permuted within each priority. |
| `Order.CHRONOLOGICAL` | The given order only. Each box must be insertable after the boxes before it. |
| `Order.CHRONOLOGICAL_ALLOW_SKIPPING` | As `CHRONOLOGICAL`, but each box (or box item group) can also be skipped, and waits for a later container. |

For box item groups without a box item order, the packagers also search the orders of the groups, see
[deliveries](../deliveries.md#packager-support) and [FEATURES.md](../../FEATURES.md#packing-algorithms).

## Tree search

Many orders start with the same boxes. A loop over the orders places those boxes again for every order. By default
(`withTreeSearch(true)`) the orders are searched as one tree instead (`BruteForceTreeSearch`):

 * A **node** is a prefix: the boxes placed so far, each in a rotation and at a position.
 * Its **children** are the remaining boxes, in each rotation, at each candidate position.
 * A **leaf** is an arrangement: the boxes of an order, until one has no position.

So each prefix is placed once. With the boxes a, b and c, the loop places each of them first in two orders, the tree only once:

```mermaid
flowchart TB
    subgraph loop["Loop over the orders"]
        direction TB
        l1a[a] --> l1b[b] --> l1c[c]
        l2a[a] --> l2c[c] --> l2b[b]
        l3b[b] --> l3a[a] --> l3c[c]
        l4b[b] --> l4c[c] --> l4a[a]
        l5c[c] --> l5a[a] --> l5b[b]
        l6c[c] --> l6b[b] --> l6a[a]
    end
    subgraph tree["Tree"]
        direction TB
        root((root)) --> a[a]
        root --> b[b]
        root --> c[c]
        a --> ab[b]
        a --> ac[c]
        b --> ba[a]
        b --> bc[c]
        c --> ca[a]
        c --> cb[b]
        ab --> abc[c]
        ac --> acb[b]
        ba --> bac[c]
        bc --> bca[a]
        ca --> cab[b]
        cb --> cba[a]
    end
    loop ~~~ tree
```

The candidate positions are the same as in the loop: for `BruteForcePackager` all free points where the box fits, or those of
the point filter, and for `FastBruteForcePackager` the best point per rotation.

### Any best arrangement, or the first one

Several arrangements can be equally good by load volume, then weight, then number of boxes. Which of them is returned depends
on `withTreeSearchAnyBest(..)`:

```
exact:      a b c → a c b → b a c → ...     lexicographic order; ends at the first order which places all boxes
any best:   c ... → b ... → a ...           largest box first; ends at the first arrangement which places all boxes,
                                            and skips prefixes which can at most tie the best
```

 * **`true`, the default:** any of them. The search ends at the first arrangement which places all boxes, tries the largest boxes
   first, and does not expand prefixes which can at most tie the best.
 * **`false`:** exactly the one the loop returns: of the equally good arrangements, that of the first order, with its first
   rotations and positions.

The difference is large where all boxes fit, but not in the first order. On the Bouwkamp benchmark (squared squares), any best
arrangement is found 260 times faster by `BruteForcePackager`, and 12 times faster by `FastBruteForcePackager`.

### Settled orders

An order is **settled** when no other path through it can give a better result. The tree keeps track of the settled orders, and
expands a prefix only while an order through it is open. In lexicographic order, the orders through a prefix are a block, so they
can be settled together:

![Five steps of a search with the boxes a, b and c, and which of their six orders are settled after each](../images/brute-force-settled-orders.svg)

 * **Settled:** every box which fits the load limits is placed (steps 2 and 3), or the [bound by load](#bounds) shows that the
   prefix cannot beat the best arrangement (steps 4 and 5). This holds wherever the boxes are placed. Step 4 can still tie, so
   `withTreeSearchAnyBest(false)` searches it, too.
 * **Still open:** a box has no position (step 1). It may have one when the boxes before it are placed in another way.

When not all boxes fit the load limits, the largest boxes are tried first, so that a strong arrangement is found early. Once
an arrangement places all boxes, a search for the arrangement of the loop starts again in lexicographic order, where the first
full arrangement ends it. When all boxes fit the load limits and the first full arrangement wins, no table of settled orders
is needed.

### Bounds

The tree skips a prefix when nothing which starts with it can beat the best arrangement so far. There are two bounds:

 * **By load.** The prefix, plus the best selection of the remaining boxes within the load limits, must beat the best. This is
   computed once per selection of remaining boxes. The [grid bound](#grid-bound) also rules out selections within the load
   limits which cannot fit the container.
 * **By free space.** The free space of a node is kept as maximal empty spaces. A box fits the free space if and only if it
   fits one of them, so a box type which fits none, in any rotation, cannot be placed anywhere below the node. The prefix plus
   the boxes of the other types must then beat the best. This depends on the positions, so it skips the node, but does not
   settle its orders: they stay open on other paths.

Steps 4 and 5 of the [settled orders](#settled-orders) are skipped by load. Here the bound by load is not enough, but the bound by
free space is:

![Boxes a and b are placed, and c fits none of the maximal empty spaces. By load the volume could still be 23, by free space only 14, which is less than the best so far, 19](../images/brute-force-bounds.svg)

The free points cannot replace the maximal spaces, since a later box can add a point which no earlier point covered, such as a
bar across two boxes.

Computing the spaces takes time, so the bound by free space is only used where it is likely to pay off:

 * It is checked when the first child of a node is about to be placed, so a dead end never pays for it.
 * It is checked only where three more of the smallest remaining boxes fit the load which is left, so that a cut saves a subtree.
 * A search gives it up when fewer than one node in sixteen checked is cut.
 * It is not used with box item groups. There a box must be insertable after the groups before its own, so a free point which
   holds it is no sign that it can be placed.
 * The spaces are computed last. A box type is first looked for at the free points, then in the space which held it at the
   node above, then in the nearest spaces already computed.

### When the tree is used

The tree is used for `Order.NONE` without container priorities, with the default result comparator. The loop is used instead:

 * for other orders, container priorities or comparators
 * with `withSkipReversePermutations(..)`
 * for fewer boxes than `withTreeSearchMinBoxes(..)` (default 6), where the loop is quicker
 * when there are too many different selections of the boxes (over 2^18)
 * always with `withTreeSearch(false)`

Box item groups keep their sequence in the tree: the children of a node are the remaining boxes of the first group which has
any left. When the orders of the groups are searched too, the tables of the tree are kept from one group order to the next,
and only the bound and the settled orders are reset.

With box load limits, removing a box subtracts its share from the loads below, which leaves a small floating-point error. The
searches therefore save the loads which a placement changes, and restore them exactly. A box which is exactly at a load limit is
then placed the same way on every path.

## Pruning

Combinations which cannot give a better result are skipped where possible. In all the searches:

 * permutations
   * two or more boxes have the same dimensions
   * permutations which mutated at a previously unreachable index
 * rotations
   * two or more sides have the same length
   * rotations which mutated at a previously unreachable index

`BruteForcePackager` and `ParallelBruteForcePackager` can also skip reverse-equivalent permutations
(`withSkipReversePermutations(..)`); see [FEATURES.md](../../FEATURES.md#packing-algorithms) for when the skip applies.

The tree search has three more ways:

| | Shows that | Used by |
|---|---|---|
| [Grid bound](#grid-bound) | a selection of boxes can never fit together | all the tree searches |
| [Mirrored arrangements](#mirrored-arrangements) | an arrangement is the mirror image of another | `BruteForcePackager`, `ParallelBruteForcePackager` |
| [Relations](#relations) | all the boxes fit, or do not fit | `BruteForcePackager` |

### Grid bound

Boxes can be too large to fit together even when their volumes are not. In a 6 by 6 square, a 4 by 4 square always contains
the centre, and a 3 by 3 square at least touches it. So the two cannot fit together, even though their areas are only 25 of 36.
Four 3 by 3 squares do fit: all of them touch the centre, and none contains it.

![The 4 by 4 square covers the centre and the 3 by 3 square touches it, so together they need two points where there is one. Four 3 by 3 squares need only one](../images/brute-force-grid-bound.svg)

`BruteForceTreeGrid` counts points in the same way. It is made after 64 nodes, for a search without groups and with at most
4096 different selections of the boxes:

 1. Up to four evenly spaced marks are put on each axis, or the ordinary length of the axis is used. Together they make a grid.
 2. For each box, the fewest points it must cover in any allowed rotation are counted. The boxes do not overlap inside, so their
    counts add up. One box can count the points on its boundary too, since these are not inside any other box. The largest such
    increase is used.
 3. Selections which need more points than the grid has are ruled out. From the rest, the best completion of each prefix is found,
    by volume, weight and number of boxes.

A selection which passes can still fail to fit.

On an axis of length `D` with `k > 0` marks spaced `D / (k + 1)` apart, a box of length `s` covers at least
`ceil((k + 1) * s / D) - 1` marks strictly inside and at least `min(k, floor((k + 1) * s / D))` including its ends.
For example, with a single mark at 3 on an axis of length 6, a side of length 3 can stop at the mark, but a side of
length 4 must cross it. The counts of the three axes are multiplied for each rotation, before the minimum over the rotations is
taken.

**Positions.** On a nearly full grid, the position of a box can also be ruled out. If a better load needs at least 11 of 12
points, there is one to spare. A box which needs at least two points may then cover at most three, including its boundary. The
boxes placed share what is to spare: if the first covers three points inside it, the next box may cover no more than its fewest.
This skips that position only, and other positions of the same order stay open.

Grids with little to spare (at most an eighth of the points) are checked for every box. Those with up to half of the points to
spare are checked only while four or more boxes are still to be placed, where skipping a position saves most.

### Mirrored arrangements

In a container with two equal sides, exchanging the axes of those sides mirrors an arrangement: it holds the same boxes. So the
tree places the first box in only one rotation of each pair which mirror each other, and in a cube in only one of its six.

![An arrangement which starts with box a is mirrored along the diagonal to one which starts with a in its other rotation: only the first is searched. In a cube, one of the six rotations is](../images/brute-force-mirrored.svg)

Two sides are exchanged only where that mirrors the whole problem:

 * the rotations of every box allow it
 * there are no obstacles, initial points, point filter, box load limits, extraction orders or box item groups
 * with full support, only the width and the depth are exchanged, since a box is supported from below
 * any arrangement of the best value will do (`withTreeSearchAnyBest(true)`, the default)

`FastBruteForcePackager` tries one point per rotation, which need not be the mirrored one, so it searches all rotations.

### Relations

It is often quick to find an arrangement of all the boxes, but slow to show that there is none, since every position must be
tried. `BruteForceTreeRelations` answers the question without positions. It uses that two boxes which do not overlap are
**beside each other** along at least one axis: one ends before the other starts. That axis is their **relation**.

The search chooses a rotation for each box, and a relation for each pair of boxes. Boxes which are all beside each other along the
same axis are a **row**, and a choice which makes a row longer than the container is refused, together with everything which would
follow from it. With three boxes, in the rotations shown:

![Boxes a and b fit along the width, and so do a and c. Then b and c do not, since a, b and c would be a row which is too long, but they fit along the depth](../images/brute-force-relations-choices.svg)

When every pair has a relation, the boxes are put in order along each axis, which gives their positions. One set of relations
stands for all the arrangements which have them, so there is far less to try:

![The relations of a, b and c as a graph, the arrangement they give, and four others with the same relations, which are not tried](../images/brute-force-relations-positions.svg)

After 2000 choices, rotations are also refused by a bound on the volumes.

The two searches work together, since the search of the positions is often the first to find an arrangement:

```mermaid
flowchart LR
    positions["Search the positions<br/>up to 1000 nodes"]
    relations["Search the relations<br/>up to 2 million choices"]
    continued["Continue with the positions<br/>from where they were left"]
    result([Result])
    positions -->|undecided| relations -->|undecided| continued --> result
    positions -->|done| result
    relations -->|all the boxes fit,<br/>or they do not| result
```

It is used once per container searched, only where the answer to "do all the boxes fit?" is all that is needed:

 * An arrangement of only some of the boxes is of no use: they must all go into one container, or into the last one allowed.
 * There are at most 10 boxes, and the [tree is used](#when-the-tree-is-used), which by default is from 6 boxes.
 * Only the sizes and rotations of the boxes matter. There is no full support, box load limit, obstacle, initial point, point
   filter, box item group, extraction order or container priority.
 * Any arrangement of the best value will do (`withTreeSearchAnyBest(true)`, the default).

`withRelationSearch(false)` turns it off. For what it means for a step limit, see [complexity and limits](#complexity-and-limits).

## Variants

 * `BruteForcePackager`: all box orders, rotations and placement positions. A `BruteForcePointIteratorFilter` can rank fitting points and use a different point limit at each placement step. Set it with `withPointFilter(..)`.
 * `FastBruteForcePackager`: each rotation at its best point only. The point is chosen by a `FastBruteForceBoxStackValuePointComparator` (`withPointComparator(..)`). With `withThreads(..)` (or `withExecutorService(..)`), a container with many orders is searched as one tree with work stealing, as the [parallel brute-force packager](parallel-brute-force.md) does: on the calling thread, which the threads join once the search has gone on for a while; a complete result stops the other threads.
 * `ParallelBruteForcePackager`: the same search on several threads, see [parallel brute-force](parallel-brute-force.md).
 *  `AcceleratedFastBruteForcePackager` (module `accelerator-core`), a `FastBruteForcePackager` with an accelerator (`withAccelerator(..)`): the box orders are searched by a `BruteForceAccelerator`
   (threads, or a device), and only the best box order is placed by the packager, see [accelerated brute force](accelerated-brute-force.md).

All of them search the box orders as a [tree](#tree-search) by default (`withTreeSearch(..)`, `withTreeSearchMinBoxes(..)`), can require full support (`withRequireFullSupport(true)`, see [support](../support.md)), enforce box load limits, and reject manifest and point controls (see [FEATURES.md](../../FEATURES.md#constraints-and-controls)).

## Complexity and limits

The complexity of this approach is [exponential](https://en.wikipedia.org/wiki/Exponential_function), so there is a limit to
the number of boxes which can be packed within a reasonable time. Many real-life problems, such as a good part of online
shopping orders, are within it. With many boxes of different sizes, the search will likely not complete in time.

The worst case can be estimated before packing: the permutation and rotation iterators in
`com.github.skjolber.packing.iterator` count their combinations (`countPermutations()`, `countRotations()`).

The search itself is not recursive, so many identical boxes do not exhaust the thread stack.

### Deadline

Always use a deadline when brute-forcing in a real-time application, with `withInterruptDuration(..)` or
`withInterruptDeadline(..)` on the result builder.

### Step limit

A deadline ends the search earlier on a slower or busier machine. To get the same result every time, limit the steps instead,
with `withMaxSteps(..)` on the builder of the packager. A step is one of:

 * a node of the search: a prefix of placed boxes to continue from, in the tree or in an order of the loop
 * an order which the loop skips
 * 64 choices of the search of the [relations](#relations), which takes up to 31,250 steps before it gives up

All the containers of a packaging operation share the limit. A search which needs more steps is a timeout, as at a deadline.

 * Set a deadline too where time matters, as the time per step depends on the problem.
 * The steps a search takes can change between versions.
 * With several threads the result can vary, since they share the steps.
 * The steps of an accelerator are not counted.

## Tests and benchmarks

 * `BruteForcePackagerTest`, `FastBruteForcePackagerTest`, `BruteForceReversePermutationsTest`, `BruteForceInterruptTest` and `BruteForceBoxItemGroupsTest` in `core`, and the permutation and rotation iterator tests in `core` (package `iterator`).
 * `BruteForceTreeSearchTest`, `FastBruteForceTreeSearchTest` and `ParallelBruteForceTreeSearchTest` in `core`: the tree search against the loop over the orders on random problems (tight problems, full support, point filters, box item groups and box load limits). `BruteForceTreeStats` times the two by hand.
 * `BruteForceTreeRelationsTest` in `core`: the search of the relations against every position in small containers; `BruteForceRelationSearchTest`: where the packager uses it.
 * The differential tests in `core` (package `packer.bruteforce.reference`) compare the searches and iterators with the 4.x brute force, see [legacy/v4/README.md](../../legacy/v4/README.md).
 * `EgyPackagerBenchmark` (small orders), `TychoBenchmark`, `BouwkampCodeBruteForcePackagerBenchmark`, `TightBruteForceBenchmark` (random problems whose boxes do not all fit, where the tree search's bounds decide), `GroupBruteForceBenchmark` (box item groups) and `DeadlineBenchmark` in the `jmh` module; see [jmh/README.md](../../jmh/README.md) and [jmh/PERFORMANCE.md](../../jmh/PERFORMANCE.md).
