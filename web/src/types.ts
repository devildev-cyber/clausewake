// The result of a comparison, as the server and `clausewake compare --json` write it.

export type Certainty = 'certain' | 'please_check';
export type Kind = 'reworded' | 'added' | 'removed' | 'moved' | 'reference';

export interface Box {
  page: number;
  x: number;
  y: number;
  width: number;
  height: number;
}

export interface Place {
  unit: number;
  label: string;
  highlights: Box[];
}

export interface Passage {
  unit: number;
  kind: 'opening' | 'heading' | 'clause' | 'section';
  label: string;
  text: string;
  lines: Box[];
}

export interface ContractDocument {
  pages: { width: number; height: number }[];
  units: Passage[];
  setAside: { page: number; text: string; reason: string; boxes: Box[] }[];
  notices: string[];
}

export interface PathStep {
  term: string;
  inOld: boolean;
  place: Place;
}

export interface Effect {
  certainty: Certainty;
  label: string;
  old: Place;
  now: Place;
  path: PathStep[];
}

export interface EffectGroup {
  term: string;
  change: 'changed' | 'added' | 'removed';
  direct: Effect[];
  indirect: Effect[];
  changedToo: string[];
}

export interface ReferenceChange {
  shown: string;
  before: Place | null;
  after: Place | null;
  movedTo: string | null;
  causes: string[];
}

export interface DiffPart {
  change: 'same' | 'removed' | 'added';
  text: string;
}

export interface Finding {
  rank: number;
  kind: Kind;
  certainty: Certainty;
  title: string;
  detail: string;
  reasons: string[];
  old: Place | null;
  now: Place | null;
  counterpart: Place | null;
  diff: DiffPart[];
  reference: ReferenceChange | null;
  effects: EffectGroup[];
}

export interface Comparison {
  format: number;
  version: string;
  oldFile: string;
  newFile: string;
  oldId: string;
  newId: string;
  old: ContractDocument;
  now: ContractDocument;
  summary: {
    unchanged: number;
    renumbered: number;
    referencesUpdated: number;
    certainFindings: number;
    findingsToCheck: number;
    certainEffects: number;
    effectsToCheck: number;
  };
  findings: Finding[];
  notices: string[];
}
