import { expect, test } from '@jest/globals';

import { findScenario, getFileError, getFormatWarning, parseScenarios } from './demo';
import { FORMAT_VERSION } from './model';

// written by DefaultPackagingResultVisualizerFactoryTest in visualizer/packaging
const sample = require('./fixtures/containers.json');

const index = {
  formatVersion: 1,
  scenarios: [
    { id: 'comparing-packagers', title: 'Comparing packagers', text: 'Four packagers.', hints: ['Press R.'], file: 'comparing-packagers.json' },
    { id: 'deliveries', title: 'Deliveries', text: 'Three stops.', hints: ['Press play.', 'Press R.'], colorMode: 'extraction', file: 'deliveries.json' },
  ],
};

test('parses the scenarios', () => {
  const scenarios = parseScenarios(index);
  expect(scenarios.map(s => s.id)).toEqual(['comparing-packagers', 'deliveries']);
  expect(scenarios[1]).toEqual({ id: 'deliveries', title: 'Deliveries', text: 'Three stops.', hints: ['Press play.', 'Press R.'], colorMode: 'extraction', file: 'deliveries.json' });
  expect(scenarios[0].colorMode).toBeUndefined();
  expect(parseScenarios({})).toEqual([]);
});

test('finds a scenario by id, or the first', () => {
  const scenarios = parseScenarios(index);
  expect(findScenario(scenarios, 'deliveries')).toBe(1);
  expect(findScenario(scenarios, 'unknown')).toBe(0);
  expect(findScenario(scenarios, null)).toBe(0);
});

test('the Java sample has the format version of the viewer', () => {
  expect(sample.formatVersion).toBe(FORMAT_VERSION);
  expect(getFormatWarning(sample)).toBeUndefined();
  expect(getFileError(sample)).toBeUndefined();
});

test('warns about files of other format versions', () => {
  expect(getFormatWarning({ results: [] })).toContain('older version');
  expect(getFormatWarning({ formatVersion: FORMAT_VERSION - 1, results: [] })).toContain('older version');
  expect(getFormatWarning({ formatVersion: FORMAT_VERSION + 1, results: [] })).toContain('newer version');
});

test('rejects files without results', () => {
  expect(getFileError({ scenarios: [] })).toContain('no results');
  expect(getFileError([])).toContain('no results');
  expect(getFileError(null)).toContain('no results');
});
