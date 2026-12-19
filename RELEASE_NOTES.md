# Release Notes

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
