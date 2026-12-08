# Handoff — Ticket #14

**Ticket:** #14 — [Content] Edit fest settings, era content and heritage content
**Branch:** `ticket-14-fest-content`, **stacked on `ticket-21-scorer-portal`** (PR #31 → #30 → #29 → #28 → #27). It extends #12's catalogue editor.
**Backend:** Khetan-Technologies-hub/URJA-App#142 (ticket URJA-App#106, open): the seven `upsert*` callables, `factCheckContent` and `listContent`.

## Summary

The Content section gains seven pages for owners and organisers: **Fest settings**, **Era cards**, **Heritage sports**, **Legends**, **Past editions**, **UDAAN milestones** and **Future champions**. Each uses #12's list and editor, with the field rules of URJA-App#106 mirrored in `sharedLogic`.

- **Fest settings** (`festConfig/current`):
  - edition label, host, start and end (ISO with a zone);
  - fest days one per line as `1 | 2027-02-18 | AADI`, numbered 1, 2, 3…;
  - optional minimum Android/iOS app versions.
- **Era cards:** one per era (the editor offers only unused eras):
  - hero title, main button (Ticket, Watch live, Predict, None);
  - a hero match ID, or venue and kickoff text (not both);
  - reward text, with a reminder that check-in earns +150;
  - key moments as `label | iconKey` lines.
- **Heritage, legends, editions, milestones, champions:** the spec's fields; links to sports and colleges are picked from the catalogue.
- **Fact check:** each record shows "Not fact-checked yet" or "Fact-checked".
  - Anyone other than the last content editor sees **Mark as fact-checked**; the last editor is told someone else must check it.
  - Publishing without a check shows the server's refusal in plain words.

## Files changed

**Shared logic**
- `catalog/CatalogSchema.kt`: seven content kinds with `isContent`, `factChecked` and `fixedIds`, their fields, and field types `DAYS` and `KEY_MOMENTS`.
- `catalog/CatalogForm.kt`:
  - `CatalogRecord.contentEditedBy` / `factCheckedBy`;
  - new reasons (`NOT_AN_ALLOWED_ID`, `BAD_DAY`, `BAD_KEY_MOMENT`, `ENDS_BEFORE_START`, `HERO_TEXT_WITH_MATCH`) and parsers for days and key moments;
  - generic folding of dotted fields into objects (null when empty);
  - fest-window and hero-text cross-field rules.
- `catalog/CatalogStore.kt`:
  - `CatalogRepository.listContent` and `factCheck` (callable implementations);
  - `CatalogStore.refresh` loads content after the catalogue and tolerates its failure (`contentLoadError`);
  - `CatalogStore.factCheck`; `ConfirmedSave.factCheck`.
- `navigation/Section.kt`: seven `ContentPage`s.
- `i18n/*`: 75 keys.

**Shared UI**
- `ui/content/CatalogScreen.kt`:
  - summaries for the content kinds;
  - an ID chooser for fixed IDs;
  - multi-line days and key-moment fields;
  - `FactCheckCard`;
  - fact-check refusal messages;
  - a content-unavailable banner.
- `ui/content/ContentScreen.kt`: passes the signed-in uid.

**Tests**
- `sharedLogic/.../catalog/ContentTest.kt` (7 tests):
  - every content kind has an organiser page;
  - fest settings rules (fixed ID, end after start, days format and order, version);
  - the fest payload folds versions, round-trips days, and clears with `null`;
  - era-card and heritage rules, including key moments and links;
  - a fact check confirmed and reloaded;
  - `SAME_PERSON` kept;
  - the catalogue still loads when content fails.
- `CatalogTest.kt`: updated for the extra `listContent` call.
- `desktopApp/.../FactCheckUiTest.kt`: a second organiser opens a legend, marks it fact-checked, and sees it confirmed.

**Docs:** `ARCHITECTURE.md` "Fest settings and content (ticket #14)".

## How to test

1. `./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`: all pass.
2. Manual, with URJA-App#142 checked out (`npm run seed:content`) and two organiser accounts:
   - as organiser A, edit a legend's headline, turning off Published in the same save;
   - try to publish it: "This can't be published until someone other than its last editor has fact-checked it.";
   - sign in as organiser B, open it, **Mark as fact-checked**, then publish.

## Acceptance criteria

The ticket has no separate acceptance list beyond its scope; checked against URJA-App#106's rules:
- [x] **All seven kinds can be created, edited and unpublished, with shared validation.** Met.
- [x] **A second person must fact-check before publishing; the app shows why it's refused.** Met.
- [ ] **Works on Android, iOS and Desktop.** Android builds and Desktop is tested; **iOS is not built** (no Mac).

## Deviations / decisions (made without the Manager)

1. **Reused #12's editor** for all seven kinds, so there's one form engine and one place for rules.
2. **Compact text for structured fields:** days as `day | date | era` lines, key moments as `label | iconKey` lines, rules/stats/highlights comma-separated. A day picker and repeatable rows would be nicer; not built.
3. **Fest dates are typed as ISO-8601 with a zone**, the server's format, as for event deadlines in #12.
4. **Legend images are a link field.** Uploading to Cloud Storage needs a backend callable that doesn't exist.
5. **The fact-check card** works from the record's `contentEditedBy` / `factCheckedBy` uids, so it can't show names. It shows "checked" or "not checked".
6. **Stacked on #21** (the chain from #18).

## Open questions

- Show the checker's and editor's names (needs uid → email lookup, e.g. `listAdminUsers`)?
- Image upload for legends: who provides images, and should there be an upload callable?
- iOS: not built or run (no Mac).
