# Architecture

```text
two PDFs
   |
 reader      characters with positions -> lines -> blocks -> clause tree
   |
 matcher     which clause became which
   |
 meaning     definitions, references, amounts, dates, duties
   |
 effects     follow every edit to the clauses it reaches
   |
 report      ranked findings with evidence on both pages  ->  web viewer, PDF, JSON
```

| Part | Language | Job |
|---|---|---|
| `core/` | Java 21 | Reader, matcher, meaning and effects. Uses Apache PDFBox. |
| `server/` | Java 21 | Local web server for the viewer. |
| `web/` | TypeScript, React | Both documents side by side, the findings, and the path behind each one. |
| `generator/` | Python | Creates made-up contracts with known edits, in many layouts. |

Java fits because PDFBox is a mature open-source PDF library, and the clause and effect types map well to Java
records and sealed interfaces.

## Testing

The generator writes a contract, applies known edits, and produces both PDFs with different fonts, page sizes and
column layouts. The list of edits and effects is the true answer. Each run reports how many were found, how many
were missed, and how many findings were false.

Comparing a contract with a differently formatted copy of itself must give no findings at all.

## Known technical risks

- **PDFs contain positions, not structure.** Reading order, columns and tables must be worked out.
- **Scanned pages contain no text.** They are detected and reported. Reading them is out of scope.
- **Generated contracts are tidier than real ones.** Add layouts by hand that imitate difficult documents.
- **Font cache.** PDFBox writes a cache file to the home folder unless `pdfbox.fontcache` is set.
