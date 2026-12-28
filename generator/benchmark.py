"""Compares the findings of the program with the true findings of generated contracts.

python benchmark.py --jar ../server/target/clausewake.jar --seeds 101-130

For every kind of finding it prints how many were found, how many were missed and how many were false, first for
both levels together and then for "certain" and "please check" separately. The program only sees the PDFs.
"""

from __future__ import annotations

import argparse
import json
import re
import subprocess
import sys
import tempfile
from collections import Counter
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import model
from generate import parse_seeds, write_pair


def compare(jar: Path, old: Path, new: Path) -> dict:
    # Java can print warnings of its own to standard output, so the result goes to a file.
    result = new.with_suffix(".json")
    command = ["java", "-XX:TieredStopAtLevel=1", "-jar", str(jar), "compare", str(old), str(new)]
    done = subprocess.run([*command, "--json", str(result)], capture_output=True, timeout=120)
    if done.returncode not in (0, 1):
        raise RuntimeError(f"{old.parent}: {done.stderr.decode()}")
    return json.loads(result.read_text())


def reported(result: dict) -> dict[tuple, str]:
    """Findings and effects in the form that truth.json uses, with their certainty."""
    items = {}
    for f in result["findings"]:
        old = f["old"]["label"] if f["old"] else ""
        new = f["now"]["label"] if f["now"] else ""
        shown = re.sub(r"^clause ", "", f["reference"]["shown"]) if f["reference"] else ""
        items[(f["kind"], old, new, shown)] = f["certainty"]
        for group in f["effects"]:
            for directness in ("direct", "indirect"):
                for effect in group[directness]:
                    items[(directness + " effect", group["term"], effect["label"])] = effect["certainty"]
    return items


def linked(result: dict) -> set[tuple[str, str]]:
    """Removed and added clauses that the program presents as two possible forms of one clause."""
    pairs = set()
    for f in result["findings"]:
        if f["counterpart"]:
            old, new = (f["old"], f["counterpart"]) if f["kind"] == "removed" else (f["counterpart"], f["now"])
            pairs.add((old["label"], new["label"]))
    return pairs


def expected(truth: dict) -> set[tuple]:
    return {tuple(f) for f in truth["findings"]} | {(d + " effect", term, label) for term, label, d in truth["effects"]}


def run_seed(jar: Path, seed: int, folder: Path) -> dict:
    truth = write_pair(seed, folder)
    result = compare(jar, folder / "old.pdf", folder / "new.pdf")
    same = compare(jar, folder / "old.pdf", folder / "copy.pdf")
    got, want = reported(result), expected(truth)
    links = linked(result)
    return {
        "seed": seed,
        "linked": [k for k in want if k not in got and k[0] == "reworded" and (k[1], k[2]) in links],
        "found": [(k[0], got[k]) for k in want if k in got],
        "missed": [k for k in want if k not in got],
        "false": [(k, got[k]) for k in got if k not in want],
        "copy": reported(same),
        "clauses": sum(1 for u in result["old"]["units"] if u["kind"] == "clause"),
    }


def table(title: str, results: list[dict], level: str | None) -> tuple[int, int, int]:
    found, missed, false = Counter(), Counter(), Counter()
    for r in results:
        found.update(kind for kind, certainty in r["found"] if level in (None, certainty))
        false.update(key[0] for key, certainty in r["false"] if level in (None, certainty))
        if level is None:
            missed.update(key[0] for key in r["missed"])
    print(f"\n{title}")
    print(f"  {'':17}{'found':>7}" + (f"{'missed':>8}" if level is None else "") + f"{'false':>7}")
    for kind in ["reworded", "added", "removed", "moved", "reference", "direct effect", "indirect effect"]:
        row = f"  {kind:17}{found[kind]:7}" + (f"{missed[kind]:8}" if level is None else "") + f"{false[kind]:7}"
        print(row)
    totals = found.total(), missed.total(), false.total()
    print(f"  {'total':17}{totals[0]:7}" + (f"{totals[1]:8}" if level is None else "") + f"{totals[2]:7}")
    return totals


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--jar", type=Path, required=True)
    parser.add_argument("--seeds", default="101-130")
    parser.add_argument("--jobs", type=int, default=2)
    parser.add_argument("--details", action="store_true", help="list every missed and false finding")
    parser.add_argument("--least-found", type=float, default=0, help="fail below this share of true findings")
    parser.add_argument("--most-false", type=float, default=1, help="fail above this share of false findings")
    parser.add_argument(
        "--most-certain-false", type=int, default=0, help='fail above this number of false findings marked "certain"'
    )
    options = parser.parse_args()
    model.check_pool()

    with tempfile.TemporaryDirectory(prefix="clausewake-") as folder, ThreadPoolExecutor(options.jobs) as pool:
        seeds = parse_seeds(options.seeds)
        results = list(pool.map(lambda s: run_seed(options.jar, s, Path(folder) / str(s)), seeds))

    clauses = [r["clauses"] for r in results]
    print(f"{len(results)} pairs of contracts, seeds {options.seeds}, {min(clauses)} to {max(clauses)} clauses each")
    found, missed, false = table("Both levels", results, None)
    _, _, certain_false = table("Certain", results, "certain")
    table("Please check", results, "please_check")
    split = sum(len(r["linked"]) for r in results)
    print(f"\n{split} of the missed rewordings are shown as a removed and an added clause that point to each other.")
    if options.details:
        for r in results:
            for key in sorted(r["missed"]):
                print(f"  seed {r['seed']} missed {key}")
            for key, certainty in sorted(r["false"]):
                print(f"  seed {r['seed']} false  {key} {certainty}")
    noisy = [r for r in results if r["copy"]]
    print(f"\nSame contract in another layout: {len(results) - len(noisy)} of {len(results)} pairs without any finding")
    for r in noisy:
        print(f"  seed {r['seed']}: {sorted(r['copy'])[:5]}")

    good = found / max(1, found + missed)
    bad = false / max(1, found + false)
    print(f"\nFound {good:.1%} of the true findings. {bad:.1%} of the reported findings are false.")
    problems = []
    if noisy:
        problems.append("a contract in another layout has findings")
    if certain_false > options.most_certain_false:
        problems.append(f'{certain_false} false findings are marked "certain"')
    if good < options.least_found:
        problems.append(f"less than {options.least_found:.0%} was found")
    if bad > options.most_false:
        problems.append(f"more than {options.most_false:.0%} of the findings are false")
    if problems:
        print("The benchmark failed: " + ", ".join(problems) + ".", file=sys.stderr)
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
