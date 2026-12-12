package com.khetantechnologies.urjaadmin.auth

import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.navigation.Section
import com.khetantechnologies.urjaadmin.navigation.canAccess
import com.khetantechnologies.urjaadmin.navigation.hasAdminAccess
import com.khetantechnologies.urjaadmin.navigation.visibleSections
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AdminClaimsTest {
    @Test
    fun knownRoleClaimWins() {
        assertEquals(AdminRole.DESK, resolveAdminRole(AdminClaims("u", organizer = true, roleClaim = "desk")))
        assertEquals(AdminRole.OWNER, resolveAdminRole(AdminClaims("u", roleClaim = "owner")))
        assertEquals(AdminRole.SCORER, resolveAdminRole(AdminClaims("u", organizer = true, roleClaim = "scorer")))
    }

    @Test
    fun coordinatorClaimAndSportIdsReachTheSession() {
        val claims = AdminClaims("u", roleClaim = "coordinator", sportIds = listOf("cricket", "chess"))
        assertEquals(AdminRole.COORDINATOR, resolveAdminRole(claims))
        val session = claims.toUserSession()
        assertEquals(AdminRole.COORDINATOR, session.role)
        assertEquals(listOf("cricket", "chess"), session.assignedSportIds)
    }

    @Test
    fun organizerWithoutRoleIsOrganiser() {
        val role = resolveAdminRole(AdminClaims("u", organizer = true))
        assertEquals(AdminRole.ORGANISER, role)
        assertTrue(canAccess(role, Section.MATCHES))
        assertFalse(com.khetantechnologies.urjaadmin.navigation.ContentPage.ROLES in com.khetantechnologies.urjaadmin.navigation.visibleContentPages(role))
    }

    @Test
    fun unknownRoleFallsBackToOrganizerFlag() {
        assertEquals(AdminRole.ORGANISER, resolveAdminRole(AdminClaims("u", organizer = true, roleClaim = "superuser")))
        assertNull(resolveAdminRole(AdminClaims("u", roleClaim = "superuser")))
    }

    @Test
    fun noClaimsMeansAccessDenied() {
        val role = resolveAdminRole(AdminClaims("u"))
        assertNull(role)
        assertFalse(hasAdminAccess(role))
        assertTrue(visibleSections(role).isEmpty())
        Section.entries.forEach { assertFalse(canAccess(role, it)) }
    }

    @Test
    fun decodesClaimsFromIdToken() {
        val token = fakeIdToken("abc") {
            put("email", "organiser@example.com")
            put("name", "Asha")
            put("organizer", true)
            put("role", "scorer")
        }
        val claims = IdTokenClaims.decode(token)
        assertEquals(
            AdminClaims("abc", "organiser@example.com", "Asha", organizer = true, roleClaim = "scorer"),
            claims,
        )
        assertEquals(AdminRole.SCORER, claims?.toUserSession()?.role)
    }

    @Test
    fun ignoresNonBooleanOrganizerAndMalformedTokens() {
        val token = fakeIdToken { put("organizer", "true") }
        assertEquals(false, IdTokenClaims.decode(token)?.organizer)
        assertNull(IdTokenClaims.decode("not-a-jwt"))
        assertNull(IdTokenClaims.decode("a.%%%.c"))
    }

    @Test
    fun storedSessionRoundTrips() {
        val stored = StoredSession("refresh", AdminClaims("u", "e@x.com", null, organizer = true, roleClaim = "owner"))
        assertEquals(stored, StoredSession.decode(stored.encode()))
        assertNull(StoredSession.decode("garbage"))
        assertNull(StoredSession.decode("""{"uid":"u"}"""))
    }
}
