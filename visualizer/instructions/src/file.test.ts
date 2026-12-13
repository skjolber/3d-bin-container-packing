import { expect, test } from '@jest/globals';

import { getFileError, getFormatWarning } from './file';
import { FORMAT_VERSION } from './model';

test('a file without results is refused', () => {
  expect(getFileError({ results: [] })).toBeUndefined();
  expect(getFileError({})).toContain('no results');
  expect(getFileError(null)).toContain('no results');
});

test('another format version gets a warning', () => {
  expect(getFormatWarning({ formatVersion: FORMAT_VERSION })).toBeUndefined();
  expect(getFormatWarning({ formatVersion: FORMAT_VERSION - 1 })).toContain('older');
  expect(getFormatWarning({})).toContain('older');
  expect(getFormatWarning({ formatVersion: FORMAT_VERSION + 1 })).toContain('newer');
});
