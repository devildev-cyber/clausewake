import type { Box, Comparison, ContractDocument, Effect, Finding, Kind, Place } from './types';

/** What to show in one of the two documents. */
export interface Mark {
  unit: number;
  /** Lines of the whole clause, drawn as a frame. */
  frame: Box[];
  /** The words that matter. */
  words: Box[];
  tone: Tone;
}

export type Tone = 'removed' | 'added' | 'attention' | 'effect';

export interface View {
  old: Mark | null;
  now: Mark | null;
}

function mark(document: ContractDocument, place: Place | null, tone: Tone): Mark | null {
  if (!place) return null;
  return {
    unit: place.unit,
    frame: document.units[place.unit]?.lines ?? [],
    words: place.highlights,
    tone,
  };
}

export function findingView(c: Comparison, f: Finding): View {
  if (f.kind === 'reference') {
    return { old: mark(c.old, f.old, 'attention'), now: mark(c.now, f.now, 'attention') };
  }
  // A clause that was removed or added is shown next to the one that may be its other form.
  const old = f.old ?? (f.kind === 'added' ? f.counterpart : null);
  const now = f.now ?? (f.kind === 'removed' ? f.counterpart : null);
  const moved = f.kind === 'moved';
  return {
    old: mark(c.old, old, moved ? 'attention' : 'removed'),
    now: mark(c.now, now, moved ? 'attention' : 'added'),
  };
}

export function effectView(c: Comparison, e: Effect): View {
  return { old: mark(c.old, e.old, 'effect'), now: mark(c.now, e.now, 'effect') };
}

/** Show one place in one document and leave the other as it is. */
export function placeView(c: Comparison, place: Place, inOld: boolean, before: View): View {
  const shown = mark(inOld ? c.old : c.now, place, 'attention');
  return inOld ? { old: shown, now: before.now } : { old: before.old, now: shown };
}

/** Where to scroll: the first word that matters, or the start of the clause. */
export function target(m: Mark | null): Box | null {
  return m ? (m.words[0] ?? m.frame[0] ?? null) : null;
}

/** One frame per page around all lines of a clause. */
export function frames(lines: Box[]): Box[] {
  const pages = new Map<number, Box>();
  for (const b of lines) {
    const known = pages.get(b.page);
    if (!known) {
      pages.set(b.page, { ...b });
      continue;
    }
    const right = Math.max(known.x + known.width, b.x + b.width);
    const bottom = Math.max(known.y + known.height, b.y + b.height);
    known.x = Math.min(known.x, b.x);
    known.y = Math.min(known.y, b.y);
    known.width = right - known.x;
    known.height = bottom - known.y;
  }
  return [...pages.values()];
}

export const KIND_NAMES: Record<Kind, string> = {
  reference: 'Reference',
  reworded: 'Reworded',
  added: 'New',
  removed: 'Removed',
  moved: 'Moved',
};

/** "4.2 → 5.1", or one number when it stayed the same. */
export function places(f: Finding): string {
  if (!f.old) return f.now?.label ?? '';
  if (!f.now || f.now.label === f.old.label) return f.old.label;
  return `${f.old.label} → ${f.now.label}`;
}

export function countEffects(f: Finding): number {
  return f.effects.reduce((n, g) => n + g.direct.length + g.indirect.length, 0);
}

export function plural(n: number, one: string, many = `${one}s`): string {
  return `${n} ${n === 1 ? one : many}`;
}
