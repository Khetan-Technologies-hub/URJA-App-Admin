# Handoff — Ticket #8

**Ticket:** #8 — [Matches] Finalise a result with winner and bonus answers
**Branch:** `ticket-8-finalise-result`, rebased onto `main` (with #11–#45). Its dependency, #7, is merged.

## Summary

- An organiser can finalise a LIVE match from its panel:
  - **Finalise result…** opens a form with the final scores (pre-filled with the live score), the winner and an official answer for every bonus question. Winner and answers use radio groups with nothing preselected.
  - **Review result** stays disabled until the shared rule passes. It opens a confirmation with the scores, the winner and every answer, and says the result can't be changed.
  - **Publish final result** sends `publishMatchUpdate({ status: "COMPLETED", scoreA, scoreB, officialWinner, officialBonusAnswers })`.
- The completed match is shown only from the server's confirmation (`{ matchId, status: "COMPLETED" }`). After that the panel shows the result read only, with no edit action.
- The rule `validateFinalResult` (sharedLogic) mirrors the server's own check:
  - the winner is one of the match teams, by full name;
  - every question has exactly one answer, from its options;
  - the scores follow the live score rule;
  - the match is LIVE and the role can update matches.

## Files changed

- `sharedLogic/.../matches/FinalResult.kt` (new): `FinalResultDraft`, `FinalBlockReason`, `validateFinalResult`, `unansweredQuestions`, `finalDraftFor`.
- `sharedLogic/.../matches/MatchUpdateStore.kt`:
  - `MatchAction.FINALISE` and `finaliseMatch`;
  - `ConfirmedUpdate` carries the official winner and answers;
  - `MatchUpdateOutcome.FinalBlocked`;
  - `withConfirmed` overlays a confirmed result.
- `sharedLogic/.../matches/MatchRepository.kt`: `MatchUpdateRepository.publishFinalResult`; `CallableMatchRepository` sends it and accepts only `status: "COMPLETED"`.
- `sharedLogic/.../i18n/Strings.kt`, `EnglishStrings.kt`: "Final result (#8)" strings.
- `shared/.../ui/matches/FinalResultSection.kt` (new): the form, the confirmation, and `CompletedResult`.
- `shared/.../ui/matches/MatchPanel.kt`:
  - the Finalise entry point on LIVE matches;
  - the completed result for COMPLETED ones;
  - the confirmation line for FINALISE;
  - `onFinalise` wiring.
- Tests:
  - `sharedLogic/src/commonTest/.../FinalResultTest.kt` (new, 6 tests): nothing preselected, the rule against the server's cases, the payload, the overlay, a blocked draft sends nothing, refusal handling, and a non-COMPLETED answer isn't success.
  - `desktopApp/src/test/.../MatchPanelUiTest.kt`: a new `finaliseAgainstFakeServer`, and `againstEmulator` now finalises too.
- `ARCHITECTURE.md`: "Final result (ticket #8)".

## How to test

- `./gradlew :sharedLogic:jvmTest :sharedLogic:testAndroidHostTest :shared:jvmTest :shared:testAndroidHostTest :desktopApp:test :androidApp:assembleDebug`: all pass.
- Emulator: from the URJA Users repo, run `firebase emulators:exec --project demo-urja-admin --only auth,firestore,functions "<gradle command>"`.
  - Set `URJA_AUTH_EMULATOR`, `URJA_FIRESTORE_EMULATOR` and `URJA_FUNCTIONS_EMULATOR`.
  - Run `:desktopApp:test --tests "*MatchPanelUiTest*" --rerun` and `:sharedLogic:jvmTest --tests "*MatchUpdateEmulatorTest*" --rerun`.
  - I ran this against URJA-App branch `ticket-101-grading-points`, using a copy of `firebase.json` on other ports. Both passed: the UI started, scored and finalised a seeded match through the real callable, and the stored match is COMPLETED with the chosen winner. The new `gradeMatchOnCompletion` trigger ran on completion.

## Acceptance criteria

- [ ] **A valid result publishes on all three platforms against the emulator.** Partly met.
  - Desktop: met, against the emulator.
  - Android: builds and its host tests pass, but it wasn't run on a device.
  - iOS: not built. There is no Mac.
- [x] **The Finalise button stays disabled until the winner and every answer are chosen; the same rule is unit-tested in `sharedLogic`.** Met (`FinalResultTest`; the UI test checks Review stays disabled until each choice is made).
- [x] **Wrong state, invalid winner or missing answers show clear messages and change nothing.** Met:
  - shared-rule messages are shown in the form;
  - a server refusal shows its message, and nothing is overlaid.
- [x] **A completed match offers no edit action.** Met (the UI test asserts there's no Finalise or Post score button after completion).

## Deviations / decisions (made without the Manager)

1. **Two steps:** the form, then a confirmation that summarises everything and warns. "Finalise" is labelled **Review result** on the form and **Publish final result** in the dialog.
2. **Final scores are pre-filled** from the live score and can be edited. Winner and answers are never preselected.
3. **Winner is sent by full team name** (`teamA`/`teamB`), as the server stores and checks it.
4. **Radio groups** (core Material, one per question) instead of chips, so it reads well with a screen reader and uses no new dependency.

## Review fixes (Manager review of PR #34)

1. **Rebased onto `main`.** Conflicts were only additions (`ARCHITECTURE.md`, both strings files). Two test fakes added on main since (`ScorerBoardTest`, `ScorerPortalUiTest`) now implement `publishFinalResult`.
2. **The form keeps its choices through rotation and process death:** the draft is saved with `FinalResultDraft.toSaved` / `finalDraftFromSaved` (tested). Compose's state-restoration tester isn't implemented on Desktop, so restoring was not UI-tested; check it on a phone.
3. **Publish final result** uses the warning (danger) button style, since the result can't be changed.
4. **Emulator tests:** their test users now carry `role: "organiser"`. Since #11, matches load through `getAdminMatches`, which checks `role`, so the old `organizer`-only claim was refused there (this broke on main, not in #8). Both emulator tests pass again against URJA-App `main`, finalising a real match.

## Open questions

- Owner-only **amend result** (spec mentions it) isn't in this ticket. Should it be ticketed?
- **Draws:** the server requires a winner, so a drawn match (e.g. football, hockey) can't be finalised. Decide how draws are recorded.
