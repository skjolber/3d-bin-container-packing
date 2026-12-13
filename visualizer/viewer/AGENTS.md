# Visualizer Viewer

## Purpose
Interactive 3D front-end for visualising packing results. Renders packed containers and boxes in a Three.js scene, supports step-through navigation of results, and can display free placement points.

## Technology Stack
| Category | Technology |
|----------|-----------|
| Framework | React 18 |
| 3D Graphics | Three.js 0.180 |
| Language | TypeScript 4.9 + JavaScript |
| Build tooling | Create React App (react-scripts 5) |
| GUI controls | dat.GUI 0.7 |
| Performance HUD | Stats.js |

## Key Source Files
- `src/index.js`: React entry point
- `src/model.ts`: data model, `parsePackagings(json)` (all results) and `parsePackaging(json)` (one result), without three.js imports so that it can be unit tested
- `src/api.ts`: three.js rendering of containers, boxes and points, and colour schemes
- `src/ThreeScene.js`: scene, camera, controls, loading (polls `assets/containers.json`, or the demo's scenarios; opened and dropped files) and the info panels
- `src/demo.ts`: the online demo's scenarios (`scenarios/index.json`), and checks of a file before it is shown (format version), without three.js or React imports
- `src/ControlPanel.js`: panel at the bottom: the demo's scenario, opening a file, play, and buttons for the keyboard controls
- `src/ScenarioBubble.js`: bubble at the top which explains the demo's scenario (text and hints, from `scenarios/index.json`)
- `src/SupportingPlacementsView.js`: hover popup with the supporting boxes and loads
- `src/utils.ts`: load calculations
- `src/colorModes.ts`: colour modes (box item, group, support, load, extraction order, container priority), without three.js imports
- `src/orientation.ts`: which side of a box is up, as a person is told (the opposite of `sidesDown` of a box in the JSON: the labels of the surfaces of its rotation), without three.js imports
- `src/instructions.ts`: packing instructions as data: the steps of a result per container, the products and their codes, how difficult each step is for a person and why (`getInstructions`), which steps get a picture of their own and which are shown together (`getBlocks`), and pages and panel grids; without three.js imports
- `src/InstructionsView.js`: the packing instructions on screen, at `?view=instructions` (with `&scenario=id`, `&panels=n`, `&step=n`): the product list, pages of pictures, one step alone (double click a box) and the page navigation
- `src/instructionsScene.ts`: the three.js side of that view: one canvas drawn once per picture, product pictures and vendor names on the boxes, the boxes around a step moved apart with arrows, picking; no unit tests
- `src/pictureFit.ts`: where a figure goes in a picture with text in a corner; without three.js imports
- `src/ResultSummaryView.js`: result summary, validation and colour mode panel
- `src/setupProxy.js`: serves `public/assets/containers.json` without caching

## Input Data Format
The JSON written by `visualizer/packaging` (`DefaultPackagingResultVisualizerFactory`). `src/fixtures/containers.json` is a sample
written by the Java tests; `src/model.test.ts` parses it. The online demo's viewer and scenarios are built from the same commit, but
users open files written by other versions of the library: each file has a `formatVersion`, and the viewer warns when it differs from
its own (`FORMAT_VERSION` in `src/model.ts`). When the format changes so that one would show the other incorrectly, increment both it and
`PackagingResultsVisualizer.FORMAT_VERSION` (`visualizer/api`). Old files need not be supported beyond the warning.

## Keyboard Controls
| Key | Action |
|-----|--------|
| A / D | Previous / next packaging step |
| W / S | Previous / next point step |
| P | Toggle free placement points |
| C | Next colour mode: box item, group, support, load (see `src/colorModes.ts`) |
| R | Next result, when the file holds several (or click a row in the comparison table) |
| 1 / 2 | Rotate XY plane |
| Mouse wheel | Zoom |
| Left-drag | Rotate view |
| Right-drag | Pan view |

## Development
```bash
cd visualizer/viewer
npm install
npm start        # dev server at http://localhost:3000
```

## Production Build
```bash
npm test -- --watchAll=false   # unit tests (jest)
npm run build    # output in build/
REACT_APP_DEMO=true PUBLIC_URL=. npm run build   # the online demo, with the scenarios in public/scenarios (see DemoScenariosExport)
```

The GitHub Pages workflow (`.github/workflows/pages.yml`) builds the site on every branch (the artifact `github-pages`: the project page, rendered
by Jekyll, and the demo under `demo/`), and deploys it from master.
CI sets `CI=true`, which makes the build fail on lint warnings.

## Notes
- This directory is **not** a Maven module; it is built independently with npm.
- No Java code lives here — all Java integration is via the JSON files written by `visualizer/packaging`.
