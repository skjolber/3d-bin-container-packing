# shadowed-v4

Version 4 of this library (the `api`, `points` and `core` artifacts) with its packages moved from
`com.github.skjolber.packing` to `com.github.skjolber.packing.v4`, so that 4.x and 5.x can run side by side in one JVM.
Without the move, the two versions have the same class names and cannot be on the same classpath.

```java
// 5.x
com.github.skjolber.packing.ep.points3d.DefaultPointCalculator3D calculator;
// 4.x
com.github.skjolber.packing.v4.ep.points3d.DefaultPointCalculator3D reference;
```

The module has no code of its own: the build takes the released 4.x jars from Maven Central and relocates them.
It uses 4.2.6, which has the first fixes to the free points of 5.2.3: a point which a placement cuts is removed when it is
then within the point just before it, and points cut in place and copied points are kept by the same rule for the minimum
area and volume (a cut point below either limit is removed). With 4.2.5, the 3D coverage check fails where the test lowers
the limits: 4.2.5 kept some cut points below one of the limits, which 5.x has dropped.

5.2.3 also makes the 2D points which are cut in place the same as the copied points. Version 4 does so from 4.2.7: until
this module uses 4.2.7, the 2D points are compared by the free space which they cover, as the 3D points are, and exact 2D
parity returns with 4.2.7.

To upgrade an application from 4.x to 5.x, see the [migration guide](../MIGRATION-v4-TO-v5.md); this module is for tests only.

## Why

Tests compare 5.x with 4.x on the same input: where 5.x is meant to behave as 4.x did, 4.x is the reference.

- `PointCalculatorVersion4ComparisonTest` in `points` gives both point calculators the same random placements and requires,
  after every placement, the same free points in 2D (with 4.2.6: that the 5.x points cover the free space, see above), and in
  3D that the union of the 5.x points covers every free point of 4.x (and `PointCalculatorVersion4ComparisonIT` many more). Exact 3D point parity ended when the moved points got a
  canonical total order (see `CustomIntXComparator`): 4.x left the order of equal keys to a quicksort. The free space is
  identical, but may be tiled into different maximal points; a 4.x point can be covered by several 5.x points, not by one.
  4.x points below the minimum area or volume limit in force are exempt, as no remaining box fits into them (4.2.5 kept some
  which 5.x dropped: in 4,000 random sequences, 28 checks in 2 sequences, always below the limits).
- The brute force differential tests in `core` (package `packer.bruteforce.reference`) use the 4.x brute force search for a
  single container and its permutation and rotation iterator as the reference, through `Version4Reference`: the 5.x
  iterators must enumerate the same states, and the 5.x searches must find packings as good. `ReferenceGoldenMasterTest`
  pins the reference to known 4.x results.

The `*IT` classes run with `mvn -P slow-tests verify`.

The module is not published. Use it as a `test` dependency only:

```xml
<dependency>
	<groupId>com.github.skjolber.3d-bin-container-packing</groupId>
	<artifactId>shadowed-v4</artifactId>
	<version>${project.version}</version>
	<scope>test</scope>
</dependency>
```

The two versions share no objects: build the input for each version with its own classes, for example a 4.x `Box` with
`com.github.skjolber.packing.v4.api.Box.newBuilder()`, and compare the results by their values.

## Version

The 4.x version is set literally on the three dependencies in this module's `pom.xml` (a version property does
not work here: the release plugin refuses to release a reactor artifact which is depended upon with a property
resolving to another version). To try another 4.x build, for example a snapshot installed locally with
`mvn install` on the 4.x branch, edit the versions temporarily:

```sh
sed -i 's|<version>4.2.6</version>|<version>4.2.7-SNAPSHOT</version>|' legacy/v4/pom.xml
./mvnw -B -ntp -Dmaven.build.cache.enabled=false -pl points -am test
```

Do not commit a snapshot version: the CI build cannot resolve a snapshot which only exists in a local repository.
After changing the version, run the tests of `points` and `core` with the slow tests; `ReferenceGoldenMasterTest` shows whether
the brute force results of 4.x changed.

## How it is built

- `maven-shade-plugin` merges the 4.x `api`, `points` and `core` jars and relocates their packages. It leaves out their
  `module-info.class` (which names the 5.x modules) and does not include eclipse-collections, which both versions use in
  the same version.
- The 4.x artifacts are optional dependencies, so they are not passed on to the modules which use this one, where they
  would clash with the 5.x classes. eclipse-collections is a normal dependency.
- The relocation runs in the `process-classes` phase, and the relocated classes are unpacked into `target/classes`:
  in a build which stops before `package` (such as `mvn test`), Maven gives the modules which depend on this one
  `target/classes` instead of the jar. For the shade plugin, the (empty) jar is created early in the same phase.
- Javadoc, sources, Moditect and publishing are switched off.

Users who want to run 4.x next to 5.x while migrating can relocate 4.x the same way in their own build, with the shade
plugin configuration in `pom.xml`.
