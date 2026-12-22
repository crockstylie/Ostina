---
name: verovio-musicxml-engraving
description: >-
  Offline Verovio WASM engraving inside an isolated Android WebView, pure Kotlin
  MusicXML and MuseScore (.mscz/.mscx v3 & v4) parsers, organological
  transposition, and note-accurate cursor synchronization. Activate before
  editing domain parsers, serializers, transposers, VerovioViewportEngine,
  index.html, or WebViewAssetLoader code.
---

# Verovio Offline Engraving & MusicXML / MuseScore Domain

Apply these invariants whenever touching `domain/parser/`, `domain/music/`, `VerovioViewportEngine`, `VerovioScoreHostView`, or `assets/verovio/index.html`.

## 1. Strict Isolation & 100% Offline Guarantees

- **Pure Kotlin `domain/`:** Zero `android.*`, `androidx.*`, `WebView`, or Verovio imports in `domain/`. Every parser, serializer, transposer, and tessitura analyzer must run cleanly under `./gradlew :app:testDebugUnitTest`.
- **Confined `WebView`:** Confine the `WebView` strictly inside `VerovioViewportEngine` + a single `AndroidView` composable (`VerovioScoreHostView`) behind `ScoreViewportEngine`. Never leak `WebView` references to ViewModels or other screens.
- **Zero network / zero CDN:** Serve `assets/verovio/` (including `verovio-toolkit-wasm.js`) exclusively through `androidx.webkit.WebViewAssetLoader` with `settings.blockNetworkLoads = true` and zero `INTERNET` permission.
- **Zero WebAudio:** Never synthesize or play audio in JavaScript/WebAudio inside the `WebView`. The `WebView` handles SVG engraving, CSS theming, cursor rendering, and measure hit-testing only.
- **R8 protection:** Keep `@android.webkit.JavascriptInterface` methods in `app/src/main/keepRules/rules.keep`.

## 2. Single Source of Truth & Note-to-Note Cursor Synchronization

- **Unified Verovio output:** Generate the SVG pages, `renderToMIDI()`, and `renderToTimemap({ includeMeasures: true, includeRests: true })` from the **same** loaded Verovio instance so repeats, voltas, and tempo changes share the exact same timeline.
- **Note-anchored X positioning (never linear measure interpolation):** Musical engraving spacing is non-linear in time (a whole note does not span 16× the width of a 16th note).
  - Map each timemap entry's `tstamp` (ms) to the exact SVG X coordinate of its active note/rest elements (`on: [...]` IDs), using the parent measure/system bounding box only for `y` and `height`.
  - Interpolate smoothly between consecutive timemap entries `(i, i+1)` only when they belong to the same page and system; snap cleanly across system breaks, page turns, and repeat jumps.
- **Scroll-independent coordinates:** Store element bounds relative to their page container (not viewport `getBoundingClientRect()` alone), so scroll position and progressive pagination never skew cursor coordinates.
- **Zero 120 Hz bridge spam:**
  - Never call `webView.evaluateJavascript(...)` at 120 fps or trigger 120 Hz Compose recompositions.
  - Throttle Kotlin -> JS cursor updates to 30–60 Hz max (only when `|deltaMs| >= 16ms` and `isPlaying == true`; **0 FPS when paused**).
  - Move the cursor overlay exclusively via GPU-composited `transform: translate3d(x, y, 0)` (zero layout reflow).
- **Sync verification (`OstinatiSyncDiag`):** When diagnosing sync, log at 1 Hz: `audioTimeMs`, `midiDurationMs`, `timemapDurationMs`, `matchedEntryIndex`, `measureId`, `cursorX/Y`. Confirm `midiDurationMs` and `timemapDurationMs` match on the same scale.

## 3. Progressive SVG Pagination & Instant CSS Theming

- **Windowed pagination:** Never inject 20+ full SVG pages into the DOM simultaneously or use giant artificial page heights (`60000`). Use realistic page dimensions with pre-sized page placeholders and progressive rendering (`IntersectionObserver` + cursor look-ahead window).
- **Zero-flash CSS theming:** Keep WebView background transparent and switch Paper (`#FAFBF8`) <-> Night Obsidian (`#0B0D10`) purely by toggling a CSS class on the document root — never re-parse MusicXML or regenerate MIDI on theme change.
- **Stable Compose `AndroidView` updates:** Guard `loadMusicXml(...)` with an explicit `renderKey` (hash of transposed XML + zoom) so unrelated Compose recompositions never re-engrave the score.

## 4. Pure Kotlin MusicXML & MuseScore (`.mscz`/`.mscx`) Invariants

- **Tick resolution:** Use `DIVISIONS = 480` in `MuseScoreParser` and `MusicXmlSerializer` (exact integer division for 32nd/64th notes, dotted rhythms, triplets, and quintuplets).
- **Mandatory `<backup>` in polyphony:** When serializing a measure with multiple voices or staves to MusicXML, always emit `<backup><duration>...</duration></backup>` before each subsequent voice; omitting it elongates measures and breaks Verovio synchronization.
- **Stateful MusicXML attributes:** Propagate `<divisions>`, `<key>`, `<time>`, and per-staff `<clef>` across measures that omit `<attributes>`. Support both `score-partwise` and `score-timewise`, `<staves>`/`<staff>`, `<backup>`/`<forward>`, `<unpitched>`, `<grace/>`, `<time-modification>`, and `<sound tempo="..."/>`.
- **MuseScore 3 & 4 compatibility (`MuseScoreParser`):**
  - Handle both MS3 (`<KeySig><accidental>`) and MS4 (`<KeySig><concertKey>`), `<VBox><Text>` title fallback, multi-staff `<Part>`, `<Spanner type="Tie">`, `<Tuplet>`, pickup/anacrusis measures (`len="..."`), and `<RehearsalMark>`.
  - Convert MuseScore `<Tempo><tempo>` (quarter notes per second) via `BPM = round(tempo * 60.0)`.
  - Map Tonal Pitch Class `<tpc>` (`-1..33`) to exact `(step, alter)` and compute octave via:
    `octave = floorDiv(midiPitch - alter - naturalSemitone(step), 12) - 1` (verify boundary cases `B#3 = MIDI 60`, `Cb4 = MIDI 59`).
  - Skip MIDI channel 10 (percussion) when auto-assigning melodic channels.
  - Record unsupported notation as non-blocking `ImportWarning` rather than throwing.
- **Safe archive extraction (`.mxl`, `.mscz`, `.ostinati`):** Always enforce Zip Slip protection (`targetFile.canonicalPath.startsWith(targetDir.canonicalPath)`) and a strict uncompressed size cap.

## 5. Lossless Transposition & Organology

- **Dual chromatic + diatonic offsets:** Transpose using both `deltaSemitones` and `deltaDiatonic` so intervals keep correct spelling (e.g., major 2nd = `+2` semitones / `+1` diatonic step, never a diminished 3rd).
- **Enharmonic key normalization:** Wrap target key signature fifths into `[-6, +6]` (adding/subtracting `12` fifths and adjusting diatonic step by `±1`, e.g., B major `+5` + `+2` semitones -> Db major `-5`, not C# major `+7`).
- **Preserve engraving richness:** When transposing MusicXML for Verovio, transform pitches, accidentals, keys, and clefs in place (or preserve slurs, ties, dynamics, lyrics, articulations, and layout directives) rather than regenerating a stripped-down XML.
- **Tessitura analysis:** Always evaluate notes in **concert pitch MIDI** against the target instrument's `comfortRangeMidi` and `extremeRangeMidi`, and compute an automatic `±8va` recommendation whenever notes fall outside comfort range.
