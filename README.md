<p align="center">
  <img src="docs/assets/hero-banner.svg" alt="Recall for Android — Offline-first flashcards with FSRS-5/6, Claude Opus 5.5 AI, and AGSL Liquid Glass" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/Lemelson/recall-android/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/Lemelson/recall-android/ci.yml?label=Android%20CI&style=flat-square" alt="Android CI" /></a>
  <img src="https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.1" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(AGSL%20on%2013%2B)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Foldables-Galaxy%20Z%20Fold%20Adaptive-1F6FEB?style=flat-square" alt="Foldables Adaptive" />
  <img src="https://img.shields.io/badge/License-MIT-blue?style=flat-square" alt="MIT License" />
</p>

<p align="center">
  <strong>Also available on Apple platforms →</strong>
  <a href="https://github.com/Lemelson/recall-app"><strong>Recall for iOS (SwiftUI · iOS 26 Liquid Glass)</strong></a>
</p>

---

## Recall Across Platforms

Recall is a family of native, offline-first spaced-repetition apps with full `.recalldeck` deck interchange and matching plugin architectures:

| Platform | Repository | UI Engine | Persistence | Spaced Repetition | AI & Voice | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Android** *(this repo)* | [`Lemelson/recall-android`](https://github.com/Lemelson/recall-android) | Jetpack Compose + **AGSL Liquid Glass** + **Foldable Adaptive** | Room SQLite + Coroutines Flow | SM-2, **FSRS-5**, **FSRS-6**, Presets, Cram | **Claude API (`claude-opus-5-5`)**, OpenRouter, **Deepgram Nova-3** | Open Source (MIT) |
| **iOS** | [`Lemelson/recall-app`](https://github.com/Lemelson/recall-app) | SwiftUI + iOS 26 Liquid Glass | SwiftData | SM-2, **FSRS-5**, Presets, Cram | OpenRouter + Whisper | Open Source (MIT) |

---

## Screenshots

Captured directly from **Recall Android** running on Android 16 (API 36) with live AGSL `RuntimeShader` Liquid Glass rendering:

### Phone (Light & Dark Liquid Glass · Bilingual Serbian Study · AI & Voice Settings)

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/01_decks_light.png" width="210" alt="Decks Home (Light)" /><br /><sub><b>Decks · Light Liquid Glass</b></sub></td>
    <td align="center"><img src="docs/screenshots/02_decks_dark.png" width="210" alt="Decks Home (Dark)" /><br /><sub><b>Decks · Obsidian Dark Glass</b></sub></td>
    <td align="center"><img src="docs/screenshots/03_study_dark.png" width="210" alt="Study Session (Dark)" /><br /><sub><b>Study · 3D Flip &amp; FSRS</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/04_serbian_study_dark.png" width="210" alt="Serbian Bilingual Card with Example Sentence" /><br /><sub><b>Serbian · Example + Translation</b></sub></td>
    <td align="center"><img src="docs/screenshots/05_library_light.png" width="210" alt="Starter & Community Library" /><br /><sub><b>Library · 5 Serbian Packs (245 cards)</b></sub></td>
    <td align="center"><img src="docs/screenshots/06_stats_dark.png" width="210" alt="Stats & 16-week Heatmap" /><br /><sub><b>Stats · 16-Week Heatmap</b></sub></td>
  </tr>
  <tr>
    <td align="center" colspan="3"><img src="docs/screenshots/07_settings_dark.png" width="240" alt="Settings — Claude Opus 5.5 & Deepgram Nova-3" /><br /><sub><b>Settings · Claude API (Opus 5.5 Default) + Deepgram Nova-3 Voice Dictation</b></sub></td>
  </tr>
</table>

### Samsung Galaxy Z Fold Adaptive Layouts (Unfolded Tablet + Narrow Cover Screen)

Recall automatically adapts across `COMPACT_COVER` (`< 390dp`), `STANDARD_PHONE` (`390–599dp`), and `FOLD_UNFOLDED` (`>= 600dp`) without restarting the Activity (`android:resizeableActivity="true"` + `configChanges`):

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/08_fold_unfolded_decks_dark.png" width="320" alt="Galaxy Z Fold Unfolded — Decks with Left Navigation Rail & 2-Column Grid" /><br /><sub><b>Fold Unfolded (Dark) · Floating Navigation Rail + 2-Column Decks</b></sub></td>
    <td align="center"><img src="docs/screenshots/09_fold_unfolded_decks_light.png" width="320" alt="Galaxy Z Fold Unfolded — Light Liquid Glass Navigation Rail & 2-Column Decks" /><br /><sub><b>Fold Unfolded (Light) · Floating Navigation Rail + 2-Column Decks</b></sub></td>
    <td align="center"><img src="docs/screenshots/10_fold_cover_settings_dark.png" width="175" alt="Galaxy Z Fold Narrow Cover Screen — Zero Clipping" /><br /><sub><b>Fold Cover Screen (904px) · Compact Zero-Clip Layout</b></sub></td>
  </tr>
</table>

---

## What's Inside (1:1 iOS Parity + Android-Native Upgrades)

- **Built-in Claude API (`claude-opus-5-5` default) + OpenRouter + Deepgram Nova-3 Voice**
  - **Direct Anthropic Claude API** (`AnthropicAICardService`) with model picker defaulting to **`claude-opus-5-5`** (also supports `claude-sonnet-5-5`, `claude-haiku-5-5`, `claude-fable-5-2`, `claude-opus-4-6`, `claude-sonnet-4-6`, or any custom model ID) plus **OpenRouter** fallback.
  - **Voice Dictation (`Deepgram Nova-3`)**: Spokenly-parity one-tap microphone bar (`nova-3`, automatic language detection, smart formatting & punctuation) to dictate prompts for **creating new cards** or **AI-editing existing cards**.
  - **AI Card Edit Sheet (`Edit with AI`)**: open any card, speak or type a prompt (or tap quick presets like *"Add example & translation"*, *"Clarify explanation"*, *"Add pronunciation"*, *"Simplify"*), inspect a **field-by-field diff preview**, and apply with one tap.
- **Rich Bilingual Cards & Curated 245-Card Serbian Pack**
  - Both **Basic** (`exampleFront`, `exampleBack`, `explanation`) and **Serbian Travel** (`cueRU`, `cueEN`, `serbianCyrillic`, `serbianLatin`, `pronunciation`, `usage`, `exampleSR`, `exampleRU`) templates show the word + real example sentence on the front and reveal translation + translation of that exact example + stress-marked pronunciation + usage note on flip.
  - **5 bundled Serbian `.recalldeck` packs (245 validated cards)**:
    1. `Serbian 01 — Survival` (90 cards)
    2. `Serbian 02 — Social` (45 cards)
    3. `Serbian 03 — Dating` (30 cards)
    4. `Serbian 04 — City Life` (40 cards: rent, bank, doctor/pharmacy, taxi/delivery, documents/VNZ, pijaca)
    5. `Serbian 05 — Slang & Flow` (40 cards: live Belgrade conversational connectors & slang)
- **Plugin Spaced Repetition (`:core-domain`)**
  - **SM-2** with configurable learning/relearning steps and ease floor.
  - **FSRS-5** (19 parameters) & **FSRS-6** (21 parameters with trainable decay and stability-damped short-term steps).
  - Domain presets (**Languages**, **Medicine**, **Problem Solving / Math**) + **Fast Review (Cram)**.
  - In-session learn-ahead re-queue for short steps (`<= 20m`), live interval previews on all 4 rating buttons, and full transactional **Undo**.
- **Native Android AGSL Liquid Glass & Foldable Adaptive UI (`:core-designsystem`)**
  - Custom AGSL `RuntimeShader` + `RenderEffect.createChainEffect` (live backdrop capture via Compose `GraphicsLayer` on floating chrome, edge-only SDF lens refraction, subtle chromatic bevel, directional specular rim) tuned separately for crisp **Light** (`#ECEFF4` canvas / pure white glass) and deep **Obsidian Dark** (`#0B0E17`→`#07090F` with cobalt/violet aurora).
  - Full **Galaxy Z Fold** adaptive layout (`RecallWindowSize`: `LiquidGlassNavigationRail` + 2-column grids when unfolded, compact zero-clipping chrome on narrow cover screens).
  - Graceful fallback on Android 12 (`RenderEffect` blur) and Android 8–11 (layered frosted glass) + optional **Material You Dynamic Color**.
- **Rich Study Experience (`:feature-study`)**
  - 3D Y-axis flip card with single fading hairline separator, left-accented example callouts, horizontal swipe-to-rate gestures with haptics, typed-answer mode (Unicode NFC-aware preserving Serbian diacritics `c`/`č`/`ć`), Cloze deletions (`{{c1::...::hint}}`), and inline Markdown.
  - **Listen + Speak mode**: on-device TTS (`sr-RS` with `hr-HR` fallback) plus spoken pronunciation verification via Android `SpeechRecognizer`.
- **Importers, Library, Stats & Home Widget (`:feature-editor`, `:feature-community`, `:app`)**
  - **Anki `.apkg` / `.colpkg`** offline zip + SQLite importer, **PDF → AI** (`pdfbox-android`), **Paste**, **CSV (RFC-4180)**, **Quizlet**, and **`.recalldeck`** (100% wire-compatible with [Recall iOS](https://github.com/Lemelson/recall-app)).
  - **14 bundled starter decks**, offline-first **Community Library & Streak Leaderboard** (with **Streak Freeze**), **16-week Canvas Activity Heatmap**, 7-day due forecast, 30-day retention breakdown, CSV export, and **Jetpack Glance Home Screen Widget**.

---

## AGSL Liquid Glass Architecture

<p align="center">
  <img src="docs/assets/liquid-glass-pipeline.svg" alt="Android AGSL Liquid Glass Pipeline" width="100%" />
</p>

## Modular Gradle Architecture

Just like `RecallKit` on iOS, boundaries are enforced by the Gradle module graph. Domain scheduling, importers, AI prompts, and codecs live in a pure-Kotlin JVM module (`:core-domain`) with zero Android dependencies so tests execute in milliseconds.

```mermaid
graph TD
    APP[":app<br/>Navigation · Onboarding · Glance Widget · DI"]
    FD[":feature-decks<br/>Home · Detail · Options"]
    FS[":feature-study<br/>3D Flip · Swipe · Listen/Speak"]
    FE[":feature-editor<br/>Editor · Voice AI Create/Edit · Anki/PDF Import"]
    FC[":feature-community<br/>Library · Stats · Settings (Claude/Deepgram)"]
    DATA[":core-data<br/>Room v2 · Anthropic · Deepgram · OpenRouter · .apkg"]
    DS[":core-designsystem<br/>AGSL Liquid Glass · Fold Adaptive · Tokens"]
    DOM[":core-domain (Pure JVM)<br/>SM-2 · FSRS-5/6 · AI Catalog · Importers · Contracts"]

    APP --> FD & FS & FE & FC & DATA & DS & DOM
    FD & FS & FE & FC --> DS & DOM
    DATA --> DOM
    DS --> DOM
```

---

## Quick Start

### Prerequisites
- **JDK 21** (e.g., Android Studio JBR or Temurin 21)
- **Android SDK 36** (`compileSdk = 36`, `minSdk = 26`)

### Build & Test

```bash
# Run pure-JVM domain tests + Android unit tests across all modules (90 tests)
./gradlew :core-domain:test testDebugUnitTest

# Build Debug APK
./gradlew :app:assembleDebug

# Install on a connected device or emulator
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Optional Local Developer Keys (Never Committed)
You can paste your **Claude API**, **OpenRouter**, or **Deepgram** keys directly inside **Settings → AI & Voice** (stored encrypted in Android Keystore).

For local debug builds only, you may also create a gitignored `app/secrets.properties` file:

```properties
ANTHROPIC_API_KEY=sk-ant-...
DEEPGRAM_API_KEY=...
OPENROUTER_API_KEY=sk-or-...
```

`app/secrets.properties` is listed in `.gitignore`, ignored by `release` builds (`""`), and blocked by CI's `python3 scripts/verify_secrets.py tracked` check.

### Extending Recall (Plugin Architecture)
- **New Scheduler**: implement `Scheduler` in `:core-domain` and register it in `SchedulerRegistry.shared`. The options form (`AlgorithmConfigForm`) renders its `SchedulerConfigSchema` automatically.
- **New Importer**: implement `CardImporter` in `:core-domain` and register it in `ImporterRegistry.shared`.
- **New Card Template**: define a `NoteTypeBlueprint` and register it in `NoteTypeRegistry.shared`. Both editor and study faces adapt dynamically.

---

## Security & Privacy
- **Offline-first**: all decks, cards, and review history live locally in Room SQLite.
- **No bundled secrets**: personal Claude, OpenRouter, and Deepgram API keys are stored encrypted via Android Keystore (`EncryptedSharedPreferences`) and never committed. CI enforces `python3 scripts/verify_secrets.py tracked` on every push.

---

## License

Released under the [MIT License](LICENSE).
See also the iOS sister repository: **[Lemelson/recall-app](https://github.com/Lemelson/recall-app)**.
