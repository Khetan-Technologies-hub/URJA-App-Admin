package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import androidx.compose.ui.unit.Density
import com.khetantechnologies.urjaadmin.auth.SignInError
import com.khetantechnologies.urjaadmin.matches.FixturesStore
import com.khetantechnologies.urjaadmin.matches.MatchLoadError
import com.khetantechnologies.urjaadmin.matches.MatchLoadException
import com.khetantechnologies.urjaadmin.matches.MatchRepository
import com.khetantechnologies.urjaadmin.matches.ConfirmedUpdate
import com.khetantechnologies.urjaadmin.matches.MatchAction
import com.khetantechnologies.urjaadmin.matches.MatchUpdateError
import com.khetantechnologies.urjaadmin.matches.MatchUpdateState
import com.khetantechnologies.urjaadmin.ui.matches.MatchPanel
import com.khetantechnologies.urjaadmin.model.AdminMatch
import com.khetantechnologies.urjaadmin.model.MatchStatus
import kotlinx.coroutines.runBlocking
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.ui.auth.AccessDeniedScreen
import com.khetantechnologies.urjaadmin.ui.auth.SignInScreen
import com.khetantechnologies.urjaadmin.ui.shell.AppShell
import com.khetantechnologies.urjaadmin.ui.screens.ComponentGallery
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Renders the shell and the component gallery offscreen at phone, tablet, desktop and minimum
 * window sizes, plus 2x font scale, and writes PNGs to `build/layout-snapshots` for review.
 * It fails only if a frame cannot be rendered.
 */
class LayoutSnapshotTest {
    private val outDir = File("build/layout-snapshots").apply { mkdirs() }

    /** Read by [Themed]; every snapshot renders once in Paper and once in Floodlight (`-dark`). */
    private var dark = false

    private fun snapshot(name: String, width: Int, height: Int, fontScale: Float = 1f, content: @Composable () -> Unit) {
        dark = false
        render(name, width, height, fontScale, content)
        dark = true
        render("$name-dark", width, height, fontScale, content)
    }

    private fun render(name: String, width: Int, height: Int, fontScale: Float, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(width, height, Density(1f, fontScale), content = content)
        try {
            scene.render()
            val image = scene.render(nanoTime = 1_000_000_000L)
            val png = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
            File(outDir, "$name.png").writeBytes(png)
            assertTrue(png.isNotEmpty())
        } finally {
            scene.close()
        }
    }

    @Test
    fun shellAtEveryWidthClass() {
        snapshot("shell-phone", 390, 844) { Shell(AdminRole.OWNER) }
        snapshot("shell-phone-font2x", 390, 844, fontScale = 2f) { Shell(AdminRole.OWNER) }
        snapshot("shell-phone-landscape", 844, 390) { Shell(AdminRole.OWNER) }
        snapshot("shell-tablet-portrait", 800, 1280) { Shell(AdminRole.OWNER) }
        snapshot("shell-tablet-landscape", 1280, 800) { Shell(AdminRole.OWNER) }
        snapshot("shell-tablet-landscape-font2x", 1280, 800, fontScale = 2f) { Shell(AdminRole.OWNER) }
        snapshot("shell-desktop", 1280, 800) { Shell(AdminRole.OWNER, desktop = true) }
        snapshot("shell-desktop-medium", 800, 1000) { Shell(AdminRole.OWNER, desktop = true) }
        snapshot("shell-desktop-min", 360, 600) { Shell(AdminRole.OWNER, desktop = true) }
        snapshot("shell-scorer", 1280, 800) { Shell(AdminRole.SCORER, desktop = true) }
        snapshot("shell-organiser-offline", 390, 844) { Shell(AdminRole.ORGANISER, stale = true) }
    }

    @Test
    fun signInAndAccessDenied() {
        snapshot("sign-in-phone", 390, 844) { Themed { SignInScreen(false, null, false, {}, {}) } }
        snapshot("sign-in-phone-font2x", 390, 844, fontScale = 2f) { Themed { SignInScreen(false, SignInError.OFFLINE, false, {}, {}) } }
        snapshot("sign-in-desktop-waiting", 1280, 800) { Themed { SignInScreen(true, null, true, {}, {}) } }
        snapshot("sign-in-desktop-min-cancelled", 360, 600) { Themed { SignInScreen(false, SignInError.CANCELLED, true, {}, {}) } }
        snapshot("access-denied-phone", 390, 844) {
            Themed { AccessDeniedScreen(UserSession("u", "athlete@example.com"), false, null, {}, {}) }
        }
        snapshot("access-denied-desktop-error", 1280, 800) {
            Themed { AccessDeniedScreen(UserSession("u", "athlete@example.com"), false, SignInError.OFFLINE, {}, {}) }
        }
    }

    @Composable
    private fun Shell(role: AdminRole, stale: Boolean = false, desktop: Boolean = false) = Themed {
        AppShell(UserSession("u", "asha@example.com", "Asha Rao", role), stale = stale, desktop = desktop)
    }

    @Test
    fun fixtureList() {
        snapshot("fixtures-phone", 390, 1400) { Fixtures(loadedStore(), desktop = false) }
        snapshot("fixtures-phone-font2x", 390, 1800, fontScale = 2f) { Fixtures(loadedStore(), desktop = false) }
        snapshot("fixtures-phone-stale", 390, 1000) { Fixtures(loadedStore(failAfter = true), desktop = false) }
        snapshot("fixtures-desktop", 1280, 900) { Fixtures(loadedStore(), desktop = true) }
        snapshot("fixtures-desktop-medium", 800, 1000) { Fixtures(loadedStore(failAfter = true), desktop = true) }
        snapshot("fixtures-desktop-error", 1280, 800) { Fixtures(failedStore(), desktop = true) }
        snapshot("fixtures-desktop-empty", 1280, 800) { Fixtures(loadedStore(emptyList()), desktop = true) }
    }

