# Visualizer Packaging Module

## Purpose
Converts packed containers into the JSON format of `visualizer/api`, for the viewer (`visualizer/viewer`).

## Key Packages
- `com.github.skjolber.packing.visualizer.packaging`
  - `PackagingResultVisualizerFactory`: factory interface
  - `AbstractPackagingResultVisualizerFactory`: writes the JSON to a stream or file
  - `DefaultPackagingResultVisualizerFactory`: converts a `PackagerResult` (or `Container`s), optionally with the free points after each placement

## Comparing results
`visualize(Map<String, PackagerResult>, validation)` writes several named results of the same order (for example from
different packagers); the viewer shows one at a time (key R) with a comparison table. The JSON root is always a list of
results (`PackagingResultsVisualizer`); a single result is a list of one. See `PackagerComparisonVisualizationTest`.

## Product pictures and vendors
A box with the properties `image` (the address of a picture, as text or a `URI`) and `vendor` (`IMAGE_PROPERTY` and `VENDOR_PROPERTY` of
`DefaultPackagingResultVisualizerFactory`, set with `Box.Builder.withProperty(..)`) has them in the JSON, for the packing instructions of the
viewer; for example the image and the vendor of a product in a web shop. Other properties are not written.

## Validation
Results are validated, and invalid results are still visualized: the reasons are logged, the result is marked `valid: false`, and each
placement lists the reasons which concern it (the viewer outlines those boxes in red).
- The boxes' load limits are always validated (the load validators are chosen from the limits present).
- `visualize(result, validator.newResultBuilder().withContainerItems(..).withBoxItems(..).withMaxContainerCount(..))` also validates
  the result against the input (box and container counts, intersections, ...).

## Typical Usage
```java
DefaultPackagingResultVisualizerFactory factory = new DefaultPackagingResultVisualizerFactory(true); // true: calculate points
factory.visualize(result, new File("../viewer/public/assets/containers.json"));
```

## Tests
- `*FactoryTest` classes run in the build. `DefaultPackagingResultVisualizerFactoryTest` compares the JSON for a small sample with
  `visualizer/viewer/src/fixtures/containers.json`, which the viewer's tests parse too. After changing the format, regenerate it with
  `./mvnw -B -ntp -Pdev -pl visualizer/packaging -am -Dtest=DefaultPackagingResultVisualizerFactoryTest -Dsurefire.failIfNoSpecifiedTests=false -Dvisualizer.updateSample=true test`.
- The other tests are scenarios which write `visualizer/viewer/public/assets/containers.json` for viewing. They are excluded from the build;
  run them by hand (IDE, or `-Dtest=...`).
- `ShowcaseScenarios` lists the scenarios of the showcase and of the online demo, each with an id, a title, a text which explains
  it, hints (what to look at or try) and the viewer's colour mode to start in. Show one feature per scenario, with few boxes.
  `ShowcaseVisualizationTest` writes them one after another; `DemoScenariosExport` writes each to its own file, and `index.json`, in
  `visualizer/viewer/public/scenarios` (or `-Ddemo.output=<directory>`). The GitHub Pages workflow runs it; run it with
  `-Dmaven.build.cache.enabled=false` when the export must run, as the build cache skips unchanged tests.

## Dependencies
| Scope   | Artifact |
|---------|----------|
| compile | api, core, points |
| compile | visualizer-api |
| compile | jackson-databind |
| test    | test module, junit-jupiter |
