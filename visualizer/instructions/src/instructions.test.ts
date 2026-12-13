import { expect, test } from '@jest/globals';

import { Detail, Difficulty, ReasonCode, getBlocks, getGrid, getInstructions, getPages, getProductCode } from './instructions';
import { Box, Container, Packaging, Point, StackPlacement, parsePackagings } from './model';

// written by DefaultPackagingResultVisualizerFactoryTest in visualizer/packaging
// the file which the Java tests write for the viewer
const sample = require('../../viewer/src/fixtures/containers.json');

interface BoxOptions {
  sidesDown? : Array<string>;
  /** Area resting on boxes; the whole bottom by default. */
  supportedArea? : number;
}

/** A box of the product with a key, by its size as placed and its position. */
function place(container : Container, key : number, size : Array<number>, at : Array<number>, options : BoxOptions = {}) : StackPlacement {
  const box = new Box("product " + key, "id" + key, 0, size[0], size[1], size[2], 1);
  box.boxItemKey = key;
  box.sidesDown = options.sidesDown ?? ["BOTTOM"];
  const placement = new StackPlacement(box, 0, at[0], at[1], at[2], []);
  placement.supportedArea = options.supportedArea ?? (at[2] === 0 ? 0 : size[0] * size[1]);
  container.add(placement);
  return placement;
}

function newContainer(dx : number, dy : number, dz : number) : Container {
  return new Container("container", "container", 0, dx, dy, dz, dx, dy, dz);
}

function packaging(...containers : Array<Container>) : Packaging {
  return { containers, minStep: 0, maxStep: 0, maxPointNumbers: [], valid: true, validationReasons: [], insertionOrder: true };
}

function codes(steps : Array<{ reasons : Array<{ code : ReasonCode }> }>) : Array<Array<ReasonCode>> {
  return steps.map(step => step.reasons.map(reason => reason.code));
}

test('codes the products A to Z, then AA', () => {
  expect([0, 1, 25, 26, 27, 51, 52, 701, 702].map(getProductCode)).toEqual(['A', 'B', 'Z', 'AA', 'AB', 'AZ', 'BA', 'ZZ', 'AAA']);
});

test('numbers the steps per container, and the boxes per product', () => {
  // two containers of 4 x 2 x 2: product 0 twice and product 1 in the first, product 0 again in the second
  const first = newContainer(4, 2, 2);
  place(first, 0, [2, 2, 2], [0, 0, 0]);
  place(first, 1, [1, 2, 2], [2, 0, 0]);
  place(first, 0, [1, 2, 2], [3, 0, 0]);
  const second = newContainer(4, 2, 2);
  place(second, 0, [2, 2, 2], [0, 0, 0]);

  const instructions = getInstructions(packaging(first, second));

  // the size of a product is the same however its boxes are turned: 2 x 2 x 2 and 1 x 2 x 2 are two products by their key
  expect(instructions.products.map(p => [p.code, p.id, p.name, p.count])).toEqual([['A', 'id0', 'product 0', 3], ['B', 'id1', 'product 1', 1]]);
  expect(instructions.products[1].size).toEqual([2, 2, 1]);
  expect(instructions.containers.map(c => c.steps.map(s => [s.number, s.product.code, s.productNumber, s.productNumberInContainer]))).toEqual([
    [[1, 'A', 1, 1], [2, 'B', 1, 1], [3, 'A', 2, 2]],
    [[1, 'A', 3, 1]],
  ]);
  expect(instructions.loadable).toBe(true);
});

test('takes the picture and the vendor of a product from the first of its boxes which has them', () => {
  const container = newContainer(3, 1, 1);
  const boxes = [0, 1, 2].map(x => place(container, 0, [1, 1, 1], [x, 0, 0]).stackable as Box);
  boxes[1].image = 'https://example.com/second.png';
  boxes[1].vendor = 'Acme';
  boxes[2].image = 'https://example.com/third.png';

  const product = getInstructions(packaging(container)).products[0];
  expect([product.image, product.vendor]).toEqual(['https://example.com/second.png', 'Acme']);
});

test('tells products apart without a box item key by id, name and size', () => {
  const container = newContainer(3, 1, 1);
  for(var i = 0; i < 3; i++) {
    const placement = place(container, 0, [1, 1, 1], [i, 0, 0]);
    const box = placement.stackable as Box;
    box.boxItemKey = undefined;
    box.id = i < 2 ? 'same' : 'other';
  }
  expect(getInstructions(packaging(container)).products.map(p => [p.code, p.count])).toEqual([['A', 2], ['B', 1]]);
});

