# Release Notes

## v6.5.8 (versionCode 151)

Branch: `copilot/implementare-android-15-voice-optimization`

### Highlights
- **Romanian dictionary counted on text with its diacritics (`ro.json`, `tools/glide-dict/generate.py`, `tools/glide-dict/count_eurlex.py`)**
  - The bundled list is regenerated (82,699 words, no OpenSubtitles) from Leipzig news 2024 (whole) and Wikipedia 2021 (nine tenths) without the sentences typed without diacritics, plus the Romanian acts in force of EUR-Lex — the cleanest source measured (a word that takes a diacritic is typed bare in 0.1 % of the cases there, against 7.7 % in the news) — counted once per act and weighed a tenth, so it brings about 6,100 legal and technical words (`alineat`, `derogare`, `fitosanitar`) without moving everyday words.
  - Bare spellings the news writes sixteen times less often than their accented twin are dropped (417): `viata`, `asa`, `multi`, `pana`, `daca` and `si` are no longer words of their own, so the keyboard puts the accents back.
  - EUR-Lex is credited in the in-app data attributions (`data_attributions.txt`); `tools/glide-dict/ATTRIBUTION.md` lists the sources, the weight and the hashes.
- **Romanian context tables and dominance (`ro_bigrams.txt`, `ro_trigrams.txt`, `AccentRestoration`)**
  - The shipped bigram and trigram tables are counted on the same clean text (news 2024 + Wikipedia 2021): the text writes `o să` eight times as often as `o sa`, where the old table wrote it 3.9 times — under every safe threshold — and `o sa vad` stayed without diacritics.
  - Dominance for a silent accent swap: 4 → 5; the frequency floor for a silent restore stays at 150.
  - Held-out Wikipedia measurement (accents restored / words typed bare and rewritten / words typed correctly and rewritten): 56.7 % / 0.51 % / 0.37 % on the old list and table, 81.3 % / 0.53 % / 0.38 % now.
- **Tests**
  - `RomanianRestorationEvalTest` measures on the diacritic-clean holdout with the new list and asserts `o să`, `hai să`, `vrea să` and `văd` after `sa`.
  - `AccentRestorationTest` covers the Romanian dominance of 5 and the `minFreq(lang)` floor; `CaseMixedListTest` probes the regenerated `ro_case_mixed.txt`.
- **Version**
  - `projectVersionCode` 150 → 151, `projectVersionName` 6.5.7 → 6.5.8.

### Download
- Download the signed debug APK artifact (`app-debug-apk`) from the **Android Build** workflow run on GitHub Actions.

---

## v6.5.7 (versionCode 150)

Branch: `copilot/implementare-android-15-voice-optimization`

### Highlights
- **Romanian proper-name casing (`ro.json`, `LatinLanguageProvider`)**
  - Added canonical capitalized spellings for `Iași`, `Bacău`, `Timișoara`, `Ciucă` and `Șoșoacă`; lowercase corpus forms are not stored as ordinary Romanian words.
  - The existing dictionary-backed capitalization correction can now turn a lowercase spelling such as `timișoara` into `Timișoara` when auto-capitalization is enabled.
  - Removed the unconfirmed `navalnîi` corpus form; this release does not include the other unreviewed dictionary additions, which remain set aside for lexical review.
- **Tests**
  - Extended `RomanianPredictionTest` to assert that the lowercase proper-name forms are absent and canonical capitalized forms are present.
- **Romanian dictionary retrained without subtitle text (`ro.json`, `ro_case_mixed.txt`)**
  - Frequencies come from Leipzig news 2024 and Wikipedia 2021, plus the EUR-Lex in-force Romanian HTML dump (20 Dec 2026). OpenSubtitles is not used. `dacă` stays, `daca` does not; `Ana`, `Alba` and `America` are stored capitalized.
  - `ro_case_mixed.txt` is regenerated from that list against mid-sentence casing in the news corpus (652 words).
- **Romanian context tables counted on text with its diacritics (`ro_bigrams.txt`, `ro_trigrams.txt`, `AccentRestoration`, `tools/glide-dict/ngramcount.py`)**
  - The shipped bigram (150k) and trigram (100k) tables are counted from Leipzig news 2024 sentences. Wikipedia is used for dictionary frequencies, not for these tables.
  - Romanian dominance for a silent accent swap drops from 8 to 4, so `sa` after `o`, `vrea`, `trebuia` and `hai` can come back as `să`.
  - Held-out measurement: accents restored 56.7 % → 59.4 %, words typed bare and rewritten 0.51 % → 0.45 %, words typed correctly and rewritten 0.37 % → 0.33 %.
- **Tests**
  - `RomanianRestorationEvalTest` measures on the diacritic-clean holdout and asserts `o să`, `hai să`, `vrea să` and `văd` after `sa`.
