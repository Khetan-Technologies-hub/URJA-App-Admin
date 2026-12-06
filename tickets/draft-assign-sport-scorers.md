# [Admin] Assign a sport to scorer emails

Part of #1 · Related to #18

## Summary
An admin assigns each sport to one or more email IDs. Those people become scorers for that sport. They stream its matches from the ground laptop and update its scoreboard, and they can't touch any other sport.

Spec: `docs/specification.md` §4.2–4.3. **Spec change needed:** scorers are assigned **per sport** instead of per match. This replaces the proposed `matches.scorerUids` check.

## Scope
- **Who:** `owner`, and `organiser` if the PO agrees.
- From a sport's page: add or remove scorer emails.
  - Adding an email grants the `scorer` role, if the account has no higher role, and adds the sport to that account's assigned sports.
  - Removing the last sport for a scorer removes the role.
- A "Scorers" list shows every scorer, their sports, who assigned them and when.
- Show a pending state for emails that have never signed in. The assignment applies when they first sign in.
- Every change is written to the audit log (§6.x) by the server.
- **The server is the real boundary:** `publishMatchUpdate` accepts a scorer's update only if the match's `sportId` is in that scorer's assigned sports.
- **In the app:**
  - A scorer sees only matches for their assigned sports, through a shared `sportsScorableBy(session)` rule.
  - `UserSession` gains `assignedSportIds` from the ID-token claims or `adminUsers/{uid}`.

## Acceptance criteria
- [ ] Assigning and removing an email works against the emulator; the scorer's access changes after their next token refresh.
- [ ] A scorer cannot update a match of a sport they are not assigned to (the server refuses; the app shows the reason).
- [ ] The visibility rule is in `sharedLogic` and unit-tested.
- [ ] Every assignment change appears in the audit log.
- [ ] Works on Android, iOS and Desktop.

## Architecture
- Follow `ARCHITECTURE.md` and KMP Architecture v2. Roles and assignment rules in `sharedLogic`; screens in `shared`.
- Design every new screen with `ui-ux-pro-max`.
- Callables only; no direct Firestore writes; hiding a screen is not access control.

## Depends on
#5, and the sports from the "Set up sports and their scoring buttons" ticket. **Needs backend** (URJA Users repo):
- `assignSportScorer({ sportId, email, assign })` callable (owner only)
- `adminUsers/{uid}.sportIds`
- a claim refresh
- the `publishMatchUpdate` sport check

## Platforms
Android, iOS and Desktop.