test('is not loadable when the placements are not in insertion order', () => {
  const result = packaging(newContainer(1, 1, 1));
  result.insertionOrder = false;
  expect(getInstructions(result).loadable).toBe(false);
  // only containers were visualized: not known, so no warning
  result.insertionOrder = undefined;
  expect(getInstructions(result).loadable).toBe(true);
});

test('a row of boxes pushed into the corner, and on to the next, is easy', () => {
  //
  //  y
  //  2 +---+---+---+
  //    | A | A | A |
  //  0 +---+---+---+---+
  //    0   1   2   3   4  x
  //
  const container = newContainer(4, 2, 2);
  place(container, 0, [1, 2, 2], [0, 0, 0]);
  place(container, 0, [1, 2, 2], [1, 0, 0]);
  place(container, 0, [1, 2, 2], [2, 0, 0]);

  const steps = getInstructions(packaging(container)).containers[0].steps;
  expect(codes(steps)).toEqual([[], [], []]);
  expect(steps.map(s => s.difficulty)).toEqual([Difficulty.EASY, Difficulty.EASY, Difficulty.EASY]);
});

test('a box with no wall or box to push it against needs a picture, with the distance', () => {
  //
  //  y
  //  4 +-----------+
  //    |     +---+ |
  //    |     | 2 | |      the second box: free along x and y
  //  1 +---+ +---+ |
  //    | 1 |   +---+
  //    |   |   | 3 |      the third: against the wall at y = 0, free along x
  //  0 +---+---+---+
  //    0   1 2 3   4  5  x
  //
  const container = newContainer(5, 4, 1);
  place(container, 0, [1, 1, 1], [0, 0, 0]);
  place(container, 0, [1, 1, 1], [2, 2, 0]);
  place(container, 0, [1, 1, 1], [3, 0, 0]);

  const steps = getInstructions(packaging(container)).containers[0].steps;
  expect(codes(steps)).toEqual([[], [ReasonCode.MEASURE, ReasonCode.MEASURE], [ReasonCode.MEASURE]]);
  expect(steps[1].reasons.map(r => [r.axis, r.distance])).toEqual([['x', 2], ['y', 2]]);
  expect(steps[2].reasons.map(r => [r.axis, r.distance])).toEqual([['x', 3]]);
  expect(steps[2].reasons[0].text).toBe('not against a wall or box along x: 3 from the wall');
  expect(steps.map(s => s.difficulty)).toEqual([Difficulty.EASY, Difficulty.PICTURE, Difficulty.PICTURE]);
});

test('a box on another, with an edge even with an edge of it, is easy', () => {
  //
  //  z
  //  2 +---+   +---+
  //    | 2 |   | 3 |      the second box: even with the left edge of the first; the third: even with its right edge
  //  1 +---+---+---+-+ +---+
  //    |       1     | | 4 |   the fourth: on the first, even with no edge of it
  //  0 +-------------+ ...
  //    0   1   2   3   4   5   6   7  x
  //
  const container = newContainer(9, 3, 2);
  place(container, 0, [7, 3, 1], [1, 0, 0]);
  place(container, 1, [1, 1, 1], [1, 1, 1]);
  place(container, 1, [1, 1, 1], [7, 1, 1]);
  place(container, 1, [1, 1, 1], [4, 1, 1]);

  const steps = getInstructions(packaging(container)).containers[0].steps;
  // the first box is not against a wall along x; across y the others are even with no edge
  expect(steps.map(s => s.reasons.map(r => [r.code, r.axis]))).toEqual([
    [[ReasonCode.MEASURE, 'x']],
    [[ReasonCode.MEASURE, 'y']],
    [[ReasonCode.MEASURE, 'y']],
    [[ReasonCode.MEASURE, 'x'], [ReasonCode.MEASURE, 'y']],
  ]);
});

test('an obstacle is something to push a box against', () => {
  const container = newContainer(5, 1, 1);
  container.obstacles.push(new Point(1, 0, 0, 1, 1, 1));
  place(container, 0, [1, 1, 1], [2, 0, 0]);
  expect(codes(getInstructions(packaging(container)).containers[0].steps)).toEqual([[]]);
});

test('a box which touches another only at an edge is not against it', () => {
  //
  //  y
  //  2     +---+
  //        | 2 |          the second box touches the first at a corner only
  //  1 +---+---+
  //    | 1 |
  //  0 +---+
  //    0   1   2   3  x
  //
  const container = newContainer(3, 3, 1);
  place(container, 0, [1, 1, 1], [0, 0, 0]);
  place(container, 0, [1, 1, 1], [1, 1, 0]);
  expect(codes(getInstructions(packaging(container)).containers[0].steps)[1]).toEqual([ReasonCode.MEASURE, ReasonCode.MEASURE]);
});

