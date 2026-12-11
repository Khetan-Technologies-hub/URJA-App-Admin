package com.khetantechnologies.urjaadmin

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import com.khetantechnologies.urjaadmin.leaderboard.LeaderboardRepository
import com.khetantechnologies.urjaadmin.leaderboard.LeaderboardStore
import com.khetantechnologies.urjaadmin.leaderboard.parseLeaderboards
import com.khetantechnologies.urjaadmin.ui.leaderboard.LeaderboardScreen
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Leaderboard section (ticket #10) shows the server's leader and boards in leaderboard points. */
@OptIn(ExperimentalTestApi::class)
class LeaderboardUiTest {
    private fun repository(json: String) = object : LeaderboardRepository {
        override suspend fun getLeaderboards() = parseLeaderboards(Json.parseToJsonElement(json))!!
    }

    @Test
    fun showsTheLeaderAndBothBoards() = runComposeUiTest {
        val repository = repository(
            """{"individual":[{"rank":1,"displayName":"Asha","college":"TIET","totalPoints":550},{"rank":2,"displayName":"Ravi","college":"PEC","totalPoints":150}],
            "colleges":[{"rank":1,"college":"TIET","totalPoints":650,"members":2}]}""",
        )
        setContent { UrjaAdminTheme { LeaderboardScreen(LeaderboardStore(repository)) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Current leader")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Leaderboard points: 550").assertExists()
        onNodeWithText("#2 Ravi").assertExists()
        onNodeWithText("#1 TIET").assertExists()
        onNodeWithText("Wallet balances aren't shown", substring = true).assertExists()
        assertEquals(0, onAllNodesWithText("availablePoints", substring = true).fetchSemanticsNodes().size)
    }

    /** Tied athletes share a rank and can share a name ("Athlete" is the server's default). */
    @Test
    fun tiedLeadersWithTheSameNameAreAllShown() = runComposeUiTest {
        val repository = repository(
            """{"individual":[{"rank":1,"displayName":"Athlete","college":"TIET","totalPoints":100},
            {"rank":1,"displayName":"Athlete","college":"PEC","totalPoints":100}],
            "colleges":[{"rank":1,"college":"PEC","totalPoints":100,"members":1},{"rank":1,"college":"TIET","totalPoints":100,"members":1}]}""",
        )
        setContent { UrjaAdminTheme { LeaderboardScreen(LeaderboardStore(repository)) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Joint leaders")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Leaderboard points: 100").assertExists()
        assertEquals(2, onAllNodesWithText("#1 Athlete").fetchSemanticsNodes().size)
    }

    @Test
    fun beforeAnyGradingTheBoardsSaySoOnce() = runComposeUiTest {
        setContent { UrjaAdminTheme { LeaderboardScreen(LeaderboardStore(repository("""{"individual":[],"colleges":[]}"""))) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Current leader")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, onAllNodesWithText("No predictions have been graded yet.").fetchSemanticsNodes().size)
        assertEquals(0, onAllNodesWithText("Top 10 athletes").fetchSemanticsNodes().size)
    }
}
