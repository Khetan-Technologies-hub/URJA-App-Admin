package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import com.khetantechnologies.urjaadmin.announcements.AnnouncementError
import com.khetantechnologies.urjaadmin.announcements.AnnouncementException
import com.khetantechnologies.urjaadmin.announcements.AnnouncementSendResult
import com.khetantechnologies.urjaadmin.announcements.MatchAnnouncementPreview
import com.khetantechnologies.urjaadmin.announcements.MatchAnnouncementRepository
import com.khetantechnologies.urjaadmin.announcements.MatchAnnouncementStore
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.matches.FixturesStore
import com.khetantechnologies.urjaadmin.matches.MatchRepository
import com.khetantechnologies.urjaadmin.matches.MatchUpdateRepository
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.ui.matches.MatchesScreen
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals

/** Clicks through the match announcement flow (ticket #9) against a fake server. */
@OptIn(ExperimentalTestApi::class)
class AnnouncementUiTest {
    private val match = AdminMatch(
        sportId = "hockey",
        id = "m9", sport = "Hockey", stage = "Final", dayLabel = "Day 2 · 19 Feb", startTimeLabel = "04:30 PM IST",
        venueName = "Turf", teamA = "North Campus", teamAShort = "NCC", teamB = "River Valley", teamBShort = "RVC",
    )

    private class FakeAnnouncements(private val venueVerified: Boolean) : MatchAnnouncementRepository {
        val saves = AtomicInteger()
        val sends = AtomicInteger()
        var savedTitle: String? = null
        override suspend fun preview(matchId: String): MatchAnnouncementPreview {
            if (!venueVerified) throw AnnouncementException(AnnouncementError.NO_VENUE_LOCATION, "no location")
            return MatchAnnouncementPreview(matchId, "Hockey · Final: NCC vs RVC", "North Campus vs River Valley — Fri 19 Feb, 4:30 PM IST at Turf.")
        }
        override suspend fun saveDraft(preview: MatchAnnouncementPreview, platform: AdminPlatform, id: String?): String {
            saves.incrementAndGet()
            savedTitle = preview.title
            return "a1"
        }
        override suspend fun send(id: String, platform: AdminPlatform): AnnouncementSendResult {
            sends.incrementAndGet()
            return AnnouncementSendResult(id, "SENT", delivered = 120, failed = 4, alreadySent = false)
        }
    }

    private fun ComposeUiTest.show(announcements: MatchAnnouncementRepository, role: AdminRole = AdminRole.ORGANISER) {
        val server = object : MatchRepository, MatchUpdateRepository {
            override suspend fun getMatches() = listOf(match)
            override suspend fun startMatch(matchId: String) = Unit
            override suspend fun publishLiveScore(matchId: String, scoreA: String, scoreB: String) = Unit
            override suspend fun publishFinalResult(matchId: String, scoreA: String, scoreB: String, officialWinner: String, officialBonusAnswers: Map<String, String>) = Unit
        }
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.EXPANDED) {
                    MatchesScreen(
                        FixturesStore(server),
                        UserSession("u1", "org@example.com", "Org", role, assignedSportIds = listOf("hockey")),
                        desktop = true,
                        updates = server,
                        announcements = MatchAnnouncementStore(announcements, AdminPlatform.DESKTOP),
                    )
                }
            }
        }
        waitForText("North Campus")
        onAllNodesWithText("North Campus").onLast().performClick()
    }

    private fun ComposeUiTest.waitForText(text: String) {
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun ComposeUiTest.click(text: String) {
        onAllNodesWithText(text).onLast().performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test
    fun previewThenConfirmThenTheServersCounts() {
        val fake = FakeAnnouncements(venueVerified = true)
        runComposeUiTest {
            show(fake)
            click("Announce match…")
            waitForText("Hockey · Final: NCC vs RVC")
            onNodeWithText("can't be edited here", substring = true).assertExists()

            // Send asks for confirmation first; nothing is sent until then.
            click("Send announcement")
            waitForText("can't be undone")
            assertEquals(0, fake.saves.get() + fake.sends.get())
            click("Yes, send it now")
            waitForText("Sent by the server to 120 devices · 4 failed")
            assertEquals(1 to 1, fake.saves.get() to fake.sends.get())
            assertEquals("Hockey · Final: NCC vs RVC", fake.savedTitle, "the server's copy is sent unchanged")
        }
    }

    @Test
    fun aVenueWithoutLocationCantBeAnnounced() {
        val fake = FakeAnnouncements(venueVerified = false)
        runComposeUiTest {
            show(fake)
            click("Announce match…")
            waitForText("no verified location")
            assertEquals(0, onAllNodesWithText("Send announcement").fetchSemanticsNodes().size)
        }
    }

    @Test
    fun scorersDontSeeTheAction() {
        runComposeUiTest {
            show(FakeAnnouncements(venueVerified = true), role = AdminRole.SCORER)
            waitForText("Start match")
            assertEquals(0, onAllNodesWithText("Announce match…").fetchSemanticsNodes().size)
        }
    }
}
