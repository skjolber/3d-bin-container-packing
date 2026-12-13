import { expect, test } from '@jest/globals';

import { describeSideUp, getSideDown, getSideUp, getUpAxis, isUpright } from './orientation';
import { Box, parsePackagings } from './model';

// written by DefaultPackagingResultVisualizerFactoryTest in visualizer/packaging
const sample = require('./fixtures/containers.json');

test('prefers the bottom, then the order of the sides', () => {
  expect(getSideDown(['REAR', 'BOTTOM', 'LEFT'])).toBe('BOTTOM');
  expect(getSideDown(['RIGHT', 'REAR'])).toBe('REAR');
  expect(getSideDown(['TOP'])).toBe('TOP');
});

test('tells the side which is up, the opposite of the side which is down', () => {
  expect(getSideUp(['BOTTOM'])).toBe('TOP');
  expect(getSideUp(['TOP'])).toBe('BOTTOM');
  expect(getSideUp(['REAR'])).toBe('FRONT');
  expect(getSideUp(['FRONT'])).toBe('REAR');
  expect(getSideUp(['LEFT'])).toBe('RIGHT');
  expect(getSideUp(['RIGHT'])).toBe('LEFT');
  // upright when it can be
  expect(getSideUp(['REAR', 'BOTTOM', 'LEFT'])).toBe('TOP');
});

test('describes how the box is placed by the side which is up', () => {
  expect(describeSideUp(['BOTTOM'])).toBe('top up');
  expect(describeSideUp(['TOP', 'BOTTOM'])).toBe('top up');
  expect(describeSideUp(['TOP'])).toBe('bottom up (upside down)');
  expect(describeSideUp(['REAR'])).toBe('front up');
  expect(describeSideUp(['LEFT'])).toBe('right side up');
  expect(isUpright(['BOTTOM'])).toBe(true);
  expect(isUpright(['LEFT'])).toBe(false);
  expect([getUpAxis(['BOTTOM']), getUpAxis(['FRONT']), getUpAxis(['RIGHT'])]).toEqual(['z', 'y', 'x']);
});

test('tells nothing when the file does not', () => {
  // a file written before the sides were, a rotation without sides, and sides which the viewer does not know
  for (const sidesDown of [undefined, [], ['DIAGONAL']]) {
    expect(getSideDown(sidesDown)).toBeUndefined();
    expect(getSideUp(sidesDown)).toBeUndefined();
    expect(describeSideUp(sidesDown)).toBeUndefined();
    expect(isUpright(sidesDown)).toBeUndefined();
    expect(getUpAxis(sidesDown)).toBeUndefined();
  }
});

test('reads the sides of the sample written by the Java visualizer', () => {
  const placements = parsePackagings(sample)[0].containers[0].stack.placements;
  // A and B are cubes, C is 2 x 1 x 1
  expect(placements.map(p => describeSideUp((p.stackable as Box).sidesDown))).toEqual(['top up', 'top up', 'top up']);
});
