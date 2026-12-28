import { describe, expect, it } from 'vitest';
import type { Comparison, Finding } from './types';
import { countEffects, findingView, frames, places, placeView, plural, target } from './view';

const box = (page: number, x: number, y: number, width = 10, height = 10) => ({
  page,
  x,
  y,
  width,
  height,
});
const place = (unit: number, label: string) => ({ unit, label, highlights: [box(1, unit, 5)] });
const passage = (unit: number) => ({
  unit,
  kind: 'clause' as const,
  label: `1.${unit}`,
  text: '',
  lines: [box(1, 0, unit * 10)],
});
const document = { pages: [], units: [passage(0), passage(1)], setAside: [], notices: [] };
const comparison = { old: document, now: document } as unknown as Comparison;

function finding(change: Partial<Finding>): Finding {
  return {
    rank: 1,
    kind: 'reworded',
    certainty: 'certain',
    title: '',
    detail: '',
    reasons: [],
    old: place(0, '1.0'),
    now: place(1, '1.1'),
    counterpart: null,
    diff: [],
    reference: null,
    effects: [],
    ...change,
  };
}

describe('findingView', () => {
  it('marks removed words in the old file and added words in the new one', () => {
    const view = findingView(comparison, finding({}));
    expect(view.old?.tone).toBe('removed');
    expect(view.now?.tone).toBe('added');
    expect(view.old?.frame).toEqual([box(1, 0, 0)]);
  });

  it('leaves the other file empty when nothing belongs there', () => {
    expect(findingView(comparison, finding({ kind: 'removed', now: null })).now).toBeNull();
  });

  it('shows the possible other form of a removed clause', () => {
    const f = finding({ kind: 'removed', now: null, counterpart: place(1, '1.1') });
    expect(findingView(comparison, f).now?.unit).toBe(1);
  });
});

it('placeView changes only one side', () => {
  const before = findingView(comparison, finding({}));
  const after = placeView(comparison, place(1, '1.1'), true, before);
  expect(after.old?.unit).toBe(1);
  expect(after.now).toBe(before.now);
});

it('target prefers the words over the frame', () => {
  const mark = { unit: 0, frame: [box(1, 0, 0)], words: [box(2, 3, 4)], tone: 'added' as const };
  expect(target(mark)?.page).toBe(2);
  expect(target({ ...mark, words: [] })?.page).toBe(1);
  expect(target(null)).toBeNull();
});

it('frames joins the lines of each page', () => {
  expect(frames([box(1, 5, 0), box(1, 0, 12, 40), box(2, 0, 0)])).toEqual([
    box(1, 0, 0, 40, 22),
    box(2, 0, 0),
  ]);
});

it('names places and numbers', () => {
  expect(places(finding({}))).toBe('1.0 → 1.1');
  expect(places(finding({ now: place(0, '1.0') }))).toBe('1.0');
  expect(places(finding({ old: null }))).toBe('1.1');
  expect(plural(1, 'finding')).toBe('1 finding');
  expect(plural(0, 'finding')).toBe('0 findings');
  expect(countEffects(finding({}))).toBe(0);
});
