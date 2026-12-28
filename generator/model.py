"""Builds a made-up contract, edits a copy of it, and works out the true findings.

The truth comes from the structure (names of clauses, marked terms and references), never from reading the
finished text. The program under test must not be used here.
"""

from __future__ import annotations

import copy
import random
import re
from collections import deque
from dataclasses import dataclass, field

import pool

MARK = re.compile(r"\{([tcn]):([^}]*)\}")


def choose_values(text: str, rng: random.Random) -> str:
    """Fix the value of every {n:...} while keeping the alternatives for a later edit."""

    def pick(match: re.Match) -> str:
        if match[1] != "n":
            return match[0]
        values = match[2].split("|")
        chosen = rng.choice(values)
        return "{n:" + "|".join([chosen] + [v for v in values if v != chosen]) + "}"

    return MARK.sub(pick, text)


def next_value(text: str) -> str:
    """Change the first {n:...} to another value."""

    def turn(match: re.Match) -> str:
        first, *others = match[2].split("|")
        return "{n:" + "|".join([*others, first]) + "}"

    return re.sub(r"\{(n):([^}]*)\}", turn, text, count=1)


def terms_in(text: str) -> list[str]:
    return [m[2] for m in MARK.finditer(text) if m[1] == "t"]


def references_in(text: str) -> list[str]:
    return [m[2] for m in MARK.finditer(text) if m[1] == "c"]


@dataclass
class Clause:
    name: str
    text: str
    term: str | None = None  # the term that this clause defines
    options: dict[str, list[str]] = field(default_factory=dict)
    # For references that were not updated: name of the target -> number still shown.
    stale: dict[str, str] = field(default_factory=dict)


@dataclass
class Section:
    name: str
    heading: str
    clauses: list[Clause]


@dataclass
class Contract:
    title: str
    client: str
    supplier: str
    sections: list[Section]
    schedule_a: list[str]
    schedule_b: list[str]

    def numbers(self) -> dict[str, str]:
        numbers = {}
        for s, section in enumerate(self.sections, 1):
            numbers["section:" + section.name] = str(s)
            for c, clause in enumerate(section.clauses, 1):
                numbers[clause.name] = f"{s}.{c}"
        return numbers

    def clauses(self) -> list[Clause]:
        return [c for s in self.sections for c in s.clauses]

    def text_of(self, clause: Clause, numbers: dict[str, str]) -> str:
        def show(match: re.Match) -> str:
            kind, value = match[1], match[2]
            if kind == "t":
                return value
            if kind == "n":
                return value.split("|")[0]
            return "clause " + clause.stale.get(value, numbers.get(value, "?"))

        body = MARK.sub(show, clause.text)
        return f'"{clause.term}" means {body}' if clause.term else body


def definition(term: str, text: str) -> Clause:
    return Clause("def." + term, text, term)


def build(rng: random.Random) -> Contract:
    keep = rng.uniform(0.6, 0.95)
    sections = []
    for name, heading, clauses in pool.SECTIONS:
        if name not in ("work", "pay", "end", "after") and rng.random() > 0.85:
            continue
        kept = [
            Clause(key, choose_values(text, rng), options=options)
            for key, (text, options) in clauses.items()
            if rng.random() < keep
        ]
        if len(kept) >= 2:
            sections.append(Section(name, heading, kept))
    # Drop clauses that name a clause which is not there.
    while True:
        names = {c.name for s in sections for c in s.clauses}
        before = len(names)
        for section in sections:
            section.clauses = [c for c in section.clauses if set(references_in(c.text)) <= names]
        if sum(len(s.clauses) for s in sections) == before:
            break
    sections = [s for s in sections if s.clauses]

    needed = {t for s in sections for c in s.clauses for t in terms_in(c.text)}
    waiting = deque(needed)
    while waiting:
        for term in terms_in(pool.DEFINITIONS[waiting.popleft()][0]):
            if term not in needed:
                needed.add(term)
                waiting.append(term)
    definitions = [definition(t, choose_values(pool.DEFINITIONS[t][0], rng)) for t in sorted(needed)]
    return Contract(
        rng.choice(["Design Services Agreement", "Agreement for Design Work", "Studio Services Contract"]),
        rng.choice(pool.CLIENTS),
        rng.choice(pool.SUPPLIERS),
        [Section("def", "Definitions", definitions), *sections],
        [choose_values(line, rng) for line in pool.SCHEDULE_A],
        [choose_values(line, rng) for line in pool.SCHEDULE_B],
    )


