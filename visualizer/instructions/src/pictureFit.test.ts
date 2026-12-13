import { expect, test } from '@jest/globals';

import { convexHull, fitPicture, intersects } from './pictureFit';

const square : Array<[number, number]> = [[0, 0], [10, 0], [10, 10], [0, 10]];

test('the hull leaves out the points within it and on its sides', () => {
  const hull = convexHull([...square, [5, 5], [5, 0], [3, 7]]);
  expect(hull).toHaveLength(4);
  expect(new Set(hull.map(p => p.join(',')))).toEqual(new Set(['0,0', '10,0', '10,10', '0,10']));
});

test('a polygon and a rectangle which only touch do not intersect', () => {
  expect(intersects(square, { left: 10, top: 0, right: 20, bottom: 10 })).toBe(false);
  expect(intersects(square, { left: 9, top: 9, right: 20, bottom: 20 })).toBe(true);
  // a diamond: its bounds cover the corner of the rectangle, the diamond does not
  const diamond : Array<[number, number]> = [[5, 0], [10, 5], [5, 10], [0, 5]];
  expect(intersects(diamond, { left: -5, top: -5, right: 2, bottom: 2 })).toBe(false);
  expect(intersects(diamond, { left: -5, top: -5, right: 3, bottom: 3 })).toBe(true);
});

test('without text the figure fills the picture, in its middle', () => {
  // a figure twice as wide as high, in a picture of 400 x 300 with a margin of 12
  const fit = fitPicture([[0, 0], [20, 0], [20, 10], [0, 10]], 400, 300, undefined)!;
  expect(fit.scale).toBeCloseTo((400 - 24) / 20, 5);
  expect([fit.x, fit.y]).toEqual([200, 150]);
  expect([fit.fromX, fit.fromY]).toEqual([10, 5]);
});

test('the figure goes beside the text, larger than below it', () => {
  // text over the left half of the top third of a picture of 600 x 300: a square figure fits beside it at
  // full height, where below the text it would be two thirds of that
  const fit = fitPicture(square, 600, 300, { left: 0, top: 0, right: 300, bottom: 100 })!;
  expect(fit.scale * 10).toBeCloseTo(300 - 24, 0);
  // to the right of the text
  expect(fit.x - fit.scale * 5).toBeGreaterThanOrEqual(300);
});

test('a figure with a corner cut off goes under the text where the corner was', () => {
  // text in the upper left corner of a square picture, and a diamond, which leaves that corner free
  const diamond : Array<[number, number]> = [[5, 0], [10, 5], [5, 10], [0, 5]];
  const text = { left: 0, top: 0, right: 60, bottom: 60 };
  const fit = fitPicture(diamond, 300, 300, text)!;
  expect(fit.scale * 10).toBeCloseTo(300 - 24, 0);
  // a square of that size would cover the text
  expect(fitPicture(square, 300, 300, text)!.scale * 10).toBeLessThan(260);
});

test('there is no fit for a figure without an area', () => {
  expect(fitPicture([[0, 0], [10, 0]], 300, 300, undefined)).toBeUndefined();
});
