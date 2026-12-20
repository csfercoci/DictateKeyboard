#!/usr/bin/env python3
"""Measuring stand for accent restoration against held-out text.

Mirrors the decisions the keyboard makes for a folding language: the dictionary's spellings per
fold key (DictFold.foldKey), the folded bigram table's evidence of how the corpus spelled the word
after the previous one (NgramIndex.spellingOf), AccentRestoration's rival/restorations rules, and
the frequency floor for a silent swap. Everything here is a faithful copy of the Kotlin code in
app/src/main/kotlin/dev/patrickgold/florisboard/ime/nlp/latin/ — when that changes, this must too.
The arbiter is PolishRestorationEvalTest / RomanianRestorationEvalTest, which call the real code;
this script exists to sweep the constants (DOMINANCE, MIN_COUNT, floor) before they are chosen,
the way the #295 gate was tuned.

Usage (from tools/glide-dict, after downloading a Leipzig holdout package):

    python3 -c "import ngramcount; ngramcount.runs_path('ron_wikipedia_2021_1M', 'dist/corpora', 'holdout', 'ro')"
    python3 eval_accent_restoration.py --lang ro \
        --dict ../../app/src/main/assets/ime/dict/ro.json \
        --bigrams ../../app/src/main/assets/ime/dict/ro_bigrams.txt \
        --holdout dist/corpora/ron_wikipedia_2021_1M-holdout.clean.runs

The `'ro'` argument leaves out the sentences typed without diacritics, as the shipped table's count did.
"""

import argparse
import json
import unicodedata
from collections import Counter
from pathlib import Path

# AutoCommitGate.MIN_FREQ — the floor everywhere outside AccentRestoration.LANGS.
GATE_MIN_FREQ = 170


def fold(lang: str, word: str) -> str:
    """DictFold.foldKey for the accent-folding languages (ro: stripAccents, pl: foldAccents)."""
    decomposed = unicodedata.normalize("NFD", word)
    out = "".join(ch for ch in decomposed if unicodedata.category(ch) != "Mn").lower()
    if lang == "pl":
        out = out.replace("œ", "oe").replace("æ", "ae").replace("ł", "l")
    return out


def is_accented(ch: str) -> bool:
    """AccentRestoration.isAccented: folding the letter changes it."""
    return fold("pl", ch) != ch.lower()


def keeps_typed_accents(typed: str, form: str) -> bool:
    """AccentRestoration.keepsTypedAccents."""
    accented = [i for i, ch in enumerate(typed) if is_accented(ch)]
    if not accented:
        return True
    if len(typed) != len(form):
        return False
    return all(typed[i].lower() == form[i].lower() for i in accented)


class Bigrams:
    """NgramIndex.parse over a `raw key\\tcount` table, folding every key, merging collisions,
    keeping per entry the corpus spelling of the last word from its commonest line."""

    def __init__(self, path: Path, lang: str):
        self.counts = Counter()
        self.spelling = {}
        self.spelling_count = {}
        with path.open(encoding="utf-8") as f:
            for line in f:
                line = line.rstrip("\n")
                tab = line.find("\t")
                if tab <= 0:
                    continue
                try:
                    count = int(line[tab + 1:])
                except ValueError:
                    continue
                raw = line[:tab]
                key = fold(lang, raw)
                if not key:
                    continue
                self.counts[key] += count
                word = raw[raw.rfind(" ") + 1:]
                if count > self.spelling_count.get(key, -1):
                    self.spelling[key] = word
                    self.spelling_count[key] = count

    def evidence(self, key: str):
        """AccentRestoration.Evidence for a folded `prev key`, or None."""
        if key not in self.counts:
            return None
        return self.spelling[key], self.spelling_count[key], self.counts[key]


