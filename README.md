# Clausewake

Clausewake compares two versions of a contract, both as PDF, and shows **what the changes do**, not only where
the words differ.

You agreed on a draft. A week later the final PDF arrives. An ordinary comparison marks the edited words. It
does not tell you that a clause you never touched now means something else.

![The viewer with both contracts side by side](docs/viewer.png)

## Example

`samples/design-services` holds two versions of a short made-up contract, in different fonts and page sizes. One
clause was inserted, so the ones after it moved down:

```text
1. 4.2 still says "clause 5.1", but that is a different clause now
   [old 4.2 on page 1, new 4.2 on page 2]  The clause it used to mean is 5.2 now.
   before: The Client will pay for all work that was completed before the end date of this agreement.
   now:    The Supplier will return all documents and Materials to the Client within 5 days.
   The new 5.1 was inserted before it.
```

Clause 4.2 has exactly the same words in both files. Its effect has changed completely.

It also follows definitions. The meaning of "Fees" changed, "Late Amount" is defined using "Fees", and clause 3.2
charges interest on a "Late Amount". So clause 3.2 is affected, although it never mentions "Fees".

## Principles

1. **Show the evidence.** Every finding links to the exact place on the page in both files.
2. **Effects are traced, not guessed.** Each one has a path: this definition, then that one, then this clause.
3. **Say what could not be read.** Text that was not compared is listed, never skipped silently.
4. **Say how sure it is.** A finding is "certain" or "please check".
5. **Private by design.** Everything runs on your own computer.

Clausewake helps a person read. It does not give legal advice or decide whether a change is acceptable.

## Building

On Linux, this installs a JDK, Maven, Node.js and the Python packages into `.tools` and checks their checksums:

```sh
scripts/install-tools.sh
scripts/build.sh
```

Skip the first line where **Java 21, Maven and Node 22 or newer** are already installed. `scripts/build.sh` then uses
those, with the package mirrors that Maven and npm are set up to use. Nothing else is downloaded. The same without
the script:

```sh
cd web && npm ci && npm run build && cd ..
mvn package
```

The result is one file, `server/target/clausewake.jar`. It contains the viewer and only needs Java 21 to run.

## Using it

```sh
./clausewake serve OLD.pdf NEW.pdf      # open the printed address in a browser
./clausewake compare OLD.pdf NEW.pdf    # the same findings as text
./clausewake compare OLD.pdf NEW.pdf --json result.json
./clausewake read FILE.pdf              # the clauses as they were read
```

`./clausewake` is short for `java -jar server/target/clausewake.jar`. Start `serve` without files to choose them in
the browser. `compare` ends with status 0 without findings, 1 with findings, and 2 when it could not compare.

The viewer is only reachable from the same computer, and only with the key in the printed address. Files chosen in
the browser are limited to 30 MB and 600 pages. They are kept in a private temporary folder and deleted when the
program ends. A list of the installed fonts is kept in `~/.cache/clausewake`, or below `XDG_CACHE_HOME` if it is set.

## Checking

```sh
scripts/check.sh                 # everything, about a minute
scripts/check.sh java web        # only some parts
SEEDS=500-529 scripts/check.sh benchmark
```

The parts `java` and `web` need nothing more than the build. `generator` and `benchmark` need Python 3.12 with
`pip install -r generator/requirements.txt`. `browser` needs Google Chrome, or another Chromium named in
`BROWSER_PATH`.

## How good is it?

The generator writes made-up contracts with known edits. The benchmark compares the findings with those edits. This is
the result for 60 pairs of contracts with 23 to 75 clauses each, seeds 3001 to 3060. No rule or limit was adjusted
after looking at them:

| | Found | Missed | False |
|---|---:|---:|---:|
| Reworded | 412 | 40 | 0 |
| Added | 178 | 0 | 40 |
| Removed | 106 | 0 | 40 |
| Moved | 61 | 0 | 0 |
| Reference to another clause | 70 | 0 | 7 |
| Affected through a definition | 323 | 0 | 0 |
| **Total** | **1150** | **40** | **87** |
| of these marked "certain" | 983 | | 0 |
| of these marked "please check" | 167 | | 87 |

All 40 missed rewordings are clauses that were rewritten with other words. They are shown as a removed and a new clause
that point to each other, marked "please check". That one case makes up 80 of the 87 false findings. All 60 contracts
gave no finding when compared with a copy of themselves in another font, page size and line length.

These contracts share one pool of clauses and are tidier than real ones. Expect worse results on real documents.

## Known limits

- **Layout:** one column only. Columns are reported, but not read correctly. Tables and footnotes are read as plain
  text. Scanned and encrypted files are refused with an explanation.
- **Numbering:** `1`, `1.1`, `1.1.1` and so on. Points such as (a) or (i) are part of the clause around them, and
  "clause 5.2(b)" is treated as clause 5.2. A schedule is compared as one piece.
- **Splitting and merging:** a clause that became two is shown as a reworded and a new clause, marked "please check".
  References to it are marked in the same way.
- **Definitions:** `"Fees" means ...`, `includes` or `has the meaning`, at the start of a sentence, valid for the
  whole contract. Terms defined inside a sentence, plurals and definitions for one clause only are not recognised.
- **References:** only "clause 5.1" and "clauses 5.1 and 5.2". If the text of clause 5.1 changed, the clauses that
  refer to it are not listed as affected.
- **Trust in the file:** the text stored in the PDF is used. A file can store other text than it shows.

## Status

Version 0.1.0: the baseline of the [roadmap](docs/roadmap.md) works. The milestones after it are not started.

- [docs/semantics.md](docs/semantics.md): changes, effects and evidence
- [docs/architecture.md](docs/architecture.md): components, rules for contributors, security
- [docs/roadmap.md](docs/roadmap.md): the order of work
