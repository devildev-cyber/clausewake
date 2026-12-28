# Roadmap

## Baseline: a small product that works

**Done in version 0.1.0.** The README lists its results and its limits.

**B0.** Read single-column PDFs into clauses. Generator for simple made-up contracts with known edits.
**B1.** Match clauses. Find edits, changed definitions and references that now point elsewhere.
**B2.** Ranked report on the command line and as JSON, with page and position for every finding.
**B3.** Web viewer: both PDFs side by side. Click a finding to see it in both.
*Done when* someone can open two PDFs and find the 4.2 problem from the README without help.

## Milestones

None of these has been started.

**M1. Real layouts.** (a) Columns, footnotes and text that crosses pages. (b) Tables, compared cell by cell.
(c) All numbering styles, schedules and unnumbered headings.
*Hard part:* deciding the reading order when the file does not say.

**M2. Matching under heavy editing.** (a) Split and merged clauses. (b) Clauses both moved and reworded. (c) Clauses
rewritten with entirely different words, which the baseline shows as a removed and a new one.
*Hard part:* choosing the best match for the whole document, not clause by clause.

**M3. Definitions.** (a) Scope, and terms defined inside sentences. (b) Plurals, short forms, unused and undefined
terms. (c) A readable path for every effect.
*Hard part:* showing a change that reaches 80 clauses without listing 80 lines.

**M4. References.** (a) Ranges and relative ones, such as "paragraph (b) above". (b) Wrong, missing and circular ones.
*Done when* renumbering a 60-page contract gives only the references that are really wrong.

**M5. Duties, money and time.** (a) Amounts, percentages, dates and periods as values. (b) "May" became "must", a
lost "not", a new exception. (c) A calendar of deadlines before and after.
*Hard part:* "30 days" and "one month" are not equal, and "within" and "after" are opposites.

**M6. Amendments.** (a) Read instructions such as "clause 4.1 is deleted and replaced by". (b) Build the contract as it
stands on a given date. (c) Report amendments that conflict or name a clause that no longer exists.
*Hard part:* amendments change the numbering that later amendments refer to.

**M7. Negotiation history.** (a) Follow a clause through many versions. (b) Find a change that was rejected and later
came back. (c) Keep a list of agreed points and check each new version against it.

**M8. Daily use.** (a) 300 pages, fast, with exact highlights. (b) Word files, including tracked changes. (c) A marked
PDF to send to the other side.

M1 and M2 come first. After that the order is open.

## Out of scope

Legal advice, reading scanned pages, and judging whether a change is fair.
