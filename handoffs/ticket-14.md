# Handoff — Ticket #14

**Ticket:** #14 — [Content] Edit fest settings, era content and heritage content
**Branch:** `ticket-14-fest-content`, rebased onto `main` (after #31) following the #32 review. It extends #12's catalogue editor.
**Backend:** Khetan-Technologies-hub/URJA-App#142 (ticket URJA-App#106, **merged**): the seven `upsert*` callables, `factCheckContent` and `listContent`.

## Summary

The Content section gains seven content pages and a **Sample-content check** for owners and organisers: **Fest settings**, **Era cards**, **Heritage sports**, **Legends**, **Past editions**, **UDAAN milestones** and **Future champions**. Each uses #12's list and editor, with the field rules of URJA-App#106 mirrored in `sharedLogic`.

- **Fest settings** (`festConfig/current`):
  - edition label, host, start and end (typed in IST, like #12's dates on `main`);
  - fest days one per line as `1 | 2027-02-18 | AADI`: real dates, numbered 1, 2, 3… on consecutive days inside the fest window;
  - optional minimum Android/iOS app versions.
- **Era cards:** one per era (the editor offers only unused eras):
  - hero title, main button (Ticket, Watch live, Predict, None);
  - a hero match ID, or venue and kickoff text (not both);
  - reward text, with a reminder that check-in earns +150;
  - key moments as `label | iconKey` lines.
- **Heritage, legends, editions, milestones, champions:** the spec's fields; links to sports and colleges are picked from the catalogue; a past edition's year must equal its ID.
- **Fact check:** each record shows "Not fact-checked yet" or "Fact-checked".
  - Anyone other than the last content editor sees **Mark as fact-checked**; the last editor is told someone else must check it.
  - The check sends the `contentVersion` this device loaded. If someone changed the record since, the server refuses (`STALE`): the app says so and reloads, and an unedited form shows the newer text.
  - The button is disabled while the form has unsaved edits (a check approves the saved version).
  - Publishing without a check shows the server's refusal in plain words.
- **Sample-content check** (spec §6.1 step 8): every catalogue and content record still `isSample: true`, grouped by collection, with a count. A row opens that record's editor. It says "clear" only when every collection loaded and none is left; if content failed to load it says the list may be incomplete.

## Files changed

**Shared logic**
- `catalog/CatalogSchema.kt`: seven content kinds with `isContent`, `factChecked` and `fixedIds`, their fields, and field types `DAYS` and `KEY_MOMENTS`.
- `catalog/CatalogForm.kt`:
  - `CatalogRecord.contentEditedBy` / `factCheckedBy` / `contentVersion`;
  - new reasons (`NOT_AN_ALLOWED_ID`, `BAD_DAY`, `BAD_KEY_MOMENT`, `ENDS_BEFORE_START`, `HERO_TEXT_WITH_MATCH`, `DAYS_NOT_CONSECUTIVE`, `DAY_OUTSIDE_FEST`, `YEAR_NOT_ID`) and parsers for days and key moments;
  - generic folding of dotted fields into objects (null when empty);
  - fest-window (IST entries or ISO), consecutive-days, year = ID and hero-text cross-field rules; `validate` takes `existingId` for rules that compare with the ID.
- `catalog/CatalogStore.kt`:
  - `CatalogRepository.listContent` and `factCheck(kind, id, contentVersion, platform)` (callable implementations);
  - `CatalogStore.refresh` loads content after the catalogue and tolerates its failure (`contentLoadError`);
  - `CatalogStore.factCheck` (reloads after a refusal too); `ConfirmedSave.factCheck`. It shares `main`'s single write path (`write`), which `send` now uses.
- `catalog/SampleCheck.kt` (new): `CatalogState.sampleCheck()`.
- `navigation/Section.kt`: eight `ContentPage`s (seven kinds + `SAMPLE_CHECK`).
- `i18n/*`: 87 keys.

**Shared UI**
- `ui/content/CatalogScreen.kt`:
  - summaries for the content kinds;
  - an ID chooser for fixed IDs;
  - multi-line days and key-moment fields;
  - `FactCheckCard`;
  - fact-check refusal messages (`NOT_FACT_CHECKED`, `SAME_PERSON`, `STALE`) and the unsaved-edits guard;
  - an unedited form follows a reload to the newer version;
  - `openRecordId` to open a record on arrival; `RecordRow` and `Flag` are now `internal` for reuse;
  - a content-unavailable banner.
- `ui/content/SampleCheckScreen.kt` (new).
- `ui/content/ContentScreen.kt`: passes the signed-in uid; routes the sample check and opens a record from it.

**Tests**
- `sharedLogic/.../catalog/ContentTest.kt` (11 tests):
  - every content kind has an organiser page;
  - fest settings rules (fixed ID, end after start, days format and order, version, IST entries);
  - fest days are real, consecutive and inside the window (incl. the last day and a month end);
  - a past edition's year equals its ID, new or edited;
  - the fest payload folds versions, round-trips days, and clears with `null`;
  - era-card and heritage rules, including key moments and links;
  - a fact check confirmed and reloaded, sending the loaded `contentVersion` (the fake behaves like #142);
  - a stale check refused (`STALE`), the newer version reloaded, then checked;
  - `SAME_PERSON` kept;
  - the sample check lists sample records by collection and is never "clear" when something didn't load;
  - the catalogue still loads when content fails.
- `CatalogTest.kt`: updated for the extra `listContent` call.
- `desktopApp/.../FactCheckUiTest.kt`: a second organiser marks a legend fact-checked (sending its version); the button waits while the form has unsaved edits.
- `desktopApp/.../SampleCheckUiTest.kt` (3): a sample legend is listed and opens its editor; none left is clear; failed content is never shown as clear.

**Docs:** `ARCHITECTURE.md` "Fest settings and content (ticket #14)".

## How to test

1. `./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`: all pass.
2. Manual, with URJA-App#142 checked out (`npm run seed:content`) and two organiser accounts:
   - as organiser A, edit a legend's headline, turning off Published in the same save;
   - try to publish it: "This can't be published until someone other than its last editor has fact-checked it.";
   - sign in as organiser B, open it, **Mark as fact-checked**, then publish;
   - stale check: B opens a legend, A edits it, B clicks **Mark as fact-checked**: "Someone changed this since you opened it…", and the new text appears;
   - fest settings: a gap between day dates, or a day outside the start–end dates, is blocked before sending;
   - **Sample-content check**: lists the seeded records (all `isSample: true`) by collection; open one, turn off "Sample data", save, and it leaves the list.

## Acceptance criteria

From issue #14 (corrected after the #32 review: the first version of this handoff wrongly said the ticket had no acceptance list):
- [x] **Each content type can be drafted, fact-checked and published.** Met in code and tests against a fake that requires `contentVersion` as #142 does. Not yet run against the emulator.
- [x] **The same person cannot write and fact-check an item.** Met: hidden for the last editor; the server's `SAME_PERSON` has its own message.
- [~] **The sample-content check lists all remaining sample records.** Met for the catalogue and all seven content collections. **Matches and goodies aren't covered**: the fixtures feed carries no `isSample`, and goodies have no admin page yet.
- [ ] **Platforms (architecture).** Android builds and Desktop is tested; **iOS is not built** (no Mac).

## Deviations / decisions (made without the Manager)

1. **Reused #12's editor** for all seven kinds, so there's one form engine and one place for rules.
2. **Compact text for structured fields:** days as `day | date | era` lines, key moments as `label | iconKey` lines, rules/stats/highlights comma-separated. A day picker and repeatable rows would be nicer; not built.
3. **Fest dates are typed in IST** (`2027-02-18 18:00`), as `main` now does for #12's dates; ISO with a zone is still accepted.
4. **Legend images are a link field.** Uploading to Cloud Storage needs a backend callable that doesn't exist.
5. **The fact-check card** works from the record's `contentEditedBy` / `factCheckedBy` uids, so it can't show names. It shows "checked" or "not checked".
6. **The sample check uses the `isSample` flag only**, not demo ID prefixes (`ev_`, `v_` are also the prefixes for real records). The seeds set `isSample: true` on every demo document.
7. **The sample check page uses today's shared components** (like the catalogue pages around it); the URJA Matchday redesign (#39) restyles it with the rest.

## Open questions

- Show the checker's and editor's names (needs uid → email lookup, e.g. `listAdminUsers`)?
- Image upload for legends: who provides images, and should there be an upload callable?
- Sample check for matches and goodies: add `isSample` to the fixtures feed, and cover goodies when they get an admin page?
- iOS: not built or run (no Mac).