class Restoration:
    """The provider's restoration decision, with the constants left free for the sweep."""

    def __init__(self, lang: str, dict_path: Path, bigrams: Bigrams):
        self.lang = lang
        with dict_path.open(encoding="utf-8") as f:
            data = json.load(f)
        self.freq = data
        self.forms = {}
        for word in data:
            self.forms.setdefault(fold(lang, word), []).append(word)
        for lst in self.forms.values():
            lst.sort(key=lambda w: data[w], reverse=True)
        self.bigrams = bigrams

    def preferred(self, forms, evidence):
        spelling, _, _ = evidence
        for form in forms:
            if form.lower() == spelling.lower():
                return form
        return None

    def committed(self, typed: str, prev, floor: int, dominance: int, min_count: int, sentence: bool):
        """What Space commits for `typed` after the folded word `prev` (PolishRestorationEvalTest), and
        which rule decided: "rival" (a correct word replaced), "restoration" (a spelling the language
        does not have) or "" (nothing)."""
        key = fold(self.lang, typed)
        spellings = self.forms.get(key)
        if not spellings:
            return typed, ""
        evidence = None
        if prev is not None and sentence:
            evidence = self.bigrams.evidence(f"{prev} {key}")
        typed_is_form = any(s.lower() == typed.lower() for s in spellings)
        if typed_is_form:
            # AccentRestoration.rival
            if evidence is None:
                return typed, ""
            preferred = self.preferred(spellings, evidence)
            if preferred is None or preferred.lower() == typed.lower() or not keeps_typed_accents(typed, preferred):
                return typed, ""
            # A word that arrived with accents is left to its author (fața is the face with its article).
            if any(is_accented(ch) for ch in typed):
                return typed, ""
            spelling, count, total = evidence
            may_replace = count >= min_count and count >= dominance * max(1, total - count)
            if may_replace and self.freq.get(preferred, 0) >= GATE_MIN_FREQ:
                return preferred, "rival"
            return typed, ""
        # A word that arrived with accents is left to its author here as well: the forms under its fold
        # key differ from it only by an accent it did not type (fața against față), and that is a word
        # the dictionary lacks, not an accent left off.
        if any(is_accented(ch) for ch in typed):
            return typed, ""
        # AccentRestoration.restorations, then the floor.
        kept = [f for f in spellings if keeps_typed_accents(typed, f)]
        preferred = self.preferred(kept, evidence) if evidence else None
        first = preferred if preferred else (kept[0] if kept else None)
        if first is None:
            return typed, ""
        if self.freq.get(first, 0) >= floor:
            return first, "restoration"
        return typed, ""


def measure(restoration: Restoration, runs, floor: int, dominance: int, min_count: int, sentence: bool = True):
    restored = bare_harm = plain = correct_harm = tokens = 0
    missed, harms, correct_harms, restored_words = Counter(), Counter(), Counter(), Counter()
    # Rival swaps by context: what the previous word made of `sa`, `ca`, … — the gains and the harms.
    context_restored, context_harm = Counter(), Counter()
    for run in runs:
        prev = None
        for token in run:
            if not token.isalpha():
                prev = None
                continue
            bare = fold(restoration.lang, token)
            fix, path = restoration.committed(bare, prev, floor, dominance, min_count, sentence)
            fix = fix.lower()
            if bare != token:
                if fix == token:
                    restored += 1
                    restored_words[f"{bare}→{token}"] += 1
                    if path == "rival":
                        context_restored[(prev, f"{bare}→{token}")] += 1
                else:
                    missed[f"{bare}→{token}"] += 1
            else:
                plain += 1
                if fix != token:
                    bare_harm += 1
                    harms[f"{token}→{fix}"] += 1
                    if path == "rival":
                        context_harm[(prev, f"{token}→{fix}")] += 1
            tokens += 1
            kept = restoration.committed(token, prev, floor, dominance, min_count, sentence)[0].lower()
            if kept != token:
                correct_harm += 1
                correct_harms[f"{token}→{kept}"] += 1
            prev = bare
    return {
        "restored": restored / max(1, restored + sum(missed.values())),
        "bare_harm": bare_harm / max(1, plain),
        "correct_harm": correct_harm / max(1, tokens),
        "missed": missed,
        "harms": harms,
        "correct_harms": correct_harms,
        "restored_words": restored_words,
        "context_restored": context_restored,
        "context_harm": context_harm,
    }


def top(counter: Counter, n: int) -> str:
    return ", ".join(f"{k} ({v})" for k, v in counter.most_common(n))


