# Clausewake

Clausewake compares two versions of a contract, both as PDF, and shows **what the changes do**, not only where
the words differ.

You agreed on a draft. A week later the final PDF arrives. An ordinary comparison marks the edited words. It
does not tell you that a clause you never touched now means something else.

## Example

The prototype compares two short made-up contracts. One clause was inserted, so the ones after it moved down:

```text
4.2 still says "clause 5.1", but that is a different clause now
    before: The Client will pay for all work that was completed before the end date of this agreement.
    now:    The Supplier will return all documents and materials to the Client within 5 days.
```

Clause 4.2 has exactly the same words in both files. Its effect has changed completely.

It also follows definitions. The meaning of "Fees" changed, "Late Amount" is defined using "Fees", and clause 3.2
charges interest on a "Late Amount". So clause 3.2 is affected, although it never mentions "Fees".

## Principles

1. **Show the evidence.** Every finding links to the exact place on the page in both files.
2. **Effects are traced, not guessed.** Each one has a path: this definition, then that one, then this clause.
3. **Say what could not be read.** A page that was not understood is reported, never skipped silently.
4. **Private by design.** Everything runs on your own computer.

Clausewake helps a person read. It does not give legal advice or decide whether a change is acceptable.

## Status

Design stage. The prototype needs Java 21 and four libraries from Maven Central in `experiments/lib`:
`pdfbox`, `pdfbox-io` and `fontbox` 3.0.3, and `commons-logging` 1.3.3.

```sh
cd experiments && java -Dpdfbox.fontcache=. -cp 'lib/*' Probe.java
```

- [docs/semantics.md](docs/semantics.md): changes, effects and evidence
- [docs/architecture.md](docs/architecture.md): components and technology
- [docs/roadmap.md](docs/roadmap.md): the order of work