class Editor:
    """Applies edits to a copy. Every clause is edited at most once."""

    def __init__(self, contract: Contract, rng: random.Random):
        self.old = contract
        self.new = copy.deepcopy(contract)
        self.rng = rng
        self.touched: set[str] = set()
        self.inserted = 0
        self.log: list[str] = []

    def find(self, name: str) -> tuple[Section, int]:
        for section in self.new.sections:
            for i, clause in enumerate(section.clauses):
                if clause.name == name:
                    return section, i
        raise KeyError(name)

    def pick(self, test) -> Clause | None:
        candidates = [c for c in self.new.clauses() if c.name not in self.touched and test(c)]
        if not candidates:
            return None
        chosen = self.rng.choice(candidates)
        self.touched.add(chosen.name)
        return chosen

    def usable(self, text: str) -> bool:
        names = {c.name for c in self.new.clauses()}
        terms = {c.term for c in self.new.clauses() if c.term}
        return set(references_in(text)) <= names and set(terms_in(text)) <= terms

    def change_definition(self, term: str | None = None, option: int | None = None) -> None:
        def other(c: Clause) -> bool:
            return bool(c.term) and any(self.usable(t) for t in pool.DEFINITIONS[c.term][1:])

        clause = self.pick(lambda c: other(c) and term in (None, c.term))
        if clause:
            texts = [t for t in pool.DEFINITIONS[clause.term][1:] if self.usable(t)]
            text = pool.DEFINITIONS[clause.term][option] if option else self.rng.choice(texts)
            clause.text = choose_values(text, self.rng)
            self.log.append(f"definition of {clause.term}")

    def change_value(self, name: str | None = None) -> None:
        clause = self.pick(lambda c: not c.term and "{n:" in c.text and name in (None, c.name))
        if clause:
            clause.text = next_value(clause.text)
            self.log.append(f"value in {clause.name}")

    def reword(self, kind: str, name: str | None = None) -> None:
        def possible(c: Clause) -> bool:
            return name in (None, c.name) and any(self.usable(t) for t in c.options.get(kind, []))

        clause = self.pick(possible)
        if clause:
            # Keep the values that are already in the text, so that this is one edit and not two.
            values = iter(re.findall(r"\{n:[^}]*\}", clause.text))
            text = self.rng.choice([t for t in clause.options[kind] if self.usable(t)])
            clause.text = re.sub(r"\{n:[^}]*\}", lambda m: next(values, m[0]), text)
            self.log.append(f"{kind} words in {clause.name}")

    def new_clause(self, name: str | None = None) -> Clause | None:
        present = {c.name for c in self.new.clauses()}
        choice = [n for n, t in pool.EXTRA.items() if n not in present and self.usable(t) and name in (None, n)]
        if not choice:
            return None
        chosen = self.rng.choice(choice)
        self.touched.add(chosen)
        return Clause(chosen, choose_values(pool.EXTRA[chosen], self.rng))

    def insert(self, name: str | None = None, section: str | None = None, at: int | None = None) -> None:
        clause = self.new_clause(name)
        if clause:
            place = self.rng.choice([s for s in self.new.sections[1:] if section in (None, s.name)])
            place.clauses.insert(self.rng.randint(0, len(place.clauses)) if at is None else at, clause)
            self.log.append(f"inserted {clause.name}")

    def remove(self, name: str | None = None) -> None:
        clause = self.pick(lambda c: not c.term and name in (None, c.name) and len(self.find(c.name)[0].clauses) > 1)
        if clause:
            section, i = self.find(clause.name)
            del section.clauses[i]
            self.log.append(f"removed {clause.name}")

    def replace(self) -> None:
        clause = self.new_clause()
        victim = self.pick(lambda c: not c.term and not c.name.startswith("extra."))
        if clause and victim:
            section, i = self.find(victim.name)
            section.clauses[i] = clause
            self.log.append(f"replaced {victim.name} by {clause.name}")

    def move(self) -> None:
        clause = self.pick(
            lambda c: not c.term and len(self.find(c.name)[0].clauses) > 1 and not c.name.startswith("extra.")
        )
        if clause:
            section, i = self.find(clause.name)
            target = self.rng.choice([s for s in self.new.sections[1:] if s is not section])
            del section.clauses[i]
            target.clauses.insert(self.rng.randint(0, len(target.clauses)), clause)
            self.log.append(f"moved {clause.name}")

    def insert_section(self) -> None:
        name, heading, names = pool.EXTRA_SECTION
        if any(c.name in names for c in self.new.clauses()):
            return
        self.touched.update(names)
        clauses = [Clause(n, choose_values(pool.EXTRA[n], self.rng)) for n in names]
        self.new.sections.insert(self.rng.randint(2, len(self.new.sections)), Section(name, heading, clauses))
        self.log.append("inserted a section")

    def change_schedule(self) -> None:
        lines = self.new.schedule_a
        i = self.rng.randrange(len(lines))
        lines[i] = next_value(lines[i])
        self.log.append("a price in Schedule A")

    def leave_references(self, chance: float) -> None:
        """Forget to update some references, and all references to removed clauses."""
        before, after = self.old.numbers(), self.new.numbers()
        for clause in self.new.clauses():
            for target in references_in(clause.text):
                gone = target not in after
                if gone or (before[target] != after[target] and self.rng.random() < chance):
                    clause.stale[target] = before[target]


