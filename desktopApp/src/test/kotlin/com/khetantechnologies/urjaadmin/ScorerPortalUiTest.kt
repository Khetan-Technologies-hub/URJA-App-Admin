package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import com.khetantechnologies.urjaadmin.matches.FixturesStore
import com.khetantechnologies.urjaadmin.matches.MatchRepository
import com.khetantechnologies.urjaadmin.matches.MatchUpdateRepository
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.scoring.ScoringDefinitionsStore
import com.khetantechnologies.urjaadmin.scoring.ScoringPresets
import com.khetantechnologies.urjaadmin.scoring.SportScoring
import com.khetantechnologies.urjaadmin.ui.matches.MatchesScreen
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The scorer portal (ticket #21) through the real Matches screen on a wide Desktop window: a
 * scorer opens their live cricket match, scores with the buttons and with keyboard shortcuts
 * (Shift for the second team), undoes, and every confirmed tap is one server update.
 */
@OptIn(ExperimentalTestApi::class)
class ScorerPortalUiTest {
    private class Server(var match: AdminMatch) : MatchRepository, MatchUpdateRepository {
        val sent = mutableListOf<Pair<String, String>>()
        override suspend fun getMatches() = listOf(match)
        override suspend fun startMatch(matchId: String) {
            match = match.copy(status = MatchStatus.LIVE)
        }
        override suspend fun publishLiveScore(matchId: String, scoreA: String, scoreB: String) {
            sent += scoreA to scoreB
            match = match.copy(scoreA = scoreA, scoreB = scoreB)
        }
    }

    @Test
    fun scoreWithButtonsAndShortcutsThenUndo() = runComposeUiTest {
        val server = Server(
            AdminMatch(
                id = "m1", sport = "Cricket", dayNumber = 1, teamA = "Alpha", teamAShort = "ALP", teamB = "Beta", teamBShort = "BET",
                scoreA = "100/2 (10.0)", scoreB = "0/0 (0.0)", status = MatchStatus.LIVE,
            ),
        )
        val scorer = UserSession("u1", "scorer@x.test", role = AdminRole.SCORER, assignedSportIds = listOf("cricket"))
        val definitions = ScoringDefinitionsStore { listOf(SportScoring("cricket", "Cricket", ScoringPresets.all.getValue("cricket"))) }
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.EXPANDED) {
                    MatchesScreen(FixturesStore(server), scorer, desktop = true, updates = server, definitions = definitions)
                }
            }
        }
        waitForIdle()
        onAllNodesWithText("Alpha", substring = true).onFirst().performClick()
        waitForIdle()

        // A button tap continues from the live score.
        onNode(hasText("4  (4)") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        // Shown on the board and, once the fixture list refreshes, on the card too.
        onAllNodesWithText("104/2 (10.1)", substring = true).onFirst().assertExists()

        // Keyboard: 6 for the first team, Shift+W (wide) for the second.
        onRoot().performKeyInput { pressKey(Key.Six) }
        onRoot().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.W) } }
        waitForIdle()
        assertEquals(listOf("104/2 (10.1)" to "0/0 (0.0)", "110/2 (10.2)" to "0/0 (0.0)", "110/2 (10.2)" to "1/0 (0.0)"), server.sent)

        onNode(hasText("Undo last") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        assertEquals("110/2 (10.2)" to "0/0 (0.0)", server.sent.last())
        onNodeWithText("Server confirmed", substring = true).assertExists()
    }
}
