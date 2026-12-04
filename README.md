<p align="center">
  <img src="docs/assets/hero-banner.svg" alt="Recall for Android — Offline-first flashcards with FSRS-5/6 and AGSL Liquid Glass" width="100%" />
</p>

<p align="center">
  <a href="https://github.com/Lemelson/recall-android/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/Lemelson/recall-android/ci.yml?label=Android%20CI&style=flat-square" alt="Android CI" /></a>
  <img src="https://img.shields.io/badge/Kotlin-2.1-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.1" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(AGSL%20on%2013%2B)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/License-MIT-blue?style=flat-square" alt="MIT License" />
</p>

<p align="center">
  <strong>Also available on Apple platforms →</strong>
  <a href="https://github.com/Lemelson/recall-app"><strong>Recall for iOS (SwiftUI · iOS 26 Liquid Glass)</strong></a>
</p>

---

## Recall Across Platforms

Recall is a family of native, offline-first spaced-repetition apps with full `.recalldeck` deck interchange and matching plugin architectures:

| Platform | Repository | UI Engine | Persistence | Spaced Repetition | Status |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Android** *(this repo)* | [`Lemelson/recall-android`](https://github.com/Lemelson/recall-android) | Jetpack Compose + **AGSL Liquid Glass** + Material You | Room SQLite + Coroutines Flow | SM-2, **FSRS-5**, **FSRS-6**, Presets, Cram | Open Source (MIT) |
| **iOS** | [`Lemelson/recall-app`](https://github.com/Lemelson/recall-app) | SwiftUI + iOS 26 Liquid Glass | SwiftData | SM-2, **FSRS-5**, Presets, Cram | Open Source (MIT) |

---

## Screenshots

Captured directly from **Recall Android** running on Android 16 (API 36) with live AGSL `RuntimeShader` Liquid Glass rendering:

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/01_decks_light.png" width="210" alt="Decks Home (Light)" /><br /><sub><b>Decks · Light Liquid Glass</b></sub></td>
    <td align="center"><img src="docs/screenshots/02_decks_dark.png" width="210" alt="Decks Home (Dark)" /><br /><sub><b>Decks · Dark Liquid Glass</b></sub></td>
    <td align="center"><img src="docs/screenshots/03_study_dark.png" width="210" alt="Study Session" /><br /><sub><b>Study · 3D Flip &amp; FSRS</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/04_library_light.png" width="210" alt="Starter & Community Library" /><br /><sub><b>Library &amp; Leaderboard</b></sub></td>
    <td align="center"><img src="docs/screenshots/05_stats_dark.png" width="210" alt="Stats & 16-week Heatmap" /><br /><sub><b>Stats · 16-Week Heatmap</b></sub></td>
    <td align="center"><img src="docs/screenshots/06_settings_dark.png" width="210" alt="Settings & AI" /><br /><sub><b>Settings · AI &amp; Material You</b></sub></td>
  </tr>
</table>

---

## What's Inside (1:1 iOS Parity + Android-Native Upgrades)

- **Plugin Spaced Repetition (`:core-domain`)**
  - **SM-2** with configurable learning/relearning steps and ease floor.
  - **FSRS-5** (19 parameters) & **FSRS-6** (21 parameters with trainable decay and stability-damped short-term steps).
  - Domain presets (**Languages**, **Medicine**, **Problem Solving / Math**) + **Fast Review (Cram)**.
  - In-session learn-ahead re-queue for short steps (`<= 20m`), live interval previews on all 4 rating buttons, and full transactional **Undo**.
- **Native Android AGSL Liquid Glass (`:core-designsystem`)**
  - Custom AGSL `RuntimeShader` + `RenderEffect.createChainEffect` (backdrop capture via Compose `GraphicsLayer`, SDF lens refraction, subtle chromatic edge dispersion, directional specular rim highlights) on Android 13+.
  - Graceful fallback on Android 12 (`RenderEffect` blur) and Android 8–11 (layered frosted glass) + optional **Material You Dynamic Color**.
- **Rich Study Experience (`:feature-study`)**
  - 3D Y-axis flip card, horizontal swipe-to-rate gestures with haptics, typed-answer mode (Unicode NFC-aware, preserving Serbian diacritics `c`/`č`/`ć`), Cloze deletions (`{{c1::...::hint}}`), and inline Markdown.
  - **Listen + Speak mode**: on-device TTS (`sr-RS` with `hr-HR` fallback) plus spoken pronunciation verification via Android `SpeechRecognizer`.
- **Importers & AI Card Builder (`:feature-editor`, `:core-data`)**
  - **Anki `.apkg` / `.colpkg`** offline zip + SQLite importer directly on device.
  - **PDF → AI** text extraction (`pdfbox-android`) feeding **OpenRouter** (`deepseek/deepseek-v4-flash-0731` default, strict JSON schema, ZDR routing, weekly quota tracking, personal API key in Android Keystore).
  - **Whisper audio dictation** + native Android voice dictation + Anki-style **Duplicate Review** before saving.
  - **Paste**, **CSV (RFC-4180)**, **Quizlet**, and **`.recalldeck`** files (100% wire-compatible with [Recall iOS](https://github.com/Lemelson/recall-app)).
- **Library, Stats & Home Widget (`:feature-community`, `:app`)**
  - **12 bundled starter decks** (including 165 validated Serbian Travel cards across 3 `.recalldeck` bundles).
  - Offline-first **Community Library & Streak Leaderboard** (with **Streak Freeze** support) + optional Supabase sync backend.
  - **16-week Canvas Activity Heatmap**, 7-day due forecast, 30-day retention breakdown, per-deck stats drill-down, and full **CSV study history export**.
  - **Jetpack Glance Home Screen Widget** showing today's due cards and active streak with one-tap launch into Study.

---

## AGSL Liquid Glass Architecture

<p align="center">
  <img src="docs/assets/liquid-glass-pipeline.svg" alt="Android AGSL Liquid Glass Pipeline" width="100%" />
</p>

## Modular Gradle Architecture

Just like `RecallKit` on iOS, boundaries are enforced by the Gradle module graph. Domain scheduling, importers, and codecs live in a pure-Kotlin JVM module (`:core-domain`) with zero Android dependencies so tests execute in milliseconds.

```mermaid
graph TD
    APP[":app<br/>Navigation · Onboarding · Glance Widget · DI"]
    FD[":feature-decks<br/>Home · Detail · Options"]
    FS[":feature-study<br/>3D Flip · Swipe · Listen/Speak"]
    FE[":feature-editor<br/>Editor · AI · Anki/PDF Import"]
    FC[":feature-community<br/>Library · Stats · Settings"]
    DATA[":core-data<br/>Room · OpenRouter · .apkg · Supabase"]
    DS[":core-designsystem<br/>AGSL Liquid Glass · Tokens"]
    DOM[":core-domain (Pure JVM)<br/>SM-2 · FSRS-5/6 · Importers · Contracts"]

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
# Run pure-JVM domain tests + Android unit tests across all modules (75 tests)
./gradlew :core-domain:test testDebugUnitTest

# Build Debug APK
./gradlew :app:assembleDebug

# Install on a connected device or emulator
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Extending Recall (Plugin Architecture)
- **New Scheduler**: implement `Scheduler` in `:core-domain` and register it in `SchedulerRegistry.shared`. The options form (`AlgorithmConfigForm`) renders its `SchedulerConfigSchema` automatically.
- **New Importer**: implement `CardImporter` in `:core-domain` and register it in `ImporterRegistry.shared`.
- **New Card Template**: define a `NoteTypeBlueprint` and register it in `NoteTypeRegistry.shared`. Both editor and study faces adapt dynamically.

---

## Security & Privacy
- **Offline-first**: all decks, cards, and review history live locally in Room SQLite.
- **No bundled secrets**: personal OpenRouter API keys are stored encrypted via Android Keystore (`EncryptedSharedPreferences`) and never committed. CI enforces `python3 scripts/verify_secrets.py tracked` on every push.

---

## License

Released under the [MIT License](LICENSE).
See also the iOS sister repository: **[Lemelson/recall-app](https://github.com/Lemelson/recall-app)**.