def edit(contract: Contract, rng: random.Random) -> Editor:
    editor = Editor(contract, rng)
    for action, low, high in [
        (editor.change_definition, 1, 2),
        (editor.insert, 1, 3),
        (editor.remove, 0, 2),
        (editor.move, 0, 2),
        (editor.replace, 0, 1),
        (editor.change_value, 1, 4),
        (lambda: editor.reword("other"), 1, 4),
        (lambda: editor.reword("rewritten"), 0, 2),
        (editor.change_schedule, 0, 1),
    ]:
        for _ in range(rng.randint(low, high)):
            action()
    if rng.random() < 0.3:
        editor.insert_section()
    editor.leave_references(0.4)
    return editor


def truth(editor: Editor) -> dict:
    """The findings and effects that a perfect comparison reports, in the form the benchmark compares."""
    old, new = editor.old, editor.new
    before, after = old.numbers(), new.numbers()
    old_clauses = {c.name: c for c in old.clauses()}
    new_clauses = {c.name: c for c in new.clauses()}
    findings = []

    def add(kind: str, name: str | None, other: str | None, detail: str = "") -> None:
        findings.append([kind, before.get(name, "") if name else "", after.get(other, "") if other else "", detail])

    def bare(clause: Clause) -> str:
        """The text as a reader sees it, except that references name their target."""
        return re.sub(r"\{n:([^|}]*)[^}]*\}", r"\1", clause.text)

    changed = set()
    for name in old_clauses.keys() | new_clauses.keys():
        if name not in new_clauses:
            add("removed", name, None)
        elif name not in old_clauses:
            add("added", None, name)
        else:
            if bare(old_clauses[name]) != bare(new_clauses[name]):
                changed.add(name)
                add("reworded", name, name)
            if name in moved(old, new):
                add("moved", name, name)
    old_sections = {s.name for s in old.sections}
    for section in new.sections:
        if section.name not in old_sections:
            add("added", None, "section:" + section.name)
    new_sections = {s.name for s in new.sections}
    for section in old.sections:
        if section.name not in new_sections:
            add("removed", "section:" + section.name, None)
    for label, a, b in [("Schedule A", old.schedule_a, new.schedule_a), ("Schedule B", old.schedule_b, new.schedule_b)]:
        if a != b:
            findings.append(["reworded", label, label, ""])

    for name in old_clauses.keys() & new_clauses.keys():
        old_targets = references_in(old_clauses[name].text)
        for target in references_in(new_clauses[name].text):
            shown = new_clauses[name].stale.get(target)
            if target in old_targets and shown is not None and after.get(target) != shown:
                add("reference", name, name, shown)

    users: dict[str, list[Clause]] = {}
    for clause in new.clauses():
        for term in terms_in(clause.text):
            users.setdefault(term, []).append(clause)
    effects = []
    for root in sorted(c.term for c in old.clauses() if c.term and c.name in changed):
        reached = {"def." + root}
        waiting, known = deque([root]), {root}
        while waiting:
            term = waiting.popleft()
            for clause in users.get(term, []):
                if clause.term and clause.term not in known:
                    known.add(clause.term)
                    waiting.append(clause.term)
                if clause.name in reached:
                    continue
                reached.add(clause.name)
                if clause.name in old_clauses and clause.name not in changed:
                    effects.append([root, after[clause.name], "direct" if term == root else "indirect"])
    return {"edits": editor.log, "findings": sorted(findings), "effects": sorted(effects)}


def moved(old: Contract, new: Contract) -> set[str]:
    home = {c.name: s.name for s in old.sections for c in s.clauses}
    return {c.name for s in new.sections for c in s.clauses if home.get(c.name, s.name) != s.name}


def check_pool() -> None:
    """Every use of a defined term in the pool must be marked, or the truth would be incomplete."""
    texts = [t for options in pool.DEFINITIONS.values() for t in options]
    texts += [
        t
        for _, _, cs in pool.SECTIONS
        for t, o in cs.values()
        for t in (t, *o.get("other", []), *o.get("rewritten", []))
    ]
    texts += [*pool.EXTRA.values(), *pool.SCHEDULE_A, *pool.SCHEDULE_B]
    for text in texts:
        plain = MARK.sub("", text)
        for term in pool.DEFINITIONS:
            if re.search(rf"\b{term}\b", plain):
                raise ValueError(f"{term} is not marked in: {text}")
