# Packing instructions

A React and three.js application of its own (react-scripts, as the viewer), which shows a result written by `DefaultPackagingResultVisualizerFactory` as
instructions for the person who packs. It shares no build with `visualizer/viewer`.

- `src/instructions.ts`: packing instructions as data: the steps of a result per container, the products and their codes, how difficult each step is for a person and why (`getInstructions`), which steps get a picture of their own and which are shown together (`getBlocks`), and pages and panel grids; without three.js imports
- `src/InstructionsView.js`: the page: the product list, pages of pictures, one step alone (double click a box) and the page navigation. Address parameters: `scenario=id`, `panels=n`, `step=n`
- `src/instructionsScene.ts`: the three.js side: one canvas drawn once per picture, product pictures and vendor names on the boxes, the boxes around a step moved apart with arrows, picking; no unit tests
- `src/pictureFit.ts`: where a figure goes in a picture with text in a corner; without three.js imports
- `src/file.ts`: reading the file and checking its format version
- `src/model.ts` and `src/orientation.ts`: copies of the viewer's files (react-scripts does not compile sources from outside `src`). Change them in `visualizer/viewer/src` and copy them here; `src/shared.test.ts` fails when they differ
- The tests read `../viewer/src/fixtures/containers.json`, which the Java tests write

Three.js x is the box y, y is the box z (up) and z is the box x.

Checks, from this folder: `npx tsc --noEmit -p .`, `CI=true npm test -- --watchAll=false`, `CI=true npm run build` (fails on lint warnings).

Local data: `public/assets/containers.json` and `public/scenarios/` are ignored by git. The demo (`.github/workflows/pages.yml`) builds this with
`REACT_APP_SCENARIOS=../scenarios/` under `instructions/` of the viewer's build.