test('tells which face is up when it changes, and for a first box which is not upright', () => {
  // A: upright, on its left face, on its left face again, upright again; B: first on its rear
  const container = newContainer(10, 3, 2);
  place(container, 0, [2, 1, 1], [0, 0, 0]);
  place(container, 0, [1, 1, 2], [2, 0, 0], { sidesDown: ['LEFT'] });
  place(container, 0, [1, 1, 2], [3, 0, 0], { sidesDown: ['LEFT'] });
  place(container, 0, [2, 1, 1], [4, 0, 0]);
  place(container, 1, [1, 3, 1], [6, 0, 0], { sidesDown: ['REAR'] });

  const steps = getInstructions(packaging(container)).containers[0].steps;
  expect(codes(steps)).toEqual([[], [ReasonCode.FACE_UP], [], [ReasonCode.FACE_UP], [ReasonCode.FACE_UP]]);
  expect(steps[1].reasons[0].text).toBe('right face up');
  expect(steps[3].reasons[0].text).toBe('top face up');
  expect(steps[4].reasons[0].text).toBe('front face up');
  expect(steps[1].difficulty).toBe(Difficulty.NOTE);
});

test('tells a quarter turn, which has the same face up, against the box before it', () => {
  //
  //  y
  //  2 +---+---+-------+
  //    | A | A |   A   |      the third A lies across the first two
  //  1 |   |   +-------+
  //    |   |   |
  //  0 +---+---+
  //    0   1   2       4  x
  //
  const container = newContainer(4, 2, 1);
  place(container, 0, [1, 2, 1], [0, 0, 0]);
  place(container, 0, [1, 2, 1], [1, 0, 0]);
  place(container, 0, [2, 1, 1], [2, 1, 0]);

  const steps = getInstructions(packaging(container)).containers[0].steps;
  expect(codes(steps)).toEqual([[], [], [ReasonCode.TURNED]]);
  expect(steps[2].reasons[0].text).toBe('a quarter turn from the A before it');
  expect(steps[2].difficulty).toBe(Difficulty.NOTE);
});

test('tells the face when fewer faces can be up than for the box before it, not a turn', () => {
  // a box of 1 x 2 x 2 which stands on its front or its right side, then one of the other footprint which stands on
  // its front only: after a quarter turn from a first box with its right face up, the right face would still be up
  const container = newContainer(4, 2, 2);
  place(container, 0, [1, 2, 2], [0, 0, 0], { sidesDown: ['REAR', 'LEFT'] });
  place(container, 0, [2, 1, 2], [1, 0, 0], { sidesDown: ['REAR'] });
  // more faces again: whichever face was up still does, so only the turn is told
  place(container, 0, [1, 2, 2], [3, 0, 0], { sidesDown: ['REAR', 'LEFT'] });

  const steps = getInstructions(packaging(container)).containers[0].steps;
  expect(codes(steps)).toEqual([[ReasonCode.FACE_UP], [ReasonCode.FACE_UP], [ReasonCode.TURNED]]);
  expect(steps[0].reasons[0].text).toBe('front or right face up');
  expect(steps[1].reasons[0].text).toBe('front face up');
});

test('tells that a box is turned for a file which does not tell the faces', () => {
  const container = newContainer(4, 2, 2);
  (place(container, 0, [1, 2, 1], [0, 0, 0]).stackable as Box).sidesDown = undefined;
  (place(container, 0, [1, 1, 2], [1, 0, 0]).stackable as Box).sidesDown = undefined;

  const steps = getInstructions(packaging(container)).containers[0].steps;
  expect(codes(steps)).toEqual([[], [ReasonCode.TURNED]]);
  expect(steps[1].reasons[0].text).toBe('turned another way than the A before it');
});

test('tells each container on its own', () => {
  // A on its left face in both containers, and B of about its size in both
  const containers = [newContainer(4, 1, 2), newContainer(4, 1, 2)];
  for(const container of containers) {
    place(container, 0, [1, 1, 2], [0, 0, 0], { sidesDown: ['LEFT'] });
    place(container, 0, [1, 1, 2], [1, 0, 0], { sidesDown: ['LEFT'] });
    place(container, 1, [2, 1, 1], [2, 0, 0]);
  }

  const instructions = getInstructions(packaging(...containers));
  for(const container of instructions.containers) {
    expect(codes(container.steps)).toEqual([[ReasonCode.FACE_UP, ReasonCode.LOOK_ALIKE], [], [ReasonCode.LOOK_ALIKE]]);
  }
});

