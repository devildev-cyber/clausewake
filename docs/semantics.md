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
3. A definition can apply to the whole contract or to one clause only. Respect its scope. *Version 0.1.0 treats every
   definition as valid for the whole contract.*
4. Follow definitions through other definitions, stop at cycles, and report the cycle.
5. Rank findings by what they do, see [Ranking](#ranking).
6. Different line breaks, hyphenation, fonts and page numbers are not changes.

## Reworded or new

**Rule:** there is no fixed percentage of shared words. All clauses of both versions are matched together, so that the
whole set of pairs fits best. Wording counts most. Position and numbering come second. An unclear pair is marked
"please check" instead of being forced to yes or no.

**Reason:** any fixed percentage is wrong in both directions. The prototype used 60%. "The Supplier will not hire
employees of the Client during the project" and "The Supplier will not show drawings of the Client during the project"
share more than that and are two different clauses. "Insurance for the vans must be in place before any delivery
starts" can be rewritten in the same place with fewer shared words and is still the same clause. The test
`noFixedLimitSeparatesRewordedFromNew` holds this example.

In detail:

1. Clauses with identical words are paired first, then clauses that define the same term.
2. For the others, words that are rare in the contract count more than common ones, and neighbouring words count as
   pairs. The same neighbours, number and heading add up to a quarter to the score.
3. The set of pairs with the highest total is chosen.
4. A pair is certain when its wording is close enough and no other clause comes near it. It needs less shared wording
   when it stands in the same place.
5. A clause without a partner names its best counterpart in the other version, if there is one, and both are marked
   "please check". A clause rewritten with entirely different words and a clause replaced by another one look the same.
   Only a person can tell.

There still are numbers behind this: a pair needs a minimum score, and a certain pair needs a higher one. They are in
`Matching.java`. They were chosen on seeds 1 to 40 of the generator. They decide how a pair is marked, not
whether it is shown.

## Spread of effects

**Rule:** follow an effect all the way. Show the affected clauses under the change that caused them, with a count, the
most important clauses first, and direct effects before indirect ones.

**Reason:** if "Services" changes, almost every clause is affected. A list of 80 separate findings hides the one change
that a person has to judge. Stopping early would hide effects without saying so. A group with a count does neither.

- The text report shows the first eight clauses and says how many more there are. `--all`, the JSON and the viewer show
  every one.
- An affected clause that was changed itself is named at the end of the group, because it has its own finding.
- A reference that now points elsewhere is a finding of its own and names what caused it. It is not put under that
  cause, because one wrong reference often has several causes, and because it is usually the thing to correct.

## Certainty

**Rule:** there are two levels, "certain" and "please check". Nothing is left out silently. What is not shown in full is
at least counted.

**Reason:** a person can act on two levels. A percentage looks exact and only moves the question to the reader. A
finding that was left out cannot be checked by anyone.

- A finding is never more certain than the pairs it depends on. A wrong reference is certain only if the clause that
  contains it, the clause it meant and the clause it means now were all matched clearly.
- "Nothing like it is in the old version" is certain only if no unclear pair could change it.
- Headers, footers, columns, jumps in the numbering, references to clauses that do not exist and terms that are defined
  twice are listed in the report.
- The benchmark counts both levels separately. A false finding marked "certain" makes it fail.

## Ranking

Findings are ordered by what a wrong decision would cost:

1. a reference that now means another clause, or none
2. a changed definition that affects other clauses
3. changed wording about money, time, numbers, duties or liability, then clauses about these that were removed or added
4. other removed, added and reworded clauses
5. headings, and clauses that only moved

References come first because nothing in the text shows that they changed. An ordinary comparison finds everything else.
Within a level, findings follow the order of the document. Layout never appears, because it is not a change.
