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
        AdminRole.entries.filter { it != AdminRole.OWNER }.forEach { role ->
            assertTrue(Section.ROLES !in visibleSections(role), "$role must not see roles")
        }
    }

    @Test
    fun bottomBarNeverExceedsFiveItems() {
        AdminRole.entries.forEach { assertTrue(visibleSections(it).size <= 5) }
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
            AdminRole.entries.map { it.labelKey } +
            MatchStatus.entries.map { it.labelKey }
        keys.forEach { assertTrue(it in EnglishStrings.strings, "Missing English text for $it") }
    }
}
