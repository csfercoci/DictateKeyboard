#!/usr/bin/env python3
"""One-off: extract the curated Romanian lexicon from Kotlin into text assets.

Reads RomanianAccents.kt, RomanianWordGender.kt and RomanianPhrases.kt and writes
ime/dict/ro_accents.txt, ro_gender.txt and ro_phrases.txt. Run from the repo root:

    python tools/glide-dict/ro_lexicon_export.py
"""
from __future__ import annotations

import os
import re

HERE = os.path.dirname(os.path.abspath(__file__))
KOTLIN = os.path.normpath(os.path.join(HERE, "..", "..", "app", "src", "main", "kotlin",
                                       "dev", "patrickgold", "florisboard", "ime", "nlp", "latin"))
ASSETS = os.path.normpath(os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "ime", "dict"))

PAIR = re.compile(r'"([^"]+)"\s+to\s+(.+?)\s*,\s*$')
GENERIC = re.compile(r'"([^"]+)"\s+to\s+listOf\(([^)]*)\)')
LIST_ITEM = re.compile(r'"([^"]+)"')
GEN = re.compile(r'Gender\.(\w+)')


def read(name: str) -> str:
    with open(os.path.join(KOTLIN, name), encoding="utf-8") as f:
        return f.read()


def accents() -> list[tuple[str, str]]:
    src = read("RomanianAccents.kt")
    body = src.split("internal val SPELLINGS")[1].split("private val TARGETS")[0]
    out = []
    for line in body.splitlines():
        m = PAIR.search(line)
        if m:
            value = m.group(2).strip()
            if value.startswith('"'):
                out.append((m.group(1), value.strip('"')))
    return out


def gender() -> tuple[list[tuple[str, str]], list[tuple[str, str]]]:
    src = read("RomanianWordGender.kt")
    nouns = []
    body = src.split("private val nouns = mapOf(")[1].split(").mapKeys")[0]
    for line in body.splitlines():
        m = PAIR.search(line)
        if m:
            g = GEN.search(m.group(2))
            if g:
                nouns.append((m.group(1), g.group(1)))
    pairs = []
    fem = LIST_ITEM.findall(src.split("private val feminineAdjectives = listOf(")[1].split(")")[0])
    masc = LIST_ITEM.findall(src.split("private val masculineAdjectives = listOf(")[1].split(")")[0])
    pairs = list(zip(fem, masc))
    return nouns, pairs


def phrases() -> tuple[list[tuple[str, list[str]]], list[tuple[str, list[str]]]]:
    src = read("RomanianPhrases.kt")
    def section(name: str) -> list[tuple[str, list[str]]]:
        body = src.split(f"private val {name} = phrases(")[1].split("\n    )")[0]
        out = []
        for line in body.splitlines():
            m = GENERIC.search(line)
            if m:
                out.append((m.group(1), LIST_ITEM.findall(m.group(2))))
        return out
    return section("openings"), section("continuations")


def main() -> None:
    os.makedirs(ASSETS, exist_ok=True)

    a = accents()
    with open(os.path.join(ASSETS, "ro_accents.txt"), "w", encoding="utf-8") as f:
        f.write("# Romanian accent restoration: fold key -> the spelling to restore.\n")
        f.write("# A key is never a valid Romanian word itself, and a restored form is never a proper noun.\n")
        f.write("# Format: key<TAB>spelling. Lines starting with # are comments.\n")
        for key, form in a:
            f.write(f"{key}\t{form}\n")

    nouns, adjectives = gender()
    with open(os.path.join(ASSETS, "ro_gender.txt"), "w", encoding="utf-8") as f:
        f.write("# Romanian noun gender, used to rank adjective suggestions.\n")
        f.write("# Format: noun<TAB>gender (FEMININE|MASCULINE|NEUTER), or feminine<TAB>masculine under [adjectives].\n")
        f.write("[nouns]\n")
        for word, g in nouns:
            f.write(f"{word}\t{g}\n")
        f.write("[adjectives]\n")
        for fem, masc in adjectives:
            f.write(f"{fem}\t{masc}\n")

    openings, continuations = phrases()
    with open(os.path.join(ASSETS, "ro_phrases.txt"), "w", encoding="utf-8") as f:
        f.write("# Short conversational continuations underrepresented in the news tables.\n")
        f.write("# Format: context<TAB>continuation [continuation ...]. Keys are folded like the dictionary.\n")
        f.write("[openings]\n")
        for ctx, words in openings:
            f.write(f"{ctx}\t{' '.join(words)}\n")
        f.write("[continuations]\n")
        for ctx, words in continuations:
            f.write(f"{ctx}\t{' '.join(words)}\n")

    print(f"accents {len(a)}, nouns {len(nouns)}, adjectives {len(adjectives)}, "
          f"openings {len(openings)}, continuations {len(continuations)}")


if __name__ == "__main__":
    main()
