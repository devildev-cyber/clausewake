# Semantics

## Terms

- **Clause:** a numbered unit of text with a place in the hierarchy, such as 5.2(b).
- **Match:** the decision that a clause in one version is the same clause in the other.
- **Edit:** a difference in the text: reworded, added, removed, moved, split or merged.
- **Effect:** a clause whose own words are the same but whose meaning depends on something that changed.
- **Path:** the chain of definitions and references that connects an edit to an effect.

## Kinds of effect

| Effect | Example |
|---|---|
| Changed definition | "Fees" now allows discounts, and clause 3.1 says "pay the Fees" |
| Through another definition | "Late Amount" uses "Fees", and clause 3.2 uses "Late Amount" |
| Reference to a different clause | "clause 5.1" stayed, but clause 5.1 is now another clause |
| Reference to nothing | The clause it names was removed |
| Correctly updated reference | "clause 5.1" became "clause 5.2" because the clause moved: **not** a finding |

The last row matters as much as the others. After one insertion, dozens of references may be updated correctly, and
reporting them would bury the one that was not.

## Rules

1. Match clauses by wording across the whole document, then use position and numbering to settle ties.
2. Compare what a reference **pointed to**, not the number it shows.
3. A definition can apply to the whole contract or to one clause only. Respect its scope.
4. Follow definitions through other definitions, stop at cycles, and report the cycle.
5. Rank findings: changed money, dates, duties and limits first, then other wording, then layout.
6. Different line breaks, hyphenation, fonts and page numbers are not changes.

## Open decisions

- **When is a reworded clause a new clause?** The prototype uses one fixed limit of 60% shared words.
- **How far should effects spread?** If "Services" changes, almost every clause is affected.
- **How sure must a finding be?** Decide what to show plainly, what to mark as uncertain, and what to leave out.
