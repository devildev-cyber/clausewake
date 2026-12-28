import { useEffect, useState } from 'react';
import { latest } from './api';
import { Start } from './Start';
import type { Comparison } from './types';
import { Workspace } from './Workspace';

type State =
  | { step: 'loading' }
  | { step: 'failed'; message: string }
  | { step: 'start'; previous: Comparison | null }
  | { step: 'result'; comparison: Comparison };

export function App() {
  const [state, setState] = useState<State>({ step: 'loading' });

  useEffect(() => {
    latest().then(
      (c) => setState(c ? { step: 'result', comparison: c } : { step: 'start', previous: null }),
      (e: unknown) =>
        setState({ step: 'failed', message: String(e instanceof Error ? e.message : e) }),
    );
  }, []);

  switch (state.step) {
    case 'loading':
      return <p className="wait">Loading…</p>;
    case 'failed':
      return (
        <p className="wait" role="alert">
          {state.message}
        </p>
      );
    case 'start':
      return (
        <Start
          onDone={(comparison) => setState({ step: 'result', comparison })}
          onBack={
            state.previous
              ? () => setState({ step: 'result', comparison: state.previous as Comparison })
              : null
          }
        />
      );
    case 'result':
      return (
        <Workspace
          key={state.comparison.oldId + state.comparison.newId}
          comparison={state.comparison}
          onRestart={() => setState({ step: 'start', previous: state.comparison })}
        />
      );
  }
}
