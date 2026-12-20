#!/usr/bin/env python3
"""Count the Romanian words of an EUR-Lex HTML dump, once per act.

EUR-Lex (https://eur-lex.europa.eu, the European Union's legal texts) publishes the acts in force as one
bulk zip per language (`LEG_RO_HTML_<date>_01_00.zip`: about 35 000 documents, 10 GB of HTML). It is the
cleanest Romanian text at hand — 0.1 % of the words that take a diacritic are typed bare there, against
7.7 % in the Leipzig news — but it cannot be counted the way Leipzig is counted. A large part of its
tokens is boilerplate: `aplică` alone is 4.2 million of its 177 million tokens (2.4 %, in the heading of
every line of the reporting forms), next to `afara`, `stării`, `credit`, `risc`, `expuneri`. Counted raw
and merged at an equal weight, `aplică` came out as the eighteenth most frequent word of the keyboard's
Romanian dictionary, as frequent as `să`.

So every act counts a word once: what is written down is the number of acts that use it (a document
frequency). A word repeated a hundred times in one annex then weighs what it is — one act's habit — and
the table says how widespread a word is over the 18 000 acts (35 000 documents). The acts are grouped by
their CELEX base (`L_1980213RO.01002801.doc.html` is a consolidated version of `L_1980213RO`), so an act
consolidated twenty times is still one act. `aplică` comes down from 4.2 million tokens to 13 567 acts.
generate.py merges the table with a small weight (--counts-weight): it contributes vocabulary, not
frequencies.

    python count_eurlex.py <LEG_RO_HTML_...zip> [--jobs 16]

Writes dist/corpora/eurlex_ro.json (word → number of acts, at least two) and eurlex_ro_tokens.json
(word → tokens, for measuring). The zip is 2.8 GB and is not downloaded here.
"""
from __future__ import annotations

import argparse
import html
import json
import os
import re
import sys
import zipfile
from collections import Counter
from multiprocessing import Pool

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from wordfilter import is_word  # noqa: E402

TAG_RE = re.compile(r"<[^>]+>")
SCRIPT_RE = re.compile(r"<(script|style)[\s\S]*?</\1>", re.I)
# Letters, optionally joined by an apostrophe or a hyphen; a digit ends the token (form codes, serials).
TOKEN_RE = re.compile(r"[^\W\d_]+(?:['’-][^\W\d_]+)*", re.UNICODE)
CEDILLA = str.maketrans("şţŞŢ", "șțȘȚ")

_zip = None
_zip_path = None


def text_of(raw: bytes) -> str:
    s = raw.decode("utf-8", "replace")
    s = SCRIPT_RE.sub(" ", s)
    s = TAG_RE.sub(" ", s)
    return html.unescape(s)


def _open(path: str) -> None:
    """Pool initializer: a spawned worker starts with nothing of the parent's, the zip's name included."""
    global _zip_path, _zip
    _zip_path = path
    _zip = zipfile.ZipFile(path)


def count(name: str) -> tuple:
    """(the act's CELEX base, its words, how often each is written, the size of its text)."""
    with _zip.open(name) as f:
        text = text_of(f.read()).translate(CEDILLA)
    counts: Counter = Counter()
    for m in TOKEN_RE.finditer(text):
        w = m.group(0).lower()
        if is_word(w):
            counts[w] += 1
    return name.rsplit("/", 1)[-1].split(".", 1)[0], counts, len(text)


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("zip", nargs="?", default=os.environ.get("EURLEX_ZIP", ""),
                    help="the EUR-Lex bulk zip (default: $EURLEX_ZIP)")
    ap.add_argument("--out", default=os.path.join(HERE, "dist", "corpora", "eurlex_ro.json"))
    ap.add_argument("--tokens", default=os.path.join(HERE, "dist", "corpora", "eurlex_ro_tokens.json"))
    ap.add_argument("--jobs", type=int, default=min(16, os.cpu_count() or 1))
    args = ap.parse_args()
    if not args.zip or not os.path.isfile(args.zip):
        raise SystemExit(f"missing zip: {args.zip or '$EURLEX_ZIP'}")

    with zipfile.ZipFile(args.zip) as zf:
        # The largest first: one consolidated act is 440 MB, and it should not be the last to start.
        names = sorted((i for i in zf.infolist() if i.filename.lower().endswith(".html")),
                       key=lambda i: -i.file_size)
    sys.stderr.write(f"{len(names)} documents in {os.path.basename(args.zip)}\n")

    acts: dict[str, set] = {}
    tokens: Counter = Counter()
    chars = seen = 0
    with Pool(args.jobs, _open, (args.zip,)) as pool:
        for i, (base, counts, size) in enumerate(pool.imap_unordered(count, [n.filename for n in names]), 1):
            acts.setdefault(base, set()).update(counts)
            tokens.update(counts)
            chars += size
            seen += sum(counts.values())
            if i % 4000 == 0:
                sys.stderr.write(f"  {i}/{len(names)} documents, {len(acts)} acts, {len(tokens)} words\n")

    per_act: Counter = Counter()
    for words in acts.values():
        per_act.update(words)
    kept = dict(sorted(((w, n) for w, n in per_act.items() if n >= 2), key=lambda kv: (-kv[1], kv[0])))
    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    with open(args.out, "w", encoding="utf-8") as f:
        json.dump(kept, f, ensure_ascii=False, separators=(",", ":"))
    with open(args.tokens, "w", encoding="utf-8") as f:
        json.dump({w: c for w, c in tokens.items() if c >= 2}, f, ensure_ascii=False,
                  separators=(",", ":"))
    sys.stderr.write(
        f"wrote {args.out}: {len(kept)} words in at least two of {len(acts)} acts "
        f"({seen / max(len(acts), 1):.0f} tokens an act, {chars / 1e9:.2f} G chars of text)\n"
    )
    for w in ("dacă", "daca", "și", "si", "să", "sa", "văd", "vad", "aplică", "articolul"):
        sys.stderr.write(f"  {w}: {kept.get(w, 0)} acts, {tokens.get(w, 0)} tokens\n")


if __name__ == "__main__":
    main()
