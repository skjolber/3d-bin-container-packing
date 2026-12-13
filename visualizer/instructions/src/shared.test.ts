import { expect, test } from '@jest/globals';
import { readFileSync } from 'fs';
import { join } from 'path';

// model.ts and orientation.ts are copies of the viewer's (an app made with react-scripts does not compile sources from
// outside its own src): change them there, and copy them here
test.each(['model.ts', 'orientation.ts'])('%s is the same as in the viewer', name => {
  const here = readFileSync(join(__dirname, name), 'utf8');
  const there = readFileSync(join(__dirname, '..', '..', 'viewer', 'src', name), 'utf8');
  expect(here).toBe(there);
});
