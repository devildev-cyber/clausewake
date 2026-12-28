import { useId, useState } from 'react';
import { compare } from './api';
import type { Comparison } from './types';

interface Props {
  onDone: (comparison: Comparison) => void;
  onBack: (() => void) | null;
}

export function Start({ onDone, onBack }: Props) {
  const [oldFile, setOldFile] = useState<File | null>(null);
  const [newFile, setNewFile] = useState<File | null>(null);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');

  async function start() {
    if (!oldFile || !newFile) return;
    setBusy(true);
    setMessage('');
    try {
      onDone(await compare(oldFile, newFile));
    } catch (e) {
      setMessage(e instanceof Error ? e.message : String(e));
      setBusy(false);
    }
  }

  return (
    <main className="start">
      <h1>Clausewake</h1>
      <p>Compare two versions of a contract and see what the changes do.</p>
      <div className="choices">
        <Choice
          title="Old version"
          hint="The draft you agreed on"
          file={oldFile}
          onChoose={setOldFile}
        />
        <Choice
          title="New version"
          hint="The file you received"
          file={newFile}
          onChoose={setNewFile}
        />
      </div>
      {message && (
        <p className="problem" role="alert">
          {message}
        </p>
      )}
      <div className="actions">
        <button className="primary" disabled={!oldFile || !newFile || busy} onClick={start}>
          {busy ? 'Comparing…' : 'Compare'}
        </button>
        {onBack && (
          <button disabled={busy} onClick={onBack}>
            Back to the last result
          </button>
        )}
      </div>
      <p className="quiet">
        PDF files with one column of text, up to 30 MB each. They stay on this computer. Clausewake
        helps you read. It does not give legal advice.
      </p>
    </main>
  );
}

interface ChoiceProps {
  title: string;
  hint: string;
  file: File | null;
  onChoose: (file: File) => void;
}

function Choice({ title, hint, file, onChoose }: ChoiceProps) {
  const id = useId();
  const [over, setOver] = useState(false);
  return (
    <label
      htmlFor={id}
      className={`choice${over ? ' over' : ''}${file ? ' chosen' : ''}`}
      onDragOver={(e) => {
        e.preventDefault();
        setOver(true);
      }}
      onDragLeave={() => setOver(false)}
      onDrop={(e) => {
        e.preventDefault();
        setOver(false);
        const dropped = e.dataTransfer.files[0];
        if (dropped) onChoose(dropped);
      }}
    >
      <strong>{title}</strong>
      <span>{file ? file.name : hint}</span>
      <span className="quiet">
        {file ? 'Choose another file' : 'Drop a PDF here or click to choose'}
      </span>
      <input
        id={id}
        type="file"
        accept="application/pdf,.pdf"
        onChange={(e) => {
          const chosen = e.target.files?.[0];
          if (chosen) onChoose(chosen);
        }}
      />
    </label>
  );
}
