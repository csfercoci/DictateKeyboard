#!/usr/bin/env python3
"""Normalise the Leipzig Romanian runs to comma-below diacritics.

The news corpus writes part of its ș/ț with the old cedilla (U+015F/U+0163),
which the keyboard would never match against the comma-below letters
(U+0219/U+021B). This writes a normalised copy of each runs file, cached
beside the original as `<name>.comma.runs`, so the tables can be counted on
text that spells every word one way.

Only Romanian: in Turkish `ş`/`ţ` are letters of their own.
"""
import os
import sys
import unicodedata

CEDILLA = str.maketrans("şţŞŢ", "șțȘȚ")
EDGE = ".!?:;"


def split_sentences(line: str) -> list[str]:
    """Split a run into sentences and drop the capital of each first word.

    A capital at the start of a sentence says nothing about the word, but the
    table counts spellings: `Am să` and `am să` would be two spellings, and the
    evidence would never dominate hard enough to restore `să` after `am`, `o`
    or `hai`. Splitting on sentence end also stops a bigram from crossing one.
    Casing proper names is the dictionary's job, counted mid-sentence by
    generate.py, not the context tables'.
    """
    out, cur = [], []
    for tok in line.split():
        cur.append(tok)
        if tok.rstrip("\"'”’)»").endswith(tuple(EDGE)):
            if cur:
                out.append(cur)
            cur = []
    if cur:
        out.append(cur)
    sentences = []
    for run in out:
        if len(run) > 1 and len(run[0]) > 1:
            run[0] = run[0][0].lower() + run[0][1:]
        sentences.append(" ".join(run))
    return sentences


def normalise(path: str) -> str:
    out = path[:-5] + ".comma.runs" if path.endswith(".runs") else path + ".comma.runs"
    if os.path.isfile(out) and os.path.getmtime(out) >= os.path.getmtime(path):
        return out
    n = 0
    with open(path, encoding="utf-8") as src, open(out, "w", encoding="utf-8") as dst:
        for line in src:
            line = line.translate(CEDILLA)
            line = unicodedata.normalize("NFC", line)
            for sentence in split_sentences(line):
                n += 1
                dst.write(sentence + "\n")
    sys.stderr.write(f"  {n} runs -> {out}\n")
    return out


if __name__ == "__main__":
    for p in sys.argv[1:]:
        print(normalise(p))
