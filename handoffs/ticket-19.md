# Handoff — Ticket #19

> Presets removed by #43; the sections below describe the original delivery.

**Ticket:** #19 — [Content] Set up sports and their scoring buttons
**Branch:** `ticket-19-scoring-setup`, **stacked on `ticket-12-catalogue`** (PR #28; #27 is merged). It includes #28's review fixes. It extends #12's catalogue store and Content section.
**Backend:** Khetan-Technologies-hub/URJA-App#141 (ticket URJA-App#114), **merged 9 Dec 2026**: `sports/{id}.scoring`, the same validation in `upsertSport`, and `SPORT_LIVE`. A Functions deployment older than that refuses `scoring` ("scoring is not a field of sports").

## Summary

Content → **Scoring** lists every sport with its scoring status: "Not set up", or the button count and score text. Opening a sport shows an editor:

- **Start from a preset:** the nine starter presets (cricket, football, hockey, basketball, kabaddi, kho-kho, badminton, wrestling, chess) replace the form with an editable copy.
- **Counters:** key, label, display (number, overs from balls, games) and one main score. Add and remove.
- **Score buttons:** label, ID, one-key shortcut, and effects typed as `runs+6, balls+1`. Add and remove (1–12).
- **Score text:** a template such as `{runs}/{wickets} ({balls:overs})`, with the longest possible result and its length shown as you type.
- **Preview:** the scorer's board for Team A and Team B with the buttons, Undo and Reset. Nothing is sent.
- **Save scoring:** checked with the shared rule (the server's rules) first; sends only `{ id, scoring }`; shows as saved only after the server confirms. A match of the sport being LIVE shows "A match of this sport is live, so its scoring can't change until it ends."

The scoring engine is in `sharedLogic`, ready for the scorer portal (#21).

## Files changed

**Shared logic — `sharedLogic/.../scoring/`** (new)
- `Scoring.kt`: the `ScoringDefinition` model with JSON both ways, and `ScoringBlockReason`, whose names equal the server's `details.reason` (plus `SPORT_LIVE`).
  - `ScoringRules.validate` uses the server's limits: 1–6 counters, unique keys, exactly one main, 1–12 buttons, unique IDs and shortcuts, effects naming counters with deltas ±1…10, and a template naming counters that renders in ≤ 32 characters at 999 per counter.
  - `sampleScore` gives that worst case.
- `ScoringEngine.kt`: `Scoreboard` and `Side`, plus `start` (optionally from current counters), `press`, `undo` (replays from the start, so the clamp at 0 stays exact), `render` and `oversFromBalls`.
- `ScoringPresets.kt`: the nine presets, the same as backend `scoringPresets.ts`, and `EffectText` (parse/format `runs+6, balls+1`).
- `catalog/CatalogStore.kt`: `saveScoring` and `ScoringSaveOutcome`; `CatalogState.saveServerReason`.
- `catalog/CatalogForm.kt`: `CatalogRecord.scoring`.
- `data/AdminCallError.kt`: `AdminCallException.serverReason` from `details.reason`.
- `navigation/Section.kt`: `ContentPage.SCORING`, for owners and organisers.
- `i18n/*`: 51 `scoring_*` keys.

**Shared UI**
- `ui/content/ScoringScreen.kt` (new): the sport list, editor, preview and save outcome.
- `ui/content/ContentScreen.kt`: opens the Scoring page.

**Tests**
- `sharedLogic/.../scoring/ScoringTest.kt` (7 tests):
  - every preset is valid, round-trips through JSON and fits 32 characters;
  - each rule raises its own reason;
  - cricket presses build "11/1 (0.4)", and Undo replays;
  - counters never go below 0;
  - a board resumes from current counters;
  - effect text parses and formats;
  - `saveScoring` sends only `scoring`, shows `SPORT_LIVE`, and blocks invalid input without a call.
- `desktopApp/.../ScoringScreenUiTest.kt`: through the real screen:
  - copy the cricket preset;
  - press 6 and Wicket in the preview ("6/1 (0.2)"), then Undo;
  - save, and check the server got exactly the preset.

**Docs:** `ARCHITECTURE.md` "Sport scoring setup (ticket #19)".

## How to test

1. `./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`: all pass.
2. Manual, with URJA Users `main` (URJA-App#141 is merged) (`npm run seed:catalog` seeds presets on the sample sports):
   - Content → Scoring: sports show their button counts.
   - Edit Basketball: add a "+4" button, try it in the preview, then save.
   - Start a match whose `sportId` is cricket, then try to save cricket's scoring: the live message shows.

## Acceptance criteria

- [x] **Create a sport with counters and buttons and save it; the saved definition comes back unchanged.** Met: the UI test checks the server receives exactly the preset, and the backend (#141) stores it unchanged. Creating the sport itself is #12's Sports page.
- [x] **The scoring engine (apply button → counters → score strings, Undo) is in `sharedLogic` and unit-tested with the starter presets.** Met.
- [x] **Invalid definitions can't be saved, using the same shared rule the server enforces.** Met: `ScoringRules` mirrors `parseScoring`, with the same reason codes.
- [x] **Editing a sport while one of its matches is LIVE is blocked with a clear reason.** Met for scoring, the part that matters to scorers; the server refuses with `SPORT_LIVE` and the screen shows it. Other sport fields (name, icon) stay editable; see decision 2.
- [ ] **Works on Android, iOS and Desktop.** Android builds and Desktop is tested. **iOS is not built** (no Mac).

## Deviations / decisions (made without the Manager)

1. **Scoring is its own Content page**, not part of #12's sport form. It has a different editor (lists, preview); keeping it separate leaves #12's generic form simple.
2. **Only scoring changes are blocked while LIVE**, matching the backend I wrote for #114. Renaming a live sport doesn't affect scorers.
3. **Effects are typed as text** (`runs+6, balls+1`) instead of per-effect pickers: faster to edit and still validated. A picker UI can come later.
4. **"Games" display renders as a plain number.** Badminton's game-by-game history can't be built from step counters; the preset shows games and current points ("2 (14)"). Same as #114.
5. The schema limits are mine (see #114's handoff); both sides use the same numbers.
6. **Stacked on #12** (#18 is merged).

## Review fixes (Gate 2)

- **An unset sport no longer opens with basketball's buttons.** `ScoringStarts.startFor` (sharedLogic) opens the saved definition, else the preset with the sport's own name (`kho-kho` → `kho_kho`), else a blank start with no buttons, which the shared rule won't save. A notice says the definition isn't saved yet.
- **Problem messages name the part in words** ("Check button 3, label …") through `ScoringPaths.describe`, for the shared rule and the server's `details.field`.
- **One write path:** `CatalogStore.save` and `saveScoring` share `send`, so the lock, error mapping and reload can't drift apart.
- Merged the reviewed #12 branch (IST times, merged-create warning, Android location fix).
- Tests: `ScoringTest` now has 9 tests (starting definition; readable paths).

Still for the Manager: whether only scoring should be blocked while a match is live, whether the badminton preset (points don't reset between games) is acceptable, and the plain-number "games" display.

## Open questions

- Should editing other sport fields also be blocked while a match is live (decision 2)?
- Do organisers need per-effect pickers instead of effect text (decision 3)?
- iOS: not built or run (no Mac).
