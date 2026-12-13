package com.khetantechnologies.urjaadmin.navigation

import com.khetantechnologies.urjaadmin.i18n.EnglishStrings
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.MatchStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SectionVisibilityTest {

    @Test
    fun noRoleSeesNoSections() {
        assertTrue(visibleSections(null).isEmpty())
    }

    @Test
    fun ownerSeesEverySectionInOrder() {
        assertEquals(Section.entries.toList(), visibleSections(AdminRole.OWNER))
    }

    @Test
    fun scorerSeesOnlyMatches() {
        assertEquals(listOf(Section.MATCHES), visibleSections(AdminRole.SCORER))
    }

    @Test
    fun deskSeesOnlyRedemption() {
        assertEquals(listOf(Section.REDEMPTION), visibleSections(AdminRole.DESK))
    }

    @Test
    fun onlyOwnerManagesRoles() {
        assertTrue(ContentPage.ROLES in visibleContentPages(AdminRole.OWNER))
        AdminRole.entries.filter { it != AdminRole.OWNER }.forEach { role ->
            assertTrue(ContentPage.ROLES !in visibleContentPages(role), "$role must not see roles")
        }
    }

    @Test
    fun coordinatorSeesMatchesScheduleAndContentWithTheirPagesOnly() {
        assertEquals(listOf(Section.MATCHES, Section.SCHEDULE, Section.CONTENT), visibleSections(AdminRole.COORDINATOR))
        assertEquals(listOf(ContentPage.EVENTS, ContentPage.TEAMS), visibleContentPages(AdminRole.COORDINATOR))
    }

    @Test
    fun onlyTheOwnerAssignsCoordinators() {
        assertTrue(ContentPage.COORDINATORS in visibleContentPages(AdminRole.OWNER))
        AdminRole.entries.filter { it != AdminRole.OWNER }.forEach { role ->
            assertTrue(ContentPage.COORDINATORS !in visibleContentPages(role), "$role must not see coordinators")
        }
    }

    @Test
    fun onlyOwnersAndOrganisersSeeFullContent() {
        assertEquals(ContentPage.entries.filter { it != ContentPage.ROLES && it != ContentPage.COORDINATORS }, visibleContentPages(AdminRole.ORGANISER))
        listOf(AdminRole.SCORER, AdminRole.DESK, AdminRole.VIEWER, null).forEach { role ->
            assertTrue(Section.CONTENT !in visibleSections(role))
            assertTrue(visibleContentPages(role).isEmpty())
        }
    }

    @Test
    fun scheduleFollowsMatchesAndIsForRolesThatScheduleFixtures() {
        assertEquals(Section.SCHEDULE, Section.entries[1])
        listOf(AdminRole.OWNER, AdminRole.ORGANISER, AdminRole.COORDINATOR).forEach { assertTrue(Section.SCHEDULE in visibleSections(it)) }
        listOf(AdminRole.SCORER, AdminRole.DESK, AdminRole.VIEWER, null).forEach { assertTrue(Section.SCHEDULE !in visibleSections(it)) }
    }

    @Test
    fun bottomBarNeverExceedsFiveItems() {
        AdminRole.entries.forEach { assertTrue(bottomBarSections(it).size <= 5, "$it") }
        assertEquals(5, bottomBarSections(AdminRole.OWNER).size)
        assertTrue(Section.SCHEDULE !in bottomBarSections(AdminRole.OWNER))
    }

    @Test
    fun scheduleIsReachedFromMatchesOnCompactWidths() {
        listOf(AdminRole.OWNER, AdminRole.ORGANISER, AdminRole.COORDINATOR).forEach { assertTrue(scheduleFromMatches(it), "$it") }
        listOf(AdminRole.SCORER, AdminRole.DESK, AdminRole.VIEWER, null).forEach { assertTrue(!scheduleFromMatches(it), "$it") }
    }

    @Test
    fun roleClaimMapping() {
        assertEquals(AdminRole.ORGANISER, AdminRole.fromClaim("organiser"))
        assertNull(AdminRole.fromClaim("admin"))
        assertNull(AdminRole.fromClaim(null))
    }

    @Test
    fun everyKeyHasEnglishText() {
        val keys = Section.entries.map { it.titleKey } +
            ContentPage.entries.flatMap { listOf(it.titleKey, it.bodyKey) } +
            AdminRole.entries.map { it.labelKey } +
            MatchStatus.entries.map { it.labelKey }
        keys.forEach { assertTrue(it in EnglishStrings.strings, "Missing English text for $it") }
    }
}
