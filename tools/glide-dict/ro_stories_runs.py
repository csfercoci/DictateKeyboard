#!/usr/bin/env python3
"""Turn the ro-stories CSV (HuggingFace readerbench/ro-stories) into a runs file.

The corpus is typed with the old cedilla diacritics (ş/ţ), so it is normalised to
comma-below before counting. Each CSV paragraph becomes one run. `--repeat` writes
the paragraphs [repeat] times, which is how the table below gives the stories a
chosen weight next to the Leipzig corpora — count_ngrams has no weights of its own.
"""
import argparse
import csv
import io
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
CEDILLA = str.maketrans("şţŞŢ", "șțȘȚ")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("csv")
    ap.add_argument("--out", required=True)
    ap.add_argument("--repeat", type=int, default=1)
    a = ap.parse_args()

    rows = list(csv.DictReader(io.open(a.csv, encoding="utf-8-sig")))
    words = 0
    with open(a.out, "w", encoding="utf-8") as out:
        for _ in range(a.repeat):
            for r in rows:
                text = r["paragraph"].translate(CEDILLA)
                run = text.split()
                if not run:
                    continue
                out.write(" ".join(run) + "\n")
                words += len(run)
    sys.stderr.write(f"{len(rows)} paragraphs x{a.repeat}: {words} words -> {a.out}\n")


if __name__ == "__main__":
    main()