test('a dense layer is easy', () => {
  // 3 x 3 boxes of one product fill the floor of the container, row by row: each fits in one place only
  const container = newContainer(3, 3, 1);
  for(var y = 0; y < 3; y++) {
    for(var x = 0; x < 3; x++) {
      place(container, 0, [1, 1, 1], [x, y, 0]);
    }
  }
  const steps = getInstructions(packaging(container)).containers[0].steps;
  expect(steps.every(step => step.difficulty === Difficulty.EASY)).toBe(true);
  expect(getBlocks(steps, Detail.NOTES_AND_PICTURES).map(b => b.steps.length)).toEqual([9]);
});

test('a box on a box of another product starts a new picture, a stack of one product does not', () => {
  //
  //  z
  //  3 +---+
  //    | A |
  //  2 +---+---+
  //    | A | B |      B rests on C, which a picture of all four would not show
  //  1 +---+---+
  //    | A | C |
  //  0 +---+---+
  //    0   1   2  x
  //
  const container = newContainer(2, 1, 3);
  place(container, 0, [1, 1, 1], [0, 0, 0]);
  place(container, 2, [1, 1, 1], [1, 0, 0]);
  place(container, 0, [1, 1, 1], [0, 0, 1]);
  place(container, 0, [1, 1, 1], [0, 0, 2]);
  place(container, 1, [1, 1, 1], [1, 0, 1]);
  const steps = getInstructions(packaging(container)).containers[0].steps;
  steps.forEach(step => { step.reasons = []; step.difficulty = Difficulty.EASY; });

  expect(getBlocks(steps, Detail.NOTES_AND_PICTURES).map(b => b.steps.map(s => s.number))).toEqual([[1, 2, 3, 4], [5]]);
});

test('says nothing of the face for a file which does not tell it', () => {
  const container = newContainer(2, 1, 1);
  (place(container, 0, [1, 1, 1], [0, 0, 0]).stackable as Box).sidesDown = undefined;
  expect(codes(getInstructions(packaging(container)).containers[0].steps)).toEqual([[]]);
});

test('warns of products of about the same size, at the first box of each', () => {
  // A 10 x 10 x 10 and B 10 x 10 x 9 look alike, C 10 x 10 x 5 does not
  const container = newContainer(50, 10, 10);
  place(container, 0, [10, 10, 10], [0, 0, 0]);
  place(container, 1, [10, 10, 9], [10, 0, 0]);
  place(container, 1, [10, 10, 9], [20, 0, 0]);
  place(container, 2, [10, 10, 5], [30, 0, 0]);

  const steps = getInstructions(packaging(container)).containers[0].steps;
  expect(codes(steps)).toEqual([[ReasonCode.LOOK_ALIKE], [ReasonCode.LOOK_ALIKE], [], []]);
  expect(steps[0].reasons[0].text).toBe('about the size of B (product 1): do not take one for the other');
});

test('notes a box which is partly supported, and shows one which goes under another', () => {
  //
  //  z
  //  2 +-------+
  //    |   B   |          B rests on the first A only: half of its bottom
  //  1 +---+---+---+
  //    | A |   | A |      then another A between them, 1 deep in a container 1 deep
  //  0 +---+---+---+
  //    0   1   2   3  x
  //
  const container = newContainer(3, 1, 2);
  place(container, 0, [1, 1, 1], [0, 0, 0]);
  place(container, 0, [1, 1, 1], [2, 0, 0]);
  place(container, 1, [2, 1, 1], [0, 0, 1], { supportedArea: 1 });
  place(container, 0, [1, 1, 1], [1, 0, 0]);

  const steps = getInstructions(packaging(container)).containers[0].steps;
  expect(codes(steps)[2]).toEqual([ReasonCode.PARTLY_SUPPORTED]);
  expect(steps[2].reasons[0].text).toBe('rests on 50 % of its bottom');
  // the third A: under B (that it fits exactly between the two is no difficulty)
  expect(codes(steps)[3]).toEqual([ReasonCode.UNDER]);
  expect(steps[3].difficulty).toBe(Difficulty.PICTURE);
});