def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--lang", required=True)
    ap.add_argument("--dict", required=True)
    ap.add_argument("--bigrams", required=True)
    ap.add_argument("--holdout", required=True)
    ap.add_argument("--floors", default="128,150,160,170")
    ap.add_argument("--dominance", default="32,64,128")
    ap.add_argument("--min-count", default="30,50")
    ap.add_argument("--detail", default="128,64,50", help="floor,dominance,min_count for the detail view")
    ap.add_argument(
        "--probe",
        default="vreau,trebuie,pot,nu,mașina,casa,sunt,e,trebuia,putea,o,sa,ziua,lui,el,ea,pe,ca",
        help="previous words to probe before `sa`, `si`, `ca`",
    )
    ap.add_argument("--contexts", type=int, default=30, help="rival-swap contexts to list in the detail view")
    args = ap.parse_args()

    runs = [line.split(" ") for line in Path(args.holdout).read_text(encoding="utf-8").splitlines() if line]
    bigrams = Bigrams(Path(args.bigrams), args.lang)
    restoration = Restoration(args.lang, Path(args.dict), bigrams)
    print(f"{len(runs)} runs, {sum(len(r) for r in runs)} tokens, {len(restoration.forms)} fold keys, {bigrams.counts and len(bigrams.counts)} bigram keys")

    # Sanity probes: what the sentence evidence says in the shipped table itself.
    for prev in args.probe.split(","):
        for typed in ("sa", "si", "ca"):
            ev = bigrams.evidence(f"{fold(args.lang, prev)} {fold(args.lang, typed)}")
            if ev:
                spelling, count, total = ev
                others = total - count
                ratio = count / max(1, others)
                print(f"  '{prev} {typed}': corpus wrote '{spelling}' {count}/{total} times  ({ratio:.1f}x every other spelling together)")

    floors = [int(x) for x in args.floors.split(",")]
    dominances = [int(x) for x in args.dominance.split(",")]
    min_counts = [int(x) for x in args.min_count.split(",")]

    print()
    print(f"{'floor':>6} {'dominance':>10} {'min_count':>10} {'restored':>9} {'bare harm':>10} {'correct harm':>13}")
    for floor in floors:
        for dominance in dominances:
            for min_count in min_counts:
                r = measure(restoration, runs, floor, dominance, min_count)
                print(
                    f"{floor:>6} {dominance:>10} {min_count:>10} {100 * r['restored']:>8.2f}% "
                    f"{100 * r['bare_harm']:>9.4f}% {100 * r['correct_harm']:>12.4f}%"
                )

    # The detailed view for one setting: who is restored, who is missed, who is harmed.
    shipped_floor, shipped_dom, shipped_mc = (int(x) for x in args.detail.split(","))
    r = measure(restoration, runs, shipped_floor, shipped_dom, shipped_mc)
    print()
    print(f"=== detail at floor={shipped_floor} dominance={shipped_dom} min_count={shipped_mc} ===")
    print("  restored:      " + top(r["restored_words"], 20))
    print("  missed:        " + top(r["missed"], 20))
    print("  bare harm:     " + top(r["harms"], 20))
    print("  correct harm:  " + top(r["correct_harms"], 20))
    blind = measure(restoration, runs, shipped_floor, shipped_dom, shipped_mc, sentence=False)
    print(f"  no sentence:   restored {100 * blind['restored']:.2f}%  bare harm {100 * blind['bare_harm']:.4f}%  correct harm {100 * blind['correct_harm']:.4f}%")

    # Where the previous word overrode a correct word: every context with its harms and, next to it,
    # the times the same context was right (the corpus wrote the accented spelling).
    others = Counter()
    for (prev, swap), n in r["context_restored"].items():
        others[(prev, swap)] += n
    print()
    print(f"  rival swaps by context, harms (correct bare words rewritten) — restored in the same context:")
    for (prev, swap), n in r["context_harm"].most_common(args.contexts):
        print(f"    {(prev or '—') + ' ' + swap:<34} harm {n:>5}   right {others.get((prev, swap), 0):>5}")
    print("  … and the contexts the rule is for:")
    for (prev, swap), n in r["context_restored"].most_common(args.contexts):
        print(f"    {(prev or '—') + ' ' + swap:<34} right {n:>5}   harm {r['context_harm'].get((prev, swap), 0):>5}")


if __name__ == "__main__":
    main()
