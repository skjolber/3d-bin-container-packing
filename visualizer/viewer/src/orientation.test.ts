import { expect, test } from '@jest/globals';

import { describeFacesUp, getSideDown, getSideUp, getSidesUp, getUpAxis, isUpright } from './orientation';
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

test('describes the face which is up', () => {
  expect(describeFacesUp(['BOTTOM'])).toBe('top face up');
  expect(describeFacesUp(['TOP'])).toBe('bottom face up (upside down)');
  expect(describeFacesUp(['REAR'])).toBe('front face up');
  // on its left face: not "right side up", which also means upright
  expect(describeFacesUp(['LEFT'])).toBe('right face up');
  expect(describeFacesUp(['RIGHT'])).toBe('left face up');
  expect(isUpright(['BOTTOM'])).toBe(true);
  expect(isUpright(['LEFT'])).toBe(false);
  expect([getUpAxis(['BOTTOM']), getUpAxis(['FRONT']), getUpAxis(['RIGHT'])]).toEqual(['z', 'y', 'x']);
});

test('tells all the faces which may be up, when the result has several', () => {
  // upright or upside down
  expect(getSidesUp(['TOP', 'BOTTOM'])).toEqual(['TOP', 'BOTTOM']);
  expect(describeFacesUp(['TOP', 'BOTTOM'])).toBe('top or bottom face up');
  // a cube with three rotations
  expect(getSidesUp(['REAR', 'BOTTOM', 'LEFT'])).toEqual(['TOP', 'FRONT', 'RIGHT']);
  expect(describeFacesUp(['REAR', 'BOTTOM', 'LEFT'])).toBe('top, front or right face up');
  // the first is the one of getSideUp
  expect(getSidesUp(['RIGHT', 'REAR'])[0]).toBe(getSideUp(['RIGHT', 'REAR']));
});

test('tells nothing when the file does not', () => {
  // a file written before the sides were, a rotation without sides, and sides which the viewer does not know
  for (const sidesDown of [undefined, [], ['DIAGONAL']]) {
    expect(getSideDown(sidesDown)).toBeUndefined();
    expect(getSideUp(sidesDown)).toBeUndefined();
    expect(getSidesUp(sidesDown)).toEqual([]);
    expect(describeFacesUp(sidesDown)).toBeUndefined();
    expect(isUpright(sidesDown)).toBeUndefined();
    expect(getUpAxis(sidesDown)).toBeUndefined();
  }
});

test('reads the sides of the sample written by the Java visualizer', () => {
  const placements = parsePackagings(sample)[0].containers[0].stack.placements;
  // A and B are cubes, C is 2 x 1 x 1
  expect(placements.map(p => describeFacesUp((p.stackable as Box).sidesDown))).toEqual(['top face up', 'top face up', 'top face up']);
});