test('shows the easy steps together, and the difficult ones on their own', () => {
  // three easy, one to measure, two easy
  const container = newContainer(10, 2, 3);
  place(container, 0, [1, 2, 1], [0, 0, 0]);
  place(container, 0, [1, 2, 1], [1, 0, 0]);
  place(container, 1, [1, 2, 2], [2, 0, 0], { sidesDown: ['LEFT'] });
  place(container, 2, [1, 2, 3], [5, 0, 0]);
  place(container, 2, [1, 2, 3], [6, 0, 0]);
  place(container, 2, [1, 2, 3], [7, 0, 0]);
  const steps = getInstructions(packaging(container)).containers[0].steps;

  const blocks = getBlocks(steps, Detail.NOTES_AND_PICTURES);
  expect(blocks.map(b => [b.single, b.steps.map(s => s.number)])).toEqual([[false, [1, 2, 3]], [true, [4]], [false, [5, 6]]]);
  expect(blocks[0].counts.map(c => [c.product.code, c.count])).toEqual([['A', 2], ['B', 1]]);
  expect(blocks[0].notes).toEqual(['Step 3, B: right face up']);
  expect(blocks[1].notes).toEqual(['Step 4, C: not against a wall or box along x: 5 from the wall']);

  // without the notes of the steps which are shown together; a step of its own keeps its own
  const pictures = getBlocks(steps, Detail.PICTURES_ONLY);
  expect(pictures.map(b => b.notes.length)).toEqual([0, 1, 0]);

  const every = getBlocks(steps, Detail.EVERY_STEP);
  expect(every.map(b => [b.single, b.steps.map(s => s.number)])).toEqual([[true, [1]], [true, [2]], [true, [3]], [true, [4]], [true, [5]], [true, [6]]]);
  expect(every[2].notes).toEqual(['Step 3, B: right face up']);
});

test('shows at most a number of steps and of products together', () => {
  const container = newContainer(10, 1, 1);
  for(var i = 0; i < 5; i++) {
    place(container, 0, [1, 1, 1], [i, 0, 0]);
  }
  for(var key = 5; key < 8; key++) {
    place(container, key, [1, 1, 1], [key, 0, 0]);
  }
  const steps = getInstructions(packaging(container)).containers[0].steps;
  // ignore that the products look alike
  steps.forEach(step => { step.reasons = []; step.difficulty = Difficulty.EASY; });

  expect(getBlocks(steps, Detail.NOTES_AND_PICTURES, { maxSteps: 3 }).map(b => b.steps.length)).toEqual([3, 3, 2]);
  // A, B, then C and D
  expect(getBlocks(steps, Detail.NOTES_AND_PICTURES, { maxProducts: 2 }).map(b => b.steps.map(s => s.product.code).join(''))).toEqual(['AAAAAB', 'CD']);
  expect(getBlocks(steps, Detail.NOTES_AND_PICTURES).map(b => b.steps.length)).toEqual([7, 1]);
});

test('pages hold a number of panels', () => {
  expect(getPages([1, 2, 3, 4, 5], 2)).toEqual([[1, 2], [3, 4], [5]]);
  expect(getPages([1, 2], 4)).toEqual([[1, 2]]);
  expect(getPages([], 4)).toEqual([]);
  expect(getPages([1, 2], 0)).toEqual([[1], [2]]);
});

test('lays the panels out for the shape of the page', () => {
  const landscape = 16 / 9;
  const portrait = 210 / 297;
  expect(getGrid(1, landscape)).toEqual({ columns: 1, rows: 1 });
  expect(getGrid(2, landscape)).toEqual({ columns: 2, rows: 1 });
  expect(getGrid(2, portrait)).toEqual({ columns: 1, rows: 2 });
  expect(getGrid(4, landscape)).toEqual({ columns: 2, rows: 2 });
  expect(getGrid(4, portrait)).toEqual({ columns: 2, rows: 2 });
  expect(getGrid(6, landscape)).toEqual({ columns: 3, rows: 2 });
  expect(getGrid(6, portrait)).toEqual({ columns: 2, rows: 3 });
  expect(getGrid(8, landscape)).toEqual({ columns: 4, rows: 2 });
});

test('reads the sample written by the Java visualizer', () => {
  const instructions = getInstructions(parsePackagings(sample)[0]);
  // a hand-made result, not in insertion order
  expect(instructions.loadable).toBe(false);
  expect(instructions.products.map(p => [p.code, p.id, p.size.join('x')])).toEqual([['A', 'A', '1x1x1'], ['B', 'B', '1x1x1'], ['C', 'C', '2x1x1']]);
  // A has a picture and a vendor, as a product of a web shop
  expect(instructions.products.map(p => [p.image, p.vendor])).toEqual([['https://example.com/base.png', 'Acme'], [undefined, undefined], [undefined, undefined]]);
  // A and B are the same size; C rests on both, as wide and deep as the container
  expect(codes(instructions.containers[0].steps)).toEqual([[ReasonCode.LOOK_ALIKE], [ReasonCode.LOOK_ALIKE], []]);
});
