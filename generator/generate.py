"""Writes pairs of made-up contracts with known edits.

python generate.py --out DIR --seeds 1-20
    One folder per seed: old.pdf, new.pdf, copy.pdf (the old text in another layout) and truth.json.
python generate.py --sample DIR
    The contract that the documentation uses.
"""

from __future__ import annotations

import argparse
import json
import random
from pathlib import Path

import model
import pool
from render import Layout, random_layout, render


def parse_seeds(text: str) -> list[int]:
    first, _, last = text.partition("-")
    return list(range(int(first), int(last or first) + 1))


def write_pair(seed: int, folder: Path) -> dict:
    rng = random.Random(seed)
    contract = model.build(rng)
    editor = model.edit(contract, rng)
    truth = {"seed": seed, **model.truth(editor)}
    folder.mkdir(parents=True, exist_ok=True)
    layouts = [random_layout(rng) for _ in range(3)]
    render(contract, layouts[0], folder / "old.pdf", 1, seed)
    render(editor.new, layouts[1], folder / "new.pdf", 2, seed + 1)
    render(contract, layouts[2], folder / "copy.pdf", 3, seed + 2)
    truth["layouts"] = [vars(layout) for layout in layouts]
    (folder / "truth.json").write_text(json.dumps(truth, indent=1) + "\n")
    return truth


SAMPLE = {
    "work": ["work.care", "work.plan", "work.access", "work.report"],
    "pay": ["pay.due", "pay.interest", "pay.invoice", "pay.dispute", "pay.expenses"],
    "end": ["end.notice", "end.early", "end.breach"],
    "after": ["after.pay", "after.handover"],
    "change": ["change.ask", "change.answer", "change.price"],
    "own": ["own.transfer", "own.tools", "own.show", "own.licence"],
    "argue": ["argue.talk", "argue.mediate", "argue.work"],
    "secret": ["secret.keep", "secret.staff", "secret.time"],
    "risk": ["risk.cap", "risk.never", "risk.indirect"],
    "gen": ["gen.notice", "gen.whole", "gen.amend", "gen.law"],
}


def write_sample(folder: Path) -> None:
    rng = random.Random(1)

    sections = []
    for name, heading, clauses in pool.SECTIONS:
        if name in SAMPLE:
            chosen = [model.Clause(n, clauses[n][0], options=clauses[n][1]) for n in SAMPLE[name]]
            sections.append(model.Section(name, heading, chosen))
    terms = [
        "Change Request",
        "Client",
        "Confidential Information",
        "Fees",
        "Late Amount",
        "Liability Cap",
        "Materials",
        "Services",
        "Supplier",
    ]
    names = {c.name for s in sections for c in s.clauses}
    missing = {r for s in sections for c in s.clauses for r in model.references_in(c.text)} - names
    if missing:
        raise ValueError(f"the sample refers to clauses that it does not contain: {missing}")
    definitions = [model.definition(t, pool.DEFINITIONS[t][0]) for t in terms]
    contract = model.Contract(
        "Design Services Agreement",
        pool.CLIENTS[0],
        pool.SUPPLIERS[0],
        [model.Section("def", "Definitions", definitions), *sections],
        pool.SCHEDULE_A,
        pool.SCHEDULE_B,
    )
    editor = model.Editor(contract, rng)
    editor.change_definition("Fees", 1)
    returned = model.Clause(
        "after.return", "The {t:Supplier} will return all documents and {t:Materials} to the {t:Client} within 5 days."
    )
    editor.find("after.pay")[0].clauses.insert(0, returned)
    editor.touched.add(returned.name)
    editor.change_value("end.breach")
    editor.reword("other", "own.show")
    editor.remove("work.report")
    editor.leave_references(0)
    editor.find("end.early")[0].clauses[1].stale["after.pay"] = contract.numbers()["after.pay"]

    folder.mkdir(parents=True, exist_ok=True)
    render(contract, Layout(header="{title}", footer="Page {page}"), folder / "agreed.pdf", 1, 1)
    render(
        editor.new,
        Layout(page="LETTER", font="Times", size=12, header="{title}", footer="{page}", curly=True, hyphens=1),
        folder / "final.pdf",
        2,
        2,
    )
    (folder / "truth.json").write_text(json.dumps(model.truth(editor), indent=1) + "\n")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", type=Path)
    parser.add_argument("--seeds", default="1-10")
    parser.add_argument("--sample", type=Path)
    options = parser.parse_args()
    model.check_pool()
    if options.sample:
        write_sample(options.sample)
    if options.out:
        for seed in parse_seeds(options.seeds):
            write_pair(seed, options.out / str(seed))
