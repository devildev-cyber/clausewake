"""Tests of the generator itself: if the truth were wrong, the benchmark would mean nothing."""

import random
import tempfile
import unittest
from pathlib import Path

import model
import pool
from generate import write_pair


def contract(*sections):
    built = [
        model.Section(name, name.title(), [model.Clause(n, t, term) for n, t, term in clauses])
        for name, clauses in sections
    ]
    return model.Contract("Title", "A", "B", built, ["x"], ["y"])


BASE = (
    ("def", [("def.Fees", "the listed amounts.", "Fees"), ("def.Late", "{t:Fees} not paid.", "Late")]),
    ("pay", [("a", "Pay the {t:Fees}.", None), ("b", "Add interest to {t:Late}.", None), ("c", "See {c:b}.", None)]),
)


class TruthTest(unittest.TestCase):
    def setUp(self):
        self.editor = model.Editor(contract(*BASE), random.Random(1))

    def truth(self):
        return model.truth(self.editor)

    def clause(self, name):
        section, i = self.editor.find(name)
        return section.clauses[i]

    def test_no_edit_has_no_findings(self):
        self.assertEqual(self.truth()["findings"], [])
        self.assertEqual(self.truth()["effects"], [])

    def test_effects_follow_definitions(self):
        self.clause("def.Fees").text = "other amounts."
        self.assertEqual(self.truth()["findings"], [["reworded", "1.1", "1.1", ""]])
        self.assertEqual(
            self.truth()["effects"], [["Fees", "1.2", "direct"], ["Fees", "2.1", "direct"], ["Fees", "2.2", "indirect"]]
        )

    def test_only_a_stale_reference_is_a_finding(self):
        section, _ = self.editor.find("a")
        section.clauses.insert(0, model.Clause("new", "New text."))
        added = ["added", "", "2.1", ""]
        self.editor.leave_references(0)
        self.assertEqual(self.truth()["findings"], [added])
        self.editor.leave_references(1)
        self.assertEqual(self.truth()["findings"], [added, ["reference", "2.3", "2.4", "2.2"]])

    def test_a_reference_to_a_removed_clause_stays_behind(self):
        self.editor.remove("b")
        self.editor.leave_references(0)
        self.assertEqual(self.truth()["findings"], [["reference", "2.3", "2.2", "2.2"], ["removed", "2.2", "", ""]])

    def test_terms_in_the_pool_are_marked(self):
        model.check_pool()
        pool.EXTRA["test"] = "The Fees are due."
        try:
            with self.assertRaises(ValueError):
                model.check_pool()
        finally:
            del pool.EXTRA["test"]

    def test_the_same_seed_writes_the_same_files(self):
        with tempfile.TemporaryDirectory() as folder:
            for name in ("one", "two"):
                write_pair(5, Path(folder, name))
            for file in ("old.pdf", "new.pdf", "copy.pdf", "truth.json"):
                self.assertEqual(Path(folder, "one", file).read_bytes(), Path(folder, "two", file).read_bytes(), file)


if __name__ == "__main__":
    unittest.main()
