import { expect, test } from '@jest/globals';

import { getFileError, getFormatWarning, getOutcomeWarning } from './file';
import { FORMAT_VERSION } from './model';

test('a file without results is refused', () => {
  expect(getFileError({ results: [] })).toBeUndefined();
  expect(getFileError({})).toContain('no results');
  expect(getFileError(null)).toContain('no results');
});

test('a packing which timed out or failed is told', () => {
  expect(getOutcomeWarning({ success: true, timeout: false })).toBeUndefined();
  expect(getOutcomeWarning({})).toBeUndefined();
  expect(getOutcomeWarning({ success: false, timeout: true })).toContain('ran out of time');
  expect(getOutcomeWarning({ success: false })).toContain('did not succeed');
});

test('another format version gets a warning', () => {
  expect(getFormatWarning({ formatVersion: FORMAT_VERSION })).toBeUndefined();
  expect(getFormatWarning({ formatVersion: FORMAT_VERSION - 1 })).toContain('older');
  expect(getFormatWarning({})).toContain('older');
  expect(getFormatWarning({ formatVersion: FORMAT_VERSION + 1 })).toContain('newer');
});