    private val sampleFixtures = listOf(
        AdminMatch("m1", "Football", "Quarter-Final 1", 1, "Day 1 · 12 Feb", "10:00 AM IST", venueName = "Main ground",
            teamA = "North Campus College", teamAShort = "NCC", teamB = "River Valley College", teamBShort = "RVC",
            scoreA = "2", scoreB = "2", status = MatchStatus.COMPLETED, officialWinner = "North Campus College"),
        AdminMatch("m2", "Basketball", "Semi-Final", 1, "Day 1 · 12 Feb", "04:30 PM IST", venueName = "Court 2",
            teamA = "Hillside Institute", teamAShort = "HIL", teamB = "Lakeview College", teamBShort = "LVC",
            scoreA = "42", scoreB = "38", status = MatchStatus.LIVE, clockOrDetail = "Q3 · 04:12"),
        AdminMatch("m3", "Kabaddi", "League", 1, "Day 1 · 12 Feb", "06:00 PM IST", venueName = "Indoor arena",
            teamA = "Eastgate College", teamAShort = "EGC", teamB = "Sunrise Academy", teamBShort = "SRA"),
        AdminMatch("m4", "Football", "Semi-Final 1", 2, "Day 2 · 13 Feb", "09:00 AM IST", venueName = "Main ground",
            teamA = "North Campus College", teamAShort = "NCC", teamB = "Hillside Institute", teamBShort = "HIL"),
        AdminMatch("m5", "Cricket", "Final", 2, "Day 2 · 13 Feb", "02:00 PM IST", venueName = "Cricket ground",
            teamA = "Lakeview College", teamAShort = "LVC", teamB = "Sunrise Academy", teamBShort = "SRA"),
    )

    /** A store that has loaded [matches]; with [failAfter], a later refresh failed offline. */
    private fun loadedStore(matches: List<AdminMatch> = sampleFixtures, failAfter: Boolean = false): FixturesStore {
        var calls = 0
        val store = FixturesStore(object : MatchRepository {
            override suspend fun getMatches(): List<AdminMatch> =
                if (calls++ == 0) matches else throw MatchLoadException(MatchLoadError.OFFLINE)
        }, nowMillis = { 1_739_335_920_000 }) // 10:22 AM IST
        runBlocking {
            store.refresh()
            if (failAfter) store.refresh()
        }
        return store
    }

    private fun failedStore(): FixturesStore {
        val store = FixturesStore(object : MatchRepository {
            override suspend fun getMatches(): List<AdminMatch> = throw MatchLoadException(MatchLoadError.DATA_PROBLEM)
        })
        runBlocking { store.refresh() }
        return store
    }

    @Composable
    private fun Fixtures(store: FixturesStore, desktop: Boolean) = Themed {
        AppShell(
            UserSession("u", "asha@example.com", "Asha Rao", AdminRole.ORGANISER),
            desktop = desktop,
            fixtures = store,
        )
    }

    @Test
    fun matchPanel() {
        val upcoming = sampleFixtures.first { it.id == "m3" }
        val live = sampleFixtures.first { it.id == "m2" }
        val confirmed = ConfirmedUpdate("m2", MatchAction.SCORE, MatchStatus.LIVE, "42", "38", 1_739_335_920_000)
        val ok = MatchUpdateState(lastConfirmed = confirmed)
        val stale = ok.copy(error = MatchUpdateError.INVALID_TRANSITION, serverMessage = "Cannot transition match from COMPLETED to LIVE.")
        snapshot("match-panel-phone-upcoming", 390, 844) { Panel(upcoming, MatchUpdateState()) }
        snapshot("match-panel-phone-live", 390, 1100) { Panel(live, ok) }
        snapshot("match-panel-phone-live-font2x", 390, 2000, fontScale = 2f) { Panel(live, ok) }
        snapshot("match-panel-phone-stale-error", 390, 1200) { Panel(live, stale) }
        snapshot("match-panel-desktop-pane", 400, 900) { Panel(live, MatchUpdateState()) }
        snapshot("match-panel-viewer", 390, 600) { Panel(live, MatchUpdateState(), AdminRole.VIEWER) }
    }

    @Composable
    private fun Panel(match: AdminMatch, state: MatchUpdateState, role: AdminRole = AdminRole.SCORER) = Themed {
        MatchPanel(
            match = match,
            role = role,
            state = state,
            onStart = {},
            onPublishScore = { _, _ -> },
            onEdit = {},
            onClose = {},
            modifier = Modifier.background(UrjaTheme.colors.surface),
        )
    }

    @Composable
    private fun Themed(content: @Composable () -> Unit) = UrjaAdminTheme(dark = dark) { content() }

    @Test
    fun componentGallery() {
        snapshot("gallery-phone", 390, 2400) { Gallery(WindowWidthClass.COMPACT) }
        snapshot("gallery-phone-font2x", 390, 3600, fontScale = 2f) { Gallery(WindowWidthClass.COMPACT) }
        snapshot("gallery-desktop", 1280, 1800) { Gallery(WindowWidthClass.EXPANDED) }
    }

    @Composable
    private fun Gallery(widthClass: WindowWidthClass) {
        UrjaAdminTheme(dark = dark) {
            CompositionLocalProvider(LocalWindowWidthClass provides widthClass) {
                ComponentGallery(Modifier.background(UrjaTheme.colors.background))
            }
        }
    }
}
