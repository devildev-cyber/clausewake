import { useCallback, useLayoutEffect, useMemo, useState } from 'react';
import { Details } from './Details';
import { Pages } from './Pages';
import type { Certainty, Comparison, Effect, Kind, Place } from './types';
import {
  countEffects,
  effectView,
  findingView,
  KIND_NAMES,
  placeView,
  places,
  plural,
  type View,
} from './view';

interface Props {
  comparison: Comparison;
  onRestart: () => void;
}

const KINDS: Kind[] = ['reference', 'reworded', 'added', 'removed', 'moved'];

export function Workspace({ comparison: c, onRestart }: Props) {
  const [kind, setKind] = useState<Kind | null>(null);
  const [certainty, setCertainty] = useState<Certainty | null>(null);
  const [selected, setSelected] = useState(0);
  const [view, setView] = useState<View>(() =>
    c.findings[0] ? findingView(c, c.findings[0]) : { old: null, now: null },
  );
  const [effect, setEffect] = useState<Effect | null>(null);

  const shown = useMemo(
    () =>
      c.findings.filter(
        (f) => (!kind || f.kind === kind) && (!certainty || f.certainty === certainty),
      ),
    [c, kind, certainty],
  );
  const finding = c.findings[selected];

  const select = useCallback(
    (index: number) => {
      const f = c.findings[index];
      if (!f) return;
      setSelected(index);
      setEffect(null);
      setView(findingView(c, f));
    },
    [c],
  );

  // Before the browser paints, so that a key works as soon as the list can be seen.
  useLayoutEffect(() => {
    function onKey(e: KeyboardEvent) {
      if (e.ctrlKey || e.metaKey || e.altKey) return;
      const step = e.key === 'j' ? 1 : e.key === 'k' ? -1 : 0;
      if (!step || !shown.length) return;
      const at = shown.findIndex((f) => f.rank - 1 === selected);
      const next = shown[Math.min(shown.length - 1, Math.max(0, at + step))];
      if (!next) return;
      select(next.rank - 1);
      document.getElementById(`finding-${next.rank}`)?.scrollIntoView({ block: 'nearest' });
    }
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [shown, selected, select]);

  const s = c.summary;
  const notices = [
    ...c.notices,
    ...c.old.notices.map((n) => `Old version: ${n}`),
    ...c.now.notices.map((n) => `New version: ${n}`),
  ];

  return (
    <div className="workspace">
      <header>
        <strong className="brand">Clausewake</strong>
        <span className="counts">
          {plural(c.findings.length, 'finding')}
          {s.findingsToCheck > 0 && `, ${s.findingsToCheck} to check`}
          {' · '}
          {plural(s.certainEffects + s.effectsToCheck, 'affected clause')}
        </span>
        <button onClick={onRestart}>Compare other files</button>
      </header>

      <aside aria-label="Findings">
        {notices.length > 0 && (
          <div className="notices" role="note">
            {notices.map((n) => (
              <p key={n}>{n}</p>
            ))}
          </div>
        )}
        <div className="filters" role="group" aria-label="Filter">
          {KINDS.map((k) => {
            const n = c.findings.filter((f) => f.kind === k).length;
            return (
              n > 0 && (
                <button
                  key={k}
                  aria-pressed={kind === k}
                  onClick={() => setKind(kind === k ? null : k)}
                >
                  {KIND_NAMES[k]} {n}
                </button>
              )
            );
          })}
          {s.findingsToCheck > 0 && (
            <button
              aria-pressed={certainty === 'please_check'}
              onClick={() => setCertainty(certainty ? null : 'please_check')}
            >
              Please check {s.findingsToCheck}
            </button>
          )}
        </div>
        {c.findings.length === 0 && (
          <p className="nothing">
            The two files say the same. Line breaks, fonts and page numbers are not counted as
            changes.
          </p>
        )}
        {c.findings.length > 0 && shown.length === 0 && (
          <p className="nothing">No finding matches this filter.</p>
        )}
        <ol className="findings">
          {shown.map((f) => {
            const open = f.rank - 1 === selected;
            const effects = countEffects(f);
            return (
              <li key={f.rank} id={`finding-${f.rank}`} className={open ? 'open' : ''}>
                <button className="finding" aria-expanded={open} onClick={() => select(f.rank - 1)}>
                  <span className={`kind ${f.kind}`}>{KIND_NAMES[f.kind]}</span>
                  <span className="where">{places(f)}</span>
                  {f.certainty === 'please_check' && <span className="check">Please check</span>}
                  <span className="title">{f.title}</span>
                  {effects > 0 && !open && (
                    <span className="quiet">Affects {plural(effects, 'other clause')}</span>
                  )}
                </button>
                {open && finding && (
                  <Details
                    comparison={c}
                    finding={finding}
                    effect={effect}
                    onEffect={(e) => {
                      setEffect(e);
                      setView(e ? effectView(c, e) : findingView(c, finding));
                    }}
                    onPlace={(place: Place, inOld: boolean) =>
                      setView((before) => placeView(c, place, inOld, before))
                    }
                  />
                )}
              </li>
            );
          })}
        </ol>
        <footer className="quiet">
          <p>
            {plural(s.unchanged, 'clause or heading is', 'clauses and headings are')} unchanged.{' '}
            {s.renumbered} of them have a new number.{' '}
            {plural(s.referencesUpdated, 'reference was', 'references were')} updated correctly.
          </p>
          <SetAside name="old" document={c.old} />
          <SetAside name="new" document={c.now} />
          <p>Press J and K to go through the findings.</p>
        </footer>
      </aside>

      <Pages title="Old" file={c.oldFile} id={c.oldId} document={c.old} mark={view.old} />
      <Pages title="New" file={c.newFile} id={c.newId} document={c.now} mark={view.now} />
    </div>
  );
}

function SetAside({ name, document }: { name: string; document: Comparison['old'] }) {
  if (!document.setAside.length) return null;
  return (
    <details>
      <summary>
        {plural(document.setAside.length, 'piece')} of text in the {name} version not compared
      </summary>
      <ul>
        {document.setAside.map((a, i) => (
          <li key={i}>
            Page {a.page}, {a.reason}: “{a.text}”
          </li>
        ))}
      </ul>
    </details>
  );
}
