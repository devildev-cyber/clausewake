import { Fragment, useState } from 'react';
import type { Comparison, Effect, EffectGroup, Finding, Place } from './types';
import { plural } from './view';

const SHOWN = 6;

interface Props {
  comparison: Comparison;
  finding: Finding;
  effect: Effect | null;
  onEffect: (effect: Effect | null) => void;
  onPlace: (place: Place, inOld: boolean) => void;
}

export function Details({ comparison: c, finding: f, effect, onEffect, onPlace }: Props) {
  const r = f.reference;
  return (
    <div className="details">
      <p>{f.detail}</p>
      {r && (
        <dl>
          <dt>Before, “{r.shown}” meant</dt>
          <dd>
            {r.before ? (
              <PlaceButton place={r.before} onClick={() => onPlace(r.before as Place, true)}>
                {c.old.units[r.before.unit]?.text}
              </PlaceButton>
            ) : (
              'no clause'
            )}
          </dd>
          <dt>Now it means</dt>
          <dd>
            {r.after ? (
              <PlaceButton place={r.after} onClick={() => onPlace(r.after as Place, false)}>
                {c.now.units[r.after.unit]?.text}
              </PlaceButton>
            ) : (
              'no clause'
            )}
          </dd>
          {r.causes.length > 0 && (
            <>
              <dt>Why</dt>
              {r.causes.map((cause) => (
                <dd key={cause}>{cause}</dd>
              ))}
            </>
          )}
        </dl>
      )}
      {!r && f.diff.length > 0 && (
        <p className="diff">
          {f.diff.map((part, i) => (
            <Fragment key={i}>
              {part.change === 'removed' ? (
                <del>{part.text}</del>
              ) : part.change === 'added' ? (
                <ins>{part.text}</ins>
              ) : (
                part.text
              )}{' '}
            </Fragment>
          ))}
        </p>
      )}
      {f.counterpart && (
        <p>
          <button
            className="link"
            onClick={() => onPlace(f.counterpart as Place, f.kind === 'added')}
          >
            Show {f.kind === 'added' ? 'the old' : 'the new'} {f.counterpart.label}
          </button>
        </p>
      )}
      {f.reasons.length > 0 && <p className="quiet">{f.reasons.join(' ')}</p>}
      {f.effects.map((g) => (
        <Group
          key={g.term}
          comparison={c}
          group={g}
          effect={effect}
          onEffect={onEffect}
          onPlace={onPlace}
        />
      ))}
      {effect && (
        <button className="link" onClick={() => onEffect(null)}>
          Back to the change itself
        </button>
      )}
    </div>
  );
}

function PlaceButton({
  place,
  onClick,
  children,
}: {
  place: Place;
  onClick: () => void;
  children: React.ReactNode;
}) {
  return (
    <button className="place" onClick={onClick}>
      <b>{place.label}</b> {children}
    </button>
  );
}

interface GroupProps {
  comparison: Comparison;
  group: EffectGroup;
  effect: Effect | null;
  onEffect: (effect: Effect) => void;
  onPlace: (place: Place, inOld: boolean) => void;
}

function Group({ comparison: c, group: g, effect, onEffect, onPlace }: GroupProps) {
  const [all, setAll] = useState(false);
  const effects = [...g.direct, ...g.indirect];
  const shown = all ? effects : effects.slice(0, SHOWN);
  return (
    <section className="effects" aria-label={`Effects through ${g.term}`}>
      <h3>
        {effects.length > 0
          ? `Affects ${plural(effects.length, 'other clause')} through “${g.term}”`
          : `No unchanged clause uses “${g.term}”`}
      </h3>
      <ul>
        {shown.map((e) => {
          const open = e === effect;
          return (
            <li key={e.label} className={open ? 'open' : ''}>
              <button className="place" aria-pressed={open} onClick={() => onEffect(e)}>
                <b>{e.label}</b> {c.now.units[e.now.unit]?.text}
                {e.path.length > 1 && (
                  <em className="through">
                    through{' '}
                    {e.path
                      .slice(1)
                      .map((s) => `“${s.term}”`)
                      .join(', then ')}
                  </em>
                )}
                {e.certainty === 'please_check' && <span className="check">Please check</span>}
              </button>
              {open && (
                <ol className="path" aria-label="Path">
                  {e.path.map((s, i) => (
                    <li key={s.term}>
                      <button className="link" onClick={() => onPlace(s.place, s.inOld)}>
                        “{s.term}”
                      </button>{' '}
                      {i === 0
                        ? `is defined in ${s.place.label}${s.inOld ? ' of the old version' : ''}, and that ${g.change === 'changed' ? 'changed' : `was ${g.change}`}`
                        : `is defined in ${s.place.label} and uses “${e.path[i - 1]?.term}”`}
                    </li>
                  ))}
                  <li>
                    {e.label} uses “{e.path.at(-1)?.term}”
                  </li>
                </ol>
              )}
            </li>
          );
        })}
      </ul>
      {effects.length > shown.length && (
        <button className="link" onClick={() => setAll(true)}>
          Show {effects.length - shown.length} more
        </button>
      )}
      {g.changedToo.length > 0 && (
        <p className="quiet">
          Also used in clauses that were changed themselves: {g.changedToo.join(', ')}
        </p>
      )}
    </section>
  );
}
