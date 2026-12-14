# Visualizer

There is a simple output [visualizer](../visualizer) included in this project, based of [three.js](https://threejs.org/).

This visualizer is intended as a tool for developing better algorithms. An application of its own shows a result as [packing instructions](#packing-instructions) for a person; it is experimental.

## Online demo

The [online demo](https://skjolber.github.io/3d-bin-container-packing/demo/) runs the viewer in the browser, without installing anything. It shows the
scenarios of the showcase (see [Hot reload and examples](#hot-reload-and-examples)): pick one at the bottom of the page, and
link to it with `?scenario=`, for example [deliveries](https://skjolber.github.io/3d-bin-container-packing/demo/?scenario=deliveries). A bubble at the top explains each
example and what to try (`info` shows it again after closing it), and each starts in the colour mode which shows its feature. `play`
loads the boxes one by one; the other buttons at the bottom do what the keys do (`keys` lists them).

`Open file…` (or dropping a file on the page) shows a `containers.json` of your own, written by
`DefaultPackagingResultVisualizerFactory` as below. The file stays in the browser. The viewer warns when the file was
written by a version of the library with another format (`formatVersion` in the file); the viewer of the same version
shows it as intended.

The demo is built from the master branch by the `GitHub Pages` workflow (`.github/workflows/pages.yml`).

![Four results of one order, compared](images/visualizer-compare-results.gif)

*The same order packed by four packagers, one result after the other (`r`): plain and LAFF use the large container (43.5 % of its volume),
fast brute force and the composite packager fit the order in the medium one (87.1 %). The table lists the containers, boxes, volume, time and
cost of each result; the panel below it summarizes the selected result, and the camera fits its containers.
[Try it](https://skjolber.github.io/3d-bin-container-packing/demo/?scenario=comparing-packagers).*

## Setup
```
cd visualizer/viewer
npm install
```

## Run
```
npm start
```

The viewer shows `visualizer/viewer/public/assets/containers.json`, and reloads it when it changes (until you open another file). Write it with
`DefaultPackagingResultVisualizerFactory` (module `visualizer/packaging`), for one result or several results of the same order:

```java
Map<String, PackagerResult> results = new LinkedHashMap<>();
results.put("plain", plainResult);
results.put("composite", compositeResult);
new DefaultPackagingResultVisualizerFactory(true) // true: calculate the free points after each placement
    .visualize(results, validator.newResultBuilder().withContainerItems(containers).withBoxItems(boxItems), file);
```

## What the viewer shows

 * a summary of the result: whether it was packed, the time and cost, and the volume and weight used per container
 * a comparison table when there are several results (`r` or click a row to switch)
 * each box's description (`withDescription` in the box builder) as a label on its top face, sized to fit it and turned to read from left to right
 * which face of each box to place up (click it): top, bottom (upside down), front, rear, left or right, relative to its size as given, and all of them when the rotation has several (the opposites of the sides which the rotation has facing down; a quarter turn about the vertical shows in the size as placed only)
 * whether the result is valid: the factory validates the boxes' load limits (and the whole result, given the input), logs the reasons, and the viewer outlines the boxes of invalid placements in red
 * colour modes (`c`): box item, group, support, load relative to the max load weight, extraction order, and container priority
 * the container's opening (orange), and boxes which are not in a possible insertion order
 * each container's centre of gravity, and for each box its supported area and load
 * the packing steps (`a` / `d`) and the free points after each placement (`p`, `w` / `s`)

### Packing steps

![The boxes of one result appearing in the order they were placed](images/visualizer-packing-steps.gif)

*Stepping through the placements with `a`: the boxes appear in the order the packager placed them (here the plain packager, 16 boxes). `d`
steps back, and `p` shows the free points after each placement. [Try it](https://skjolber.github.io/3d-bin-container-packing/demo/?scenario=comparing-packagers).*

### Colour modes

![One result in the colour modes box item, group and support](images/visualizer-colour-modes.gif)

*`c` switches the colour mode, which the panel names and explains: a colour per box item, a colour per group (grey without a group), and
support (green: fully supported, red: unsupported). The other modes colour by the load relative to the box's max load weight, by the
extraction order, and by the container priority. Try [groups](https://skjolber.github.io/3d-bin-container-packing/demo/?scenario=groups) and
[support](https://skjolber.github.io/3d-bin-container-packing/demo/?scenario=support).*

### Validation

![An invalid result: the reasons in the summary and the invalid boxes outlined in red](images/visualizer-validation.png)

*A column of four boxes where two exceed their max load weight: the summary says `Invalid (2 reasons)` and lists them
(`ExcessiveLoadWeightReason`: load weight 15.0 exceeds max 6 for the placement), and the viewer outlines the boxes of the invalid
placements in red. Hover a box for its load and the boxes which support it. [Try it](https://skjolber.github.io/3d-bin-container-packing/demo/?scenario=validation).*

### Insertion order

![Two results through a door: the search order is not in a possible insertion order](images/visualizer-insertion-order.png)

*A container with a door at the end (orange). Of the two results (`r`), the search order is invalid as an insertion order: one box rests on a
box which would be inserted after it (`InsertedBeforeSupporterReason`), and another is blocked by a box inserted before it
(`BlockedInsertionReason`). The other result is in an insertion order: the boxes can be loaded in the order they are listed in.
The demo's [loading order](https://skjolber.github.io/3d-bin-container-packing/demo/?scenario=loading-order) example plays the loading of a van.*

### Extraction order

![A van loaded for three delivery stops, coloured by extraction order](images/visualizer-extraction-order.png)

*A van with a door at the end (orange), loaded for three stops. `c` colours the boxes by their extraction order. Packed without stops
(the other result, `r`), the same boxes are invalid, as boxes of the first stop are blocked. [Try it](https://skjolber.github.io/3d-bin-container-packing/demo/?scenario=deliveries).*

## Packing instructions

Experimental: `visualizer/instructions` is an application of its own, beside the viewer, which shows a result as instructions for the person who packs.
It reads the same files as the viewer. Run it as the viewer:

```sh
cd visualizer/instructions
npm install
npm start
```

It shows `public/assets/containers.json` of its own folder (copy the file which the tests write for the viewer there), a file opened with "Open file…", or
with `?scenario=id` an example of the demo. In the [online demo](https://skjolber.github.io/3d-bin-container-packing/demo/instructions/?scenario=web-shop-order)
it is under `instructions/`; the example `web-shop-order` has products with names, vendors and pictures.

 * **Products**: the boxes of the same box item are one product, with a letter code and a colour, listed to the left with name, size and count. A click on a
   product goes to the page where it is placed.
 * **Only the difficult steps get text**: each step is rated easy, a note or a picture of its own. Notes tell which face is up, a quarter turn from the box
   before it, a product about the size of another, a box which rests on part of its bottom; a box which is not against a wall or another box, or which goes
   under another, gets a picture of its own. Easy steps of a few products are shown together in one picture. "show" selects every step, notes and pictures, or
   pictures only.
 * **Pages**: 1, 2, 4, 6, 8 or 12 pictures per page (`panels=n` in the address); the boxes placed before a picture are pale. The bar below the pictures, or `a`/`d`, the
   arrows, page up/down and space, change the page. Drag to rotate all the pictures, the wheel enlarges them.
 * **One step alone**: a double click on a box (or `step=n` in the address) shows its step over the whole page, with the boxes around it moved apart and arrows to where
   they are. `Esc` or a double click on the box returns to the pages.
 * **Pictures and vendors**: a box with the properties `image` (the address of a picture, `http(s)://` or `data:image/`) and `vendor`
   (`DefaultPackagingResultVisualizerFactory.IMAGE_PROPERTY` and `VENDOR_PROPERTY`) is written with them to the file; the view shows the picture and the name
   of the vendor on the box and in the product list. The picture is read from its address when shown, so the server must allow that from another site for the
   picture on the box.

```java
Box.newBuilder()
	.withId("kettle")
	.withSize(7, 7, 4)
	.withProperty(DefaultPackagingResultVisualizerFactory.IMAGE_PROPERTY, "https://example.com/kettle.png")
	.withProperty(DefaultPackagingResultVisualizerFactory.VENDOR_PROPERTY, "Acme Kitchen")
	.build();
```

Not there yet: output for paper, and a link from the viewer.

## Hot reload and examples

To "hot reload" the visualizer during development, make your unit tests write that file. The `*VisualizationTest`
classes in `visualizer/packaging` are examples (load limits, insertion order, deliveries, groups and support, container
costs, virtual boxes, and comparing packagers); they are run by hand, for example from the IDE or with
`./mvnw -B -ntp -Pdev -pl visualizer/packaging -am -Dtest=PackagerComparisonVisualizationTest -Dsurefire.failIfNoSpecifiedTests=false test`.

For a tour of the features, run `ShowcaseVisualizationTest` while the viewer is open: it writes one scenario after
another, with a delay between them (`-Dshowcase.delay=20` seconds, `-Dshowcase.rounds=3`), and prints what to look
at. The viewer fits the camera when the containers change size. The scenarios, and what to look at, are in
`ShowcaseScenarios`; the online demo shows the same ones.

To build the online demo locally, write the scenarios with `DemoScenariosExport`, then build the viewer as the demo:

```
./mvnw -B -ntp -Pdev -pl visualizer/packaging -am -Dtest=DemoScenariosExport -Dsurefire.failIfNoSpecifiedTests=false test
cd visualizer/viewer
REACT_APP_DEMO=true PUBLIC_URL=. npm run build
```

The scenarios are in `visualizer/viewer/public/scenarios`, and the demo in `visualizer/viewer/build` (serve it with any web
server; `REACT_APP_DEMO=true npm start` also shows the demo).

The images above are from the showcase scenarios (comparing packagers, groups and support, an overloaded column, insertion order and
deliveries), captured from the running viewer with a headless browser; nothing in them is edited.
