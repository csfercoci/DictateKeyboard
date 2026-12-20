#!/usr/bin/env python3
"""Measuring stand for a word list's ranking: where does the keyboard put the word being typed?

Reads a dictionary exactly as the app does (word → frequency, 128 to 255) and replays three typings on
a text for every word that does not start its run:

  - two letters typed, then three: the word's place among the words that start with them, in the order
    of the prefix walk (frequency, then alphabetically) — MRR@8 and the share in the first three;
  - the word typed without its diacritics (DictFold.foldKey for Romanian): its place among the words
    that fold onto the same letters — the first suggestion and the first three;
  - and how much of the text the list covers at all.

It is what chose the weight of the EUR-Lex table in the Romanian dictionary (generate.py
--counts-weight), with one list built per weight:

    python eval_word_rank.py --dict dist/clean/eurlex/top110000/w0/ro.json \
        --dict dist/clean/eurlex/top110000/w0.1/ro.json \
        --text dist/corpora/ron_wikipedia_2021_1M-holdout.clean.runs --every 2 \
        --text dist/corpora/ron_news_2024_1M-all.clean.runs --every 8 \
        --text <a directory of EUR-Lex acts as text>

Measured 2026-12-20 (82 698 words at 0.1 against 79 534 without EUR-Lex): the two everyday texts did
not change — words outside the list 6.54 % and 6.33 % either way, the first suggestion among words typed
bare 90.4 % and 85.4 % — while on the EUR-Lex text the words outside the list fell from 4.76 % to
3.93 %. From 0.15 on the everyday texts lose (6.35 %, then 6.36 %), and 0.1 was shipped.

A `.runs` file is read as it is; a text file, or a directory of them, is cut at sentence ends first.
"""
from __future__ import annotations

import argparse
import json
import os
import re
import sys
import unicodedata
from pathlib import Path

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from count_eurlex import CEDILLA, TOKEN_RE  # noqa: E402
from wordfilter import is_word  # noqa: E402

SENTENCE_END = re.compile(r"[.!?;\n]+")
TOP = 8


def fold(word: str) -> str:
    """DictFold.foldKey for Romanian: the marks Unicode can take off, removed (`ș` and `ț` stay)."""
    decomposed = unicodedata.normalize("NFD", word)
    return "".join(ch for ch in decomposed if unicodedata.category(ch) != "Mn").lower()


def runs_of(path: Path, every: int):
    """Yield the runs of a text: a Leipzig `.runs` file as it is, a text cut at sentence ends."""
    if path.suffix == ".runs":
        with path.open(encoding="utf-8") as f:
            for i, line in enumerate(f):
                if i % every == 0:
                    run = [w for w in line.split() if is_word(w)]
                    if run:
                        yield run
        return
    files = sorted(path.glob("*.txt")) if path.is_dir() else [path]
    for i, file in enumerate(files):
        if i % every:
            continue
        text = file.read_text(encoding="utf-8", errors="replace").translate(CEDILLA).lower()
        for chunk in SENTENCE_END.split(text):
            run = [w for w in TOKEN_RE.findall(chunk) if is_word(w)]
            if len(run) > 1:
                yield run


class WordList:
    def __init__(self, path: Path):
        with path.open(encoding="utf-8") as f:
            data = json.load(f)
        best: dict[str, int] = {}
        for word, value in data.items():
            best[word.lower()] = max(best.get(word.lower(), 0), value)
        self.size = len(data)
        self.words = best
        self.two = self._ranks(best, lambda w: w[:2])
        self.three = self._ranks(best, lambda w: w[:3])
        self.bare = self._ranks(best, fold)

    @staticmethod
    def _ranks(best: dict, group) -> dict:
        keys: dict[str, list] = {}
        for word in best:
            keys.setdefault(group(word), []).append(word)
        out = {}
        for key, words in keys.items():
            words.sort(key=lambda w: (-best[w], w))
            out[key] = {w: r for r, w in enumerate(words, 1)}
        return out


def score(lst: WordList, runs) -> dict:
    def rr(rank: int) -> float:
        return 1.0 / rank if rank <= TOP else 0.0

    n = oov = n2 = n3 = nb = 0
    m2 = t2 = m3 = t3 = b1 = b3 = 0.0
    for run in runs:
        for word in run[1:]:
            n += 1
            oov += word not in lst.words
            if len(word) >= 2:
                rank = lst.two.get(word[:2], {}).get(word)
                n2 += 1
                if rank:
                    m2 += rr(rank)
                    t2 += rank <= 3
            if len(word) >= 3:
                rank = lst.three.get(word[:3], {}).get(word)
                n3 += 1
                if rank:
                    m3 += rr(rank)
                    t3 += rank <= 3
            if fold(word) != word:
                rank = lst.bare.get(fold(word), {}).get(word)
                nb += 1
                if rank:
                    b1 += rank == 1
                    b3 += rank <= 3
    pct = lambda part, whole: 100.0 * part / max(whole, 1)  # noqa: E731
    return {
        "words": n, "oov": pct(oov, n),
        "mrr2": pct(m2, n2), "top3_2": pct(t2, n2),
        "mrr3": pct(m3, n3), "top3_3": pct(t3, n3),
        "bare1": pct(b1, nb), "bare3": pct(b3, nb), "bare_n": nb,
    }


def main() -> None:
    dicts: list[Path] = []
    texts: list[tuple[Path, int]] = []  # a text and how many of its runs are taken (one in so many)
    argv = sys.argv[1:]
    i = 0
    while i < len(argv):
        if argv[i] == "--dict" and i + 1 < len(argv):
            dicts.append(Path(argv[i + 1]))
            i += 2
        elif argv[i] == "--text" and i + 1 < len(argv):
            texts.append((Path(argv[i + 1]), 1))
            i += 2
        elif argv[i] == "--every" and i + 1 < len(argv) and texts:
            texts[-1] = (texts[-1][0], max(1, int(argv[i + 1])))
            i += 2
        else:
            raise SystemExit(__doc__)
    if not dicts or not texts:
        raise SystemExit(__doc__)
    runs_of_texts = [(path, list(runs_of(path, every))) for path, every in texts]
    lists = [(d, WordList(d)) for d in dicts]

    print(f"{'list':<16} {'text':<34} {'words':>7} {'oov %':>6} "
          f"{'2ltr MRR':>8} {'top3':>6} {'3ltr MRR':>8} {'top3':>6} {'bare 1st':>8} {'top3':>6}")
    for path, runs in runs_of_texts:
        for d, lst in lists:
            s = score(lst, runs)
            name = d.parent.name if str(d.parent) != "." else "list"
            print(f"{name[:16]:<16} {path.name[:34]:<34} {lst.size:>7} {s['oov']:>6.2f} "
                  f"{s['mrr2']:>8.2f} {s['top3_2']:>6.2f} {s['mrr3']:>8.2f} {s['top3_3']:>6.2f} "
                  f"{s['bare1']:>8.2f} {s['bare3']:>6.2f}")
    for path, runs in runs_of_texts:
        n = sum(len(run) - 1 for run in runs)
        print(f"  {path.name}: {len(runs)} runs, {n} words scored")


if __name__ == "__main__":
    main()
