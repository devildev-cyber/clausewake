"""Prints a contract as a single-column PDF in one of many layouts."""

from __future__ import annotations

import os
import random
from dataclasses import dataclass
from pathlib import Path

import reportlab
from reportlab.lib.pagesizes import A4, A5, LETTER
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.pdfgen.canvas import Canvas

from model import Contract

FONTS = {
    "Helvetica": ("Helvetica", "Helvetica-Bold"),
    "Times": ("Times-Roman", "Times-Bold"),
    "Courier": ("Courier", "Courier-Bold"),
    "Vera": ("Vera", "VeraBd"),
}
for name in ("Vera", "VeraBd"):
    pdfmetrics.registerFont(TTFont(name, os.path.join(os.path.dirname(reportlab.__file__), "fonts", name + ".ttf")))


@dataclass
class Layout:
    page: str = "A4"
    font: str = "Helvetica"
    size: float = 11
    leading: float = 1.35
    gap: float = 0.6  # extra space between paragraphs, in lines
    margin: float = 60
    hanging: bool = True  # clause text starts to the right of its number
    dot: bool = False  # "5." or "5" in headings
    curly: bool = False
    hyphens: float = 0  # how often a long word is split at the end of a line
    justified: bool = False
    ligatures: bool = False
    header: str = ""
    footer: str = "Page {page}"


def random_layout(rng: random.Random) -> Layout:
    font = rng.choice(list(FONTS))
    page = rng.choice(["A4", "LETTER", "A5"])
    return Layout(
        page=page,
        font=font,
        size=rng.choice([9, 9.5, 10] if page == "A5" or font == "Courier" else [10, 10.5, 11, 12]),
        leading=rng.choice([1.2, 1.3, 1.45]),
        gap=rng.choice([0.4, 0.6, 0.9]),
        margin=rng.choice([40, 48] if page == "A5" else [54, 66, 80]),
        hanging=rng.random() < 0.6,
        dot=rng.random() < 0.5,
        curly=rng.random() < 0.5,
        hyphens=rng.choice([0, 0.5, 1]),
        justified=rng.random() < 0.3,
        ligatures=font == "Vera" and rng.random() < 0.5,
        header=rng.choice(["", "{title}", "{title} - version {version}"]),
        footer=rng.choice(["Page {page}", "{page}", "{client} / {supplier}   {page}", ""]),
    )


def split_word(word: str, room, rng: random.Random, layout: Layout) -> tuple[str, str] | None:
    """Break a word at its hyphen, or between two letters far from both ends."""
    if "-" in word[2:-2]:
        at = word.index("-", 2) + 1
        return (word[:at], word[at:]) if room(word[:at]) else None
    if len(word) < 9 or not word.isalpha() or rng.random() >= layout.hyphens:
        return None
    for at in range(len(word) - 4, 3, -1):
        if word[at - 1] in "aeiou" and word[at] not in "aeiou" and room(word[:at] + "-"):
            return word[:at] + "-", word[at:]
    return None


class Printer:
    def __init__(self, path: Path, contract: Contract, layout: Layout, version: int, rng: random.Random):
        self.layout, self.contract, self.version, self.rng = layout, contract, version, rng
        self.width, self.height = {"A4": A4, "A5": A5, "LETTER": LETTER}[layout.page]
        self.normal, self.bold = FONTS[layout.font]
        self.canvas = Canvas(str(path), pagesize=(self.width, self.height), invariant=1)
        self.canvas.setTitle(contract.title)
        self.page = 0
        self.line = layout.size * layout.leading
        self.new_page()

    def new_page(self) -> None:
        if self.page:
            self.canvas.showPage()
        self.page += 1
        names = {
            "title": self.contract.title,
            "version": self.version,
            "page": self.page,
            "client": self.contract.client,
            "supplier": self.contract.supplier,
        }
        self.canvas.setFont(self.normal, 8)
        self.canvas.drawString(self.layout.margin, self.height - 30, self.layout.header.format(**names))
        self.canvas.drawCentredString(self.width / 2, 24, self.layout.footer.format(**names))
        self.y = self.height - 62

    def typeset(self, text: str) -> str:
        if self.layout.curly:
            out, opening = [], True
            for char in text:
                if char == '"':
                    out.append("\u201c" if opening else "\u201d")
                    opening = not opening
                else:
                    out.append(char)
            text = "".join(out).replace("'", "\u2019")
        return text.replace("fi", "\ufb01") if self.layout.ligatures else text

    def paragraph(self, text: str, number: str = "", bold: bool = False, size: float = 0) -> None:
        size = size or self.layout.size
        font = self.bold if bold else self.normal
        left = self.layout.margin
        number_width = 3.4 * size if number and self.layout.hanging else 0
        first_indent = 0.0
        if number and not self.layout.hanging:
            text = number + " " + text
        left += number_width
        width = self.width - self.layout.margin - left

        def measure(s: str) -> float:
            return pdfmetrics.stringWidth(self.typeset(s), font, size)

        lines: list[str] = []
        line = ""
        waiting = text.split()
        while waiting:
            word = waiting.pop(0)
            trial = f"{line} {word}".strip()
            if measure(trial) <= width - first_indent or not line:
                line = trial
                continue
            parts = split_word(word, lambda p, line=line: measure(f"{line} {p}") <= width, self.rng, self.layout)
            if parts:
                line = f"{line} {parts[0]}"
                waiting.insert(0, parts[1])
            else:
                waiting.insert(0, word)
            lines.append(line)
            line = ""
        lines.append(line)

        text_line = size * self.layout.leading
        for i, content in enumerate(lines):
            if self.y < 56:
                self.new_page()
            self.canvas.setFont(font, size)
            if i == 0 and number_width:
                self.canvas.drawString(self.layout.margin, self.y, number)
            shown = self.typeset(content)
            spaces = shown.count(" ")
            spare = width - pdfmetrics.stringWidth(shown, font, size)
            stretch = self.layout.justified and i < len(lines) - 1 and spaces and 0 < spare < 0.25 * width
            self.canvas.drawString(left, self.y, shown, wordSpace=spare / spaces if stretch else 0)
            self.y -= text_line
        self.y -= self.layout.gap * self.line

    def finish(self) -> None:
        self.canvas.save()


def render(contract: Contract, layout: Layout, path: Path, version: int, seed: int) -> None:
    out = Printer(path, contract, layout, version, random.Random(seed))
    numbers = contract.numbers()
    out.paragraph(contract.title, bold=True, size=layout.size + 4)
    out.paragraph(
        f"This agreement is made between {contract.client} as the client and {contract.supplier} as the supplier."
    )
    for section in contract.sections:
        number = numbers["section:" + section.name] + ("." if layout.dot else "")
        out.paragraph(section.heading, number, bold=True)
        for clause in section.clauses:
            out.paragraph(contract.text_of(clause, numbers), numbers[clause.name])
    for name, lines in [("Schedule A", contract.schedule_a), ("Schedule B", contract.schedule_b)]:
        out.paragraph(name, bold=True)
        for text in lines:
            out.paragraph(text.replace("{n:", "").split("|")[0] + text.split("}")[-1] if "{n:" in text else text)
    out.paragraph(f"Signed for {contract.client} and for {contract.supplier}.")
    out.finish()