- **Version**
  - `projectVersionCode` 149 → 150, `projectVersionName` 6.5.6 → 6.5.7.

### Download
- Download the signed debug APK artifact (`app-debug-apk`) from the **Android Build** workflow run on GitHub Actions.

---

## v6.5.6 (versionCode 149)

Branch: `copilot/implementare-android-15-voice-optimization`

### Highlights
- **Words glued by a missed space get split (`WordSplit`, `LatinLanguageProvider`)**
  - When the space press lands on `c`, `v`, `b`, `n` or `m` instead and two words run together — `facvasta` — the word is split at the stray letter into two dictionary words and offered as `fac asta`, and taken silently on Space at BALANCED and AGGRESSIVE (CAUTIOUS only offers it).
  - The three readings of a stray letter (it was the space, it starts the right word, it ends the left word) are weighed by the frequencies of both sides, so `suntbun` becomes `sunt un` and `numai` becomes `nu mai`.
  - The split wins over every spelling fix, and the glued word itself stays tappable beside it. Works for Romanian and English, both on QWERTY.
- **Romanian accents even beside English words (`RomanianAccents`, `LatinLanguageProvider`)**
  - The foreign-language guard (kept for Polish issue #190) used to block a Romanian restore whenever the bare spelling is also an English or German word: `si`, `in`, `daca`, `tau`, `il`, `isi` and about thirty more now restore to `și`, `în`, `dacă`, `tău`, `îl`, `își` even with English typing enabled alongside.
  - About a hundred words missing from the bundled dictionary (`deși`, `populație`, `același`, `șofer`, `sunteți`, `câți`, `președinte`, …) are supplied by a curated list: they restore, count as known, and stop being offered "corrections".
  - Curation keeps the safety rails: bare spellings that are Romanian words (`sa`, `ca`, `fata`) still wait for the sentence, and proper nouns (`Jack`, `New`) and English words (`is`, `cream`) are never touched.
- **Contact suggestions are e-mail-only, and tapping one inserts it (`ContactCompletion`, `ContactSuggestions`)**
  - Only `ContactsContract.CommonDataKinds.Email` rows are read from the address book. A contact's display name is used solely to find the matching address; names and phone numbers are no longer offered as suggestions.
  - The tap-time prefix check now falls back to the editor's current content whenever `getTextBeforeCursor` returns a non-null but stale/wrong answer (Chromium/WebView and several vendor input connections do this), instead of silently dropping the tap. The field check also tolerates Android replacing the `EditorInfo` object for the same field, and broken input-connection reads/writes are caught instead of taking the tap down with them.
- **Tests**
  - Added `WordSplitTest.kt`: the split at the stray letter, the frequency tiebreak, casing kept, and the rejected shapes (single-letter sides, non-stray letters, no dictionary word).
  - Added `RomanianAccentsTest.kt`: what the list restores and what it leaves alone, that it never collides with a dictionary key, and that its frequency is above the auto-commit floor.
  - Extended `ContactCompletionTest`: e-mail-only lookup contexts (phone and name-specific fields ignored), and the non-null-but-wrong `getTextBeforeCursor` fallback used before inserting a tapped address.
- **Version**
  - `projectVersionCode` 148 → 149, `projectVersionName` 6.5.5 → 6.5.6.

### Download
- Download the signed debug APK artifact (`app-debug-apk`) from the **Android Build** workflow run on GitHub Actions.

---

## v6.5.5 (versionCode 148)

Branch: `copilot/implementare-android-15-voice-optimization`

### Highlights
- **Romanian accents restored from the sentence (`AccentRestoration`, `LatinLanguageProvider`)**
  - Romanian joins Polish in `AccentRestoration.LANGS`: a word typed without diacritics gets them back from the words before it. `vreau sa`, `trebuie sa`, `pot sa`, `poate sa`, `am sa` are committed as `să`; the possessive in `mașina sa`, `casa sa`, `cartea sa` stays as typed.
  - Romanian gets its own dominance (`RO_DOMINANCE = 8`, against the Polish 64×): about one Romanian word in fifteen is written without diacritics, so even `să` after `vreau` only reaches 15×; the conjunctive contexts (12–17×) and the possessive or colloquial ones (`trebuia`, `el`, `o sa`, `nu sa`, `ca sa`: at most 7×) separate at 8.
  - A word typed with its accents is never restored or replaced in Romanian (`LEAVES_ACCENTED_ALONE`): articulated forms such as `fața`, `rezistența`, `pași`, `cântăreața`, which the dictionary does not list, were the largest source of correctly typed words being rewritten.
  - The restoring floor for Romanian drops from frequency 170 to `AccentRestoration.MIN_FREQ` (128).
  - Measured with `RomanianRestorationEvalTest` on held-out Romanian Wikipedia (1.76 M words) against the shipped dictionary and bigrams: **56.7 %** of accents left off come back (41.8 % before), 0.51 % of plain words and 0.37 % of correctly typed words rewritten — more than half of both harm columns being bare `in`/`si` in Latin phrases and foreign names, which come back as `în`/`și` as a Romanian typist meant them.
- **Autocorrect budget re-measured by word length (`AutoCommitGate`, `AutocorrectEvalTest`)**
  - Kept as it is, on evidence. One dead-centre slip costs 1.0 whatever the word's length, so BALANCED (0.30 per tap) swaps none of the three-letter whole-key slips (`fsc` for `fac`, `ler` for `let`: 0 of 58) and 776 of 1384 on words of four letters and more. Waving one slip through regardless of length was measured and refused: on three-letter words it makes 32 wrong swaps for 6 right ones, and it changes nothing on longer words. `fsc` is offered in the strip at BALANCED and swapped at AGGRESSIVE.
- **Inline autofill: duplicate and “opens the provider app” chips (`NlpInlineAutofill`, `FlorisImeService`)**
  - Audited the whole inline flow: the IME renders each suggestion it receives exactly once and replaces the list on every response, so duplicate chips come from the provider/platform response, not from our rendering.
  - Android 15/16 also answer Credential Manager credentials as `SOURCE_PLATFORM` chips next to the autofill service's chips; Android 17 can send the same credential through the regular pipeline with the provider's own style (the response ignores the IME's style for it), which is the chip that looks like it is “from Bitwarden” and taps out into the app. Added a version-gated twin filter: API < 35 keeps everything (single pipeline), API 35+ drops a platform-sourced twin when the directly-filling chip of the same kind is present, and API 37+ also drops a provider-styled twin when the same kind with our requested style is present. Pinned chips, provider-only suggestions, and different suggestion kinds are never dropped, and filtering runs before inflation so a twin never flashes on the Smartbar.
  - Every received chip is logged under `IMS_EVENTS` with `source`, `type`, `hints`, `pinned` and whether it uses the keyboard's style (`hostStyle`), so provider-side duplicates can be told apart from an IME bug.
- **Tests**
  - Added `InlineAutofillDedupTest.kt` covering the version gate (Android 11–17), platform/provider-styled twin matching, pinned and different-kind preservation, ordering, and the structural style-bundle comparison.
  - Added `RomanianRestorationEvalTest.kt`: the sentence cases against the shipped Romanian assets, and the held-out measurement with floors.
  - `AccentRestorationTest`: Romanian dominance, and the accented-typed guard for both `rival` and `restorations`.
  - `AutocorrectEvalTest`: the two populations by word length, with the default's line pinned by assertions.
  - Added `tools/glide-dict/eval_accent_restoration.py`, a stand-alone sweep of the restoration constants over a hold-out corpus.
- **Version**
  - `projectVersionCode` 147 → 148, `projectVersionName` 6.5.4 → 6.5.5.

### Download
- Download the signed debug APK artifact (`app-debug-apk`) from the **Android Build** workflow run on GitHub Actions.

---

## v6.5.4 (versionCode 147)

Branch: `copilot/implementare-android-15-voice-optimization`

### Highlights
- **Inline autofill pill UI & theme integration (`ThemeManager`, `InlineSuggestionsUi`, `FlorisImeTheme`, `FlorisImeSizing`, `lib/snygg`, `lib/color`)**
  - Fixed cold-start and theme-switch cache misses by moving `InlineSuggestionsStyleCache` into `FlorisImeTheme` (synchronous `SideEffect`) and adding a non-Composable `querySnyggStylesheet` fallback so chips match the active keyboard theme (`Dictate Deep`, `Dictate Sand`, `Dictate Glass`, `Pure Night`, high-contrast, Material You) on the very first request instead of falling back to hardcoded gray.
  - Added dedicated light/dark and high-contrast pill background drawables (`inline_autofill_chip_bg.xml`, `inline_autofill_chip_bg_dark.xml`, `inline_autofill_chip_bg_contrast.xml`, `inline_autofill_chip_bg_contrast_dark.xml`) using `BlendMode.MODULATE` (light) and `BlendMode.SRC_ATOP` (dark) so fills stay exact, borders remain crisp, and ripples render cleanly.
  - Flattened translucent chip surfaces (e.g., `Dictate Glass Clear`) against the window surface so light text remains legible on an opaque pill.
  - Balanced pill proportions and spacing: `6dp` vertical margin, `11dp` horizontal chip padding, dedicated `7dp` single-icon chip padding, `18dp` fitted icons with symmetric `6dp` gaps, `sans-serif-medium` `14sp` titles / `12.5sp` subtitles (opaque in high-contrast themes), `28dp` minimum height clamp on compact rows, vertical centering, and fixed `onGloballyPositioned` modifier ordering for accurate horizontal scroll clipping.
- **Tests**
  - Added `InlineAutofillStyleTest.kt` verifying visual resolution and fill/border math across light, dark, translucent glass, and high-contrast themes.

### Download
- Download the signed debug APK artifact (`app-debug-apk`) from the **Android Build** workflow run on GitHub Actions.

---

## v6.5.3 (versionCode 146)

Branch: `copilot/implementare-android-15-voice-optimization`

### Highlights
- **Contact suggestions & insertion fixes (`TypingScreen`, `ContactSuggestions`, `CandidatesRow`)**
  - Contact taps are no longer silently dropped when `EditorContent` metadata updates or when `getTextBeforeCursor` returns `null` (all privacy/incognito, permission, selection, and prefix checks remain enforced).
  - Ordinary lowercase NLP candidates no longer overwrite matching contact offers during deduplication (`distinctBy`).
  - `READ_CONTACTS` permission status refreshes immediately after returning from Android system settings (`ON_RESUME`) and after the permission dialog result.
- **Romanian offline dictionary cleanup (`ro.json`)**
  - Validated line-by-line with **LibreOffice `ro_RO` 3.3.10** (`hunspell -a`) and cross-checked against the bundled **Leipzig `ron_news_2024_1M`** corpus (`ro_bigrams.txt` / `ro_trigrams.txt`).
  - Removed **2,013** invalid/noisy entries (`57,631 → 55,618`):
    - **1,582** malformed/unaccented hyphenated forms and subtitle artifacts (e.g., `ș-a`, `s-ă`, `sa-ti`, `ti-am`, `să-ti`, `intr-o`, `învată-mă`, `saruta-l`, `toarna-mi`, `street-ul`, `p-ăla`, `la-l`, `oh-oh`, `mm-hmm`).
    - **429** unaccented ASCII duplicates absent from Leipzig news where the diacritic twin dominates (e.g., `sase` → `șase`, `sai` → `săi`, `masurile` → `măsurile`, `zahar` → `zahăr`, `lunga` → `lungă`, `trecuta` → `trecută`).
    - **2** upstream typos (`împuscat`, `împuscata`).
  - Fixed casing `bucurești` → **`București`**.
  - Restored 4 missing everyday Romanian words (**`poți`**, **`ușoară`**, **`liniștit`**, **`liniștită`**) — final count: **55,622** words.
  - Preserved comma-below diacritics (`ș`/`ț`), zero legacy cedillas (`ş`/`ţ`), and legitimate `d-` abbreviations (`d-l`, `d-le`, `d-na`, `d-nă`, etc.).
- **Expanded everyday Romanian phrases (`RomanianPhrases.kt`)**
  - Expanded from **29** to **67** common conversational rules (`20` clause-initial openings + `47` continuations), covering greetings, replies, scheduling, messaging, and modern DOOM orthography (`nicio`).
- **Tests**
  - Extended `RomanianPredictionTest.kt` with dictionary quality assertions and unit tests for the newly added Romanian phrases.

### Also on this branch vs. `main`
- **Soniox realtime streaming optimizations** (`9bcbddb`, `16a5dd1`) — microphone reads in up to 20 ms chunks, TCP `TCP_NODELAY` on realtime sockets, skipping unchanged hypotheses, coalescing queued previews, and first-response timing.
- **Romanian local STT model — SpeD ParakeetRo 110M** (`97bd999`, `18015b9`) — NeMo CTC support, pinned graph/weights/vocabulary verification, and required Sherpa metadata.
- **Offline Romanian prediction & completion** (`1ae07fd`, `77e187a`, `6af6e0c`, `ae590da`) — bundled `ro.json`, `ro_bigrams.txt` (150k), and `ro_trigrams.txt` (100k), background preloading, faster accent folding, typo-tolerant offline completion, and initial conversational phrase prioritization.
- **Android inline autofill improvements** (`20b550c`) — improved inline chip inflation/fallback styling and opt-in local contact suggestions.
- **Android 15 voice endpointing & Smart Turn backend** (`3156711`–`8473392`) — recognition silence/endpoint hint handling, optional no-speech-timeout extra, and Qualcomm QNN preference before NNAPI fallback.
- **GitHub Actions Android Build CI** (`10e562f`, `1f080f9`, `32e3a04`) — SDK provisioning, missing native dependency builds (sherpa-onnx, Bergamot ARM64), debug APK signing, and artifact uploads.

### Download
- Download the signed debug APK artifact (`app-debug-apk`) from the **Android Build** workflow run on GitHub Actions.
