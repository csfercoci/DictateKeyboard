#!/usr/bin/env python3
"""Count the Romanian context tables on news, Wikipedia and ro-stories together.

Stories carry the conversational register the news lacks: dialogue, short
sentences, everyday words. count_ngrams has no weights, so the stories runs file
is written with --repeat (see ro_stories_runs.py) and given here beside the two
Leipzig clean runs.

    python ro_count_ngrams.py --stories-repeat 8
"""
import argparse
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from ngramcount import count_ngrams, write_table

CORPORA = os.path.join(HERE, "dist", "corpora")
NEWS = os.path.join(CORPORA, "ron_news_2024_1M-all.clean.runs")
WIKI = os.path.join(CORPORA, "ron_wikipedia_2021_1M-train.clean.runs")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--stories-repeat", type=int, default=8)
    ap.add_argument("--bigrams", type=int, default=150_000)
    ap.add_argument("--trigrams", type=int, default=100_000)
    ap.add_argument("--out", default=os.path.join(HERE, "dist", "clean"))
    a = ap.parse_args()

    stories = os.path.join(CORPORA, "ro-stories", f"ro_stories.x{a.stories_repeat}.runs")
    wikisource = os.path.normpath(os.path.join(
        HERE, "..", "..", "..", "romana-ngram-lab", "data", "wikisource", "ro_wikisource.runs"))
    biblia = os.path.normpath(os.path.join(
        HERE, "..", "..", "..", "romana-ngram-lab", "data", "biblia", "ro_biblia_fidela.runs"))
    from ro_normalise_runs import normalise
    paths = [normalise(p) for p in (NEWS, WIKI, stories, wikisource, biblia) if os.path.isfile(p)]
    for p in paths:
        sys.stderr.write(f"counting {p}\n")
    os.makedirs(a.out, exist_ok=True)

    _, bi, tri, n = count_ngrams(paths, a.bigrams, a.trigrams)
    sys.stderr.write(f"  {n} runs · {len(bi)} bi · {len(tri)} tri\n")
    for kind, counts, top in (("bigrams", bi, a.bigrams), ("trigrams", tri, a.trigrams)):
        name = f"ro_{kind}_{top // 1000}k.stories.txt"
        path = os.path.join(a.out, name)
        size, entries, sha = write_table(counts, top, path)
        sys.stderr.write(f"  wrote {path} ({size} bytes, {entries} entries)\n")
        print(f'{kind}: {size}, {sha}')


if __name__ == "__main__":
    main()
