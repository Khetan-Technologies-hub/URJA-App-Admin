package com.khetantechnologies.urjaadmin.matches

import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScoreRulesTest {
    private val live = AdminMatch(id = "m1", status = MatchStatus.LIVE)
    private val upcoming = AdminMatch(id = "m1", status = MatchStatus.UPCOMING)

    @Test
    fun validScoresHaveNoBlockingReasons() {
        assertEquals(emptyList(), validateScoreUpdate(live, AdminRole.SCORER, "164/4", "3"))
    }

    @Test
    fun emptyAndBlankScoresAreBlockedPerTeam() {
        assertEquals(
            listOf(ScoreBlockReason.SCORE_A_EMPTY, ScoreBlockReason.SCORE_B_EMPTY),
            validateScoreUpdate(live, AdminRole.ORGANISER, "", "   "),
        )
    }

    @Test
    fun scoresAreLimitedTo32CharactersAfterTrimming() {
        val max = "x".repeat(SCORE_MAX_LENGTH)
        assertEquals(emptyList(), validateScoreUpdate(live, AdminRole.OWNER, max, "  $max  "))
        assertEquals(
            listOf(ScoreBlockReason.SCORE_A_TOO_LONG, ScoreBlockReason.SCORE_B_TOO_LONG),
            validateScoreUpdate(live, AdminRole.OWNER, max + "x", max + "y"),
        )
    }

    @Test
    fun scoresChangeOnlyOnLiveMatchesAndForMatchRoles() {
        assertEquals(listOf(ScoreBlockReason.MATCH_NOT_LIVE), validateScoreUpdate(upcoming, AdminRole.OWNER, "1", "0"))
        assertEquals(
            listOf(ScoreBlockReason.MATCH_NOT_LIVE),
            validateScoreUpdate(live.copy(status = MatchStatus.COMPLETED), AdminRole.OWNER, "1", "0"),
        )
        assertEquals(listOf(ScoreBlockReason.NOT_ALLOWED), validateScoreUpdate(live, AdminRole.VIEWER, "1", "0"))
        assertEquals(listOf(ScoreBlockReason.NOT_ALLOWED), validateScoreUpdate(live, null, "1", "0"))
    }

    @Test
    fun onlyUpcomingMatchesStartAndOnlyForMatchRoles() {
        assertNull(validateStart(upcoming, AdminRole.SCORER))
        assertEquals(StartBlockReason.MATCH_NOT_UPCOMING, validateStart(live, AdminRole.OWNER))
        assertEquals(StartBlockReason.NOT_ALLOWED, validateStart(upcoming, AdminRole.DESK))
    }

    @Test
    fun matchRoles() {
        assertTrue(AdminRole.OWNER.canUpdateMatches())
        assertTrue(AdminRole.ORGANISER.canUpdateMatches())
        assertTrue(AdminRole.SCORER.canUpdateMatches())
        assertTrue(AdminRole.COORDINATOR.canUpdateMatches())
        assertEquals(emptyList(), validateScoreUpdate(live, AdminRole.COORDINATOR, "1", "0"))
        assertFalse(AdminRole.DESK.canUpdateMatches())
        assertFalse(AdminRole.VIEWER.canUpdateMatches())
        assertFalse(null.canUpdateMatches())
    }

    @Test
    fun withConfirmedAppliesAConfirmedUpdateUntilTheFixtureListCatchesUp() {
        val confirmed = ConfirmedUpdate("m1", MatchAction.START, MatchStatus.LIVE, "0", "0", confirmedAtMillis = 100)
        val applied = withConfirmed(upcoming, confirmed, fixturesUpdatedMillis = 50)
        assertEquals(MatchStatus.LIVE, applied.status)
        // A fixture list loaded after the confirmation is the newer server state.
        assertEquals(upcoming, withConfirmed(upcoming, confirmed, fixturesUpdatedMillis = 150))
        // Another match, or a completed one, is never changed.
        assertEquals(upcoming.copy(id = "m2"), withConfirmed(upcoming.copy(id = "m2"), confirmed, 50))
        val completed = upcoming.copy(status = MatchStatus.COMPLETED)
        assertEquals(completed, withConfirmed(completed, confirmed, 50))
    }
}
