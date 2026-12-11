# Hangul Ink (한글 먹)

A gamified Android spaced-repetition (SRS) app built with **Kotlin**, **Jetpack Compose**, and **Material Design 3** for learning Korean Hangul—from foundational consonants and vowels through double consonants, compound vowels, CV syllable blocks, and Batchim combinations.

## Highlights

- **Customizable Short-Timeframe SRS Engine**: Adapted SM-2 algorithm operating in **minutes and hours** instead of days—configure your base interval anywhere from **10 minutes to 72 hours** (default: **1 hour**), plus custom `Again` retry delays, `Easy` multipliers, and live interval previews on every rating button.
- **Animated Stroke-Order Engine**: Vector stroke paths for every Jamo plus an algorithmic **Unicode Hangul 2D Syllable Block Composer** (`U+AC00..U+D7A3`) that lays out Initial (`초성`), Medial (`중성`), and Final/Double Batchim (`종성`) strokes in authentic Korean writing order.
- **Interactive Finger-Tracing Canvas**: Practice calligraphy strokes directly on flashcards or in the dedicated **Brush Studio** with toggleable ghost guides, stroke-start hints, undo/clear controls, and live stroke count feedback.
- **Built-In Korean Audio**: On-device `ko-KR` Text-to-Speech pronunciation at normal (`0.92x`) and slow learner (`0.55x`) speeds.
- **Korean Ink & Celadon Aesthetic**: Custom Light (Hanji Paper & Goryeo Celadon), Dark (Sumi Ink & Moonlit Celadon), and System theme modes paired with **Fraunces**, **Plus Jakarta Sans**, and **JetBrains Mono** typography.
- **Gamified Progression**: Calligraphy Ranks (`Novice Brush` → `Hangul Master`), XP, session combos, Vermilion Dojang (`도장`) streak seals, and per-deck mastery tracking.
- **Traffic-Light Mastery Chart**: Visual Red (Needs Work), Yellow (Learning), Green (Mastered), and blank Untouched chart tiles that automatically downgrade when cards are missed (`Again` → Red, `Hard` → Yellow).
- **Offline-First Storage + GitHub Gist Progress Sync**: Local **Room** (SQLite) + **DataStore** persistence paired with optional private **GitHub Gist** cloud backup and restore via Retrofit + Moshi.

## Architecture & Future Extensibility

- **UI**: Jetpack Compose + Material 3, edge-to-edge layout, adaptive `NavigationBar` / `NavigationRail`
- **State**: MVVM (`HangulViewModel` + reactive `StateFlow`)
- **Domain**: `HourlySrsScheduler` (minute/hour SM-2) & `HangulStrokeEngine` (normalized stroke paths + Unicode syllable composer)
- **Data**: Room Database (`card_progress`, `review_logs`), Preferences DataStore, and `GitHubGistSyncService` (Retrofit + OkHttp + Moshi)
- **Built to Grow**: The catalog, deck enum, Room `card_progress` table (keyed by stable string IDs), and SRS scheduler are decoupled from Hangul-only assumptions so future Korean vocabulary, grammar, and listening decks can plug directly into the same SRS and GitHub sync pipeline.

## Publish to Your GitHub Portfolio

Run the included helper script from the project root after exporting or cloning:

```bash
chmod +x scripts/push_to_github.sh
./scripts/push_to_github.sh hangul-ink --public
```

Or pass a specific GitHub repository URL:

```bash
./scripts/push_to_github.sh https://github.com/<your-username>/hangul-ink.git
```
