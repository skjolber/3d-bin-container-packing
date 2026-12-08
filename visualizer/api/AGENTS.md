# Visualizer API Module

## Purpose
JSON data types for packing results, written by `visualizer/packaging` and read by the viewer (`visualizer/viewer`).

## Key Packages
- `com.github.skjolber.packing.visualizer.api.packaging`:
  - `PackagingResultsVisualizer`: the root object (`toJson()`), one or more results under a top-level `results` array
  - `PackagingResultVisualizer`: one result, a list of containers
  - `ContainerVisualizer`, `StackVisualizer`, `StackPlacementVisualizer`, `BoxVisualizer`: a container, its stack, the placements and their boxes
  - `PointVisualizer`: a free point (extreme point) after a placement
- `com.github.skjolber.packing.visualizer.api.VisualizerPlugin`: extension point for extra data

## Architecture Notes
- Plain Jackson beans; the field names are the JSON format.
- The viewer parses the JSON in `visualizer/viewer/src/model.ts` (`parsePackaging`). When changing the format, update the parser and regenerate the shared sample
  (see `visualizer/packaging/AGENTS.md`).
- `PackagingResultsVisualizer.FORMAT_VERSION` is written to each file; the viewer (`FORMAT_VERSION` in `model.ts`) warns when a file's differs, as users of the
  online demo open files written by other versions. Increment both when the format changes so that one would show the other incorrectly. Old files need not
  be supported beyond the warning.

## Dependencies
| Scope   | Artifact |
|---------|----------|
| compile | core |
| compile | jackson-databind |
