# viewer
Three.js rendering of container with boxes. Run

> npm install

then

> npm start

The viewer follows `public/assets/containers.json`, written by the Java tests (see [docs/visualizer.md](../../docs/visualizer.md)).
`Open file…` (or dropping a file on the page) shows another file instead.

The online demo is this viewer built with `REACT_APP_DEMO=true`: it shows the scenarios in `public/scenarios`, written by
`DemoScenariosExport` in `visualizer/packaging`, instead of following `containers.json`, each explained in a bubble:

> REACT_APP_DEMO=true PUBLIC_URL=. npm run build

# Controls

The buttons at the bottom of the page do what the keys do.

 * A and D : packaging steps
 * mouse wheel: zoom in and out
 * left mouse click + drag: rotate view
 * right mouse click + drag: move view
 * p: show / hide points (free spaces)
 * c: colour mode: box item, group, support, load (relative to the max load weight), extraction order, container priority
 * space: fit the camera to the containers
 * r: next result, when comparing several results (or click a row in the comparison table)
 * W and S : point step
 * 1 and 2 : rotate in xy plane
