package com.khetantechnologies.urjaadmin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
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
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/**
 * Renders the live scoreboard (#21, restyled in #39) on a phone and on a wide Desktop window, in
 * Paper and Floodlight, to `build/layout-snapshots` for review. It opens the match through the real
 * Matches screen, so the phone shot is the bottom sheet, its own root.
 */
@OptIn(ExperimentalTestApi::class)
class ScoreboardSnapshotTest {
    private val outDir = File("build/layout-snapshots").apply { mkdirs() }

    private class Server(var match: AdminMatch) : MatchRepository, MatchUpdateRepository {
        override suspend fun getMatches() = listOf(match)
        override suspend fun startMatch(matchId: String) = Unit
        override suspend fun publishFinalResult(matchId: String, scoreA: String, scoreB: String, officialWinner: String, officialBonusAnswers: Map<String, String>) = Unit
        override suspend fun publishLiveScore(matchId: String, scoreA: String, scoreB: String) = Unit
    }

    private fun shot(name: String, dark: Boolean, desktop: Boolean) =
        runDesktopComposeUiTest(if (desktop) 1280 else 390, if (desktop) 800 else 844) {
        val server = Server(
            AdminMatch(
                id = "m1", sport = "Cricket", dayNumber = 1, teamA = "North Campus College", teamAShort = "NCC",
                teamB = "River Valley College", teamBShort = "RVC", scoreA = "104/2 (10.1)", scoreB = "0/0 (0.0)",
                status = MatchStatus.LIVE, sportId = "cricket",
            ),
        )
        val scorer = UserSession("u1", "scorer@x.test", role = AdminRole.SCORER, assignedSportIds = listOf("cricket"))
        val definitions = ScoringDefinitionsStore { listOf(SportScoring("cricket", "Cricket", ScoringPresets.all.getValue("cricket"))) }
        setContent {
            UrjaAdminTheme(dark = dark) {
                Box(Modifier.fillMaxSize().background(UrjaTheme.colors.background)) {
                    CompositionLocalProvider(LocalWindowWidthClass provides if (desktop) WindowWidthClass.EXPANDED else WindowWidthClass.COMPACT) {
                        MatchesScreen(FixturesStore(server), scorer, desktop = desktop, updates = server, definitions = definitions)
                    }
                }
            }
        }
        waitForIdle()
        onAllNodesWithText("North Campus", substring = true).onFirst().performClick()
        waitForIdle()
        val root = onAllNodes(isRoot()).fetchSemanticsNodes().size - 1
        ImageIO.write(onAllNodes(isRoot())[root].captureToImage().toAwtImage(), "png", File(outDir, "$name.png"))
    }

    @Test fun phonePaper() = shot("scoreboard-phone", dark = false, desktop = false)
    @Test fun phoneFloodlight() = shot("scoreboard-phone-dark", dark = true, desktop = false)
    @Test fun desktopPaper() = shot("scoreboard-desktop", dark = false, desktop = true)
    @Test fun desktopFloodlight() = shot("scoreboard-desktop-dark", dark = true, desktop = true)
}
