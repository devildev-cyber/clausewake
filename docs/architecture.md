# Architecture

```text
two PDFs
   |
 reader      characters with positions -> lines -> clauses, and a list of the text that was set aside
   |
 matching    which clause became which
   |
 comparison  changed words, references that point elsewhere, definitions and everything they reach
   |
 report      ranked findings with evidence on both pages  ->  text, JSON, viewer
```

| Part | Language | Job |
|---|---|---|
| `core/` | Java 21 | `read`: PDF to clauses, with Apache PDFBox. `compare`: matching and effects. `report`: text. |
| `server/` | Java 21 | Command line, JSON, and the local web server from the JDK. Builds the one jar. |
| `web/` | TypeScript, React | Both documents side by side, the findings, and the path behind each one. |
| `generator/` | Python | Made-up contracts with known edits in many layouts, and the benchmark. |
| `samples/` | | The example from the README. Made by `generate.py --sample`. |
| `experiments/` | Java | The first prototype, with its fixed 60% rule. Nothing uses it. |

Java fits because PDFBox is a mature open-source PDF library, and the clause and effect types map well to Java
records and sealed interfaces.

## Reading

A PDF stores characters with positions. `LineExtractor` puts them into words and lines. `PageFurniture` sets aside what
repeats at the edges of the pages. `ClauseBuilder` cuts the lines into clauses.

A line that starts with a number is not always a clause: "within / 7 days" breaks across lines too. The number must
continue the numbering, and two of three signs must agree: extra space above the line, a number standing apart from its
text, and an earlier line that ended its sentence.

Every word keeps its page and position. The highlights in the viewer are these positions, drawn over a picture of the
page.

## Rules for contributors

- Read [semantics.md](semantics.md) before changing how clauses are matched or effects are traced. If the code and that
  document disagree, settle that first.
- Every finding carries its evidence: file, page and position on both sides.
- Never drop text silently. Text that belongs to no clause is listed in the report.
- Match clauses by content. A clause number is a hint, never proof.
- All sample contracts are made up. Never add a real contract, name or company.
- The generator shares no code with the reader. It knows the true answer, and the reader must not.
- Report found, missed and false findings together, and name the seeds. Use seeds that were not used for choosing a
  rule. After a fix, measure again with new ones.

## Testing

The generator builds a contract, applies known edits, and prints both versions with different fonts, page sizes, line
lengths, numbering styles, headers and hyphenation. The true findings come from the structure of the contract, not from
its text. The benchmark reports how many were found, how many were missed and how many were false.

Comparing a contract with a differently formatted copy of itself must give no findings at all. The benchmark fails
otherwise. It also fails when a false finding is marked "certain", when less than 93% is found, or when more than 12% of
the findings are false.

The browser tests start the real program, open the viewer in Chrome, and check that the highlights lie on the right
words. They fail on any request to another address.

## Security

Contracts are private, and PDFs come from other people.

- The server listens on 127.0.0.1 only and refuses requests that name another host.
- Every request needs a random key. It is part of the printed address and then moves to a cookie that scripts and other
  sites cannot use. Requests that change something also need a header that other sites cannot send.
- Uploads are limited in size and number of pages. They stay in a private temporary folder until the program ends.
- Pages reach the browser as pictures. Nothing inside a PDF is executed, and the page may not load anything from
  elsewhere.
- A damaged or very complex PDF can still use much time and memory. There is no limit on that yet.

## Known technical risks

- **PDFs contain positions, not structure.** Reading order, columns and tables must be worked out.
- **Scanned pages contain no text.** They are detected and reported. Reading them is out of scope.
- **Generated contracts are tidier than real ones.** Add layouts by hand that imitate difficult documents.
- **Font cache.** PDFBox writes a cache file to the home folder unless `pdfbox.fontcache` is set. The program and the
  tests set it.
