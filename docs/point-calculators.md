# Point calculators

`PointCalculator` tracks placements and the free points available for the next box. Ordinary `add(..)`
updates both. When placing the final box, use either terminal overload:

```java
Point point = calculator.get(0);
calculator.addLast(point, placement);
// Or: calculator.addLast(0, placement);
List<Placement> result = new ArrayList<>(calculator.getPlacements());
long volume = calculator.calculateUsedVolume();
long weight = calculator.calculateUsedWeight();
calculator.clear();
```

The placement must fit within the selected point, as with `add(..)`. Terminal insertion includes the placement
in history and used volume/weight. The built-in 1D, 2D and 3D calculators skip free-space calculation.
Free-point queries are unspecified after `addLast(..)`; clear the calculator or restore a saved search state
before using those points or adding another placement. Mark/reset calculators can restore a state saved
before terminal insertion. The brute-force stacks also record the selected point, so `getPoints()` includes it,
and restore the state before it with `redo()` or `pop()` (`PointCalculator3DStack`) or `setStackSize(..)`
(`FastPointCalculator3DStack`).

The interface provides default methods which delegate to ordinary `add(..)`, so existing custom calculators
remain compatible. They can override the methods to skip free-space calculation under the same contract.

## Minimum area and volume

`setMinimumAreaAndVolumeLimit(area, volume)` gives the calculator the smallest area (x times y, of any box in any rotation)
and the smallest volume of the boxes which remain to be placed. A free point with less area, or less volume, can hold
none of them, and is removed: when the limits are set, and when a placement cuts a free point. The packagers update the
limits as boxes are placed. The 3D calculator applies the rule in the same way whether it cuts its points in place (the
plain and largest area fit first packagers) or copies them (the brute force packagers, and groups), and the two give the
same free points for the same placements. The 2D calculator has the area limit only; there too, the points cut in place and
the copied points are the same (a point cut in place is handled exactly as its copy would be).
