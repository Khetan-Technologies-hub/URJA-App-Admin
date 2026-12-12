package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import com.khetantechnologies.urjaadmin.data.AdminCallError
import com.khetantechnologies.urjaadmin.data.AdminCallException
import com.khetantechnologies.urjaadmin.model.AdminPlatform
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.model.UserSession
import com.khetantechnologies.urjaadmin.roles.AdminUser
import com.khetantechnologies.urjaadmin.roles.AuditEntry
import com.khetantechnologies.urjaadmin.roles.AuditPage
import com.khetantechnologies.urjaadmin.roles.RoleChangeResult
import com.khetantechnologies.urjaadmin.roles.RolesRepository
import com.khetantechnologies.urjaadmin.roles.RolesStore
import com.khetantechnologies.urjaadmin.ui.roles.RolesScreen
import com.khetantechnologies.urjaadmin.ui.theme.LocalWindowWidthClass
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme
import com.khetantechnologies.urjaadmin.ui.theme.WindowWidthClass
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Clicks through the Roles screen (ticket #18) against an in-memory server with the same rules as
 * `setAdminRole`: grant a role through the confirmation dialog, see it confirmed and audited,
 * revoke it, and see an unknown account refused with the server's message.
 */
@OptIn(ExperimentalTestApi::class)
class RolesScreenUiTest {
    private val owner = UserSession("u-owner", "owner@example.test", "Owner", AdminRole.OWNER)

    private class FakeServer : RolesRepository {
        val accounts = mutableMapOf("owner@example.test" to "u-owner", "new@example.test" to "u-new")
        val users = linkedMapOf("u-owner" to AdminUser("u-owner", "owner@example.test", AdminRole.OWNER, true))
        val audit = mutableListOf<AuditEntry>()
        val platforms = mutableListOf<AdminPlatform>()
        val reasons = mutableListOf<String?>()

        override suspend fun listAdminUsers(): List<AdminUser> = users.values.toList()

        override suspend fun setAdminRole(email: String, role: AdminRole?, platform: AdminPlatform, reason: String?): RoleChangeResult {
            platforms += platform
            reasons += reason
            val uid = accounts[email.lowercase()]
                ?: throw AdminCallException(AdminCallError.NOT_FOUND, "No account uses that email yet. Ask them to sign in once, then try again.")
            val before = users[uid]
            users[uid] = AdminUser(uid, email, role, role != null)
            audit.add(
                0,
                AuditEntry(
                    "a${audit.size}", "u-owner", "owner@example.test", AdminRole.OWNER, platform.wireValue,
                    "setAdminRole", "adminUsers/$uid", null, null, reason, 1_796_790_600_000L,
                ),
            )
            return RoleChangeResult(uid, role, before?.role != role)
        }

        override suspend fun getAuditLog(pageSize: Int, pageToken: String?): AuditPage = AuditPage(audit.toList(), null)
    }

    private fun androidx.compose.ui.test.ComposeUiTest.emailField() = onAllNodes(hasSetTextAction()).onFirst()
    private fun androidx.compose.ui.test.ComposeUiTest.reasonField() = onAllNodes(hasSetTextAction())[1]

    @Test
    fun grantRevokeAndRefusalAreShownOnlyFromServerAnswers() = runComposeUiTest {
        val server = FakeServer()
        val store = RolesStore(server, AdminPlatform.DESKTOP)
        setContent {
            UrjaAdminTheme {
                CompositionLocalProvider(LocalWindowWidthClass provides WindowWidthClass.EXPANDED) {
                    RolesScreen(store, owner, desktop = true)
                }
            }
        }
        waitForIdle()
        onNodeWithText("owner@example.test").assertExists()

        // Grant a role to a new account, through the dialog. Only Owner, Desk and Viewer are offered.
        onNodeWithText("Sport organiser").assertDoesNotExist()
        onNodeWithText("Sports coordinator").assertDoesNotExist()
        onNodeWithText("Organiser").assertDoesNotExist()
        emailField().performTextReplacement("New@Example.test")
        reasonField().performTextReplacement("fest day")
        onNodeWithText("Viewer").performClick()
        onNodeWithText("Save role").performClick()
        onNodeWithText("Give new@example.test the Viewer role?").assertExists()
        onAllNodesWithText("Save role").onLast().performClick()
        waitForIdle()
        onNodeWithText("Saved: new@example.test is now Viewer", substring = true).assertExists()
        assertEquals(listOf(AdminPlatform.DESKTOP), server.platforms)
        assertEquals(AdminRole.VIEWER, server.users.getValue("u-new").role)
        assertEquals(listOf<String?>("fest day"), server.reasons)
        // A confirmed change clears the reason, so it can't be sent again with the next change.
        onNodeWithText("fest day").assertDoesNotExist()

        // The owner can't demote themself: the shared rule disables Save before the server is asked.
        emailField().performTextReplacement("owner@example.test")
        onNodeWithText("Desk").performClick()
        onNodeWithText("You can't remove or lower your own owner role. Ask another owner.").assertExists()
        onAllNodesWithText("Save role").onFirst().assertIsNotEnabled()

        // Revoke from the list. A reason left in the grant form must not be recorded for the revoke.
        emailField().performTextReplacement("")
        reasonField().performTextReplacement("note for a later grant")
        onNode(hasScrollAction()).performScrollToNode(hasText("Remove role"))
        // A semantics click: the row can sit at the window edge, where an injected mouse click is lost.
        onNodeWithText("Remove role").performSemanticsAction(SemanticsActions.OnClick)
        onNodeWithText("Remove new@example.test's admin role?").assertExists()
        onAllNodesWithText("Remove role").onLast().performClick()
        waitForIdle()
        onNodeWithText("Saved: new@example.test's role was removed", substring = true).assertExists()
        assertEquals("", server.reasons.last())
        onNode(hasScrollAction()).performScrollToNode(hasText("Revoked"))
        onNodeWithText("Revoked").assertExists()
        onNode(hasScrollAction()).performScrollToIndex(0)
        waitForIdle()

        // An account that never signed in is refused, with the server's message.
        emailField().performTextReplacement("nobody@example.test")
        onNodeWithText("Viewer").performSemanticsAction(SemanticsActions.OnClick)
        onNodeWithText("Save role").performSemanticsAction(SemanticsActions.OnClick)
        onNodeWithText("Give nobody@example.test the Viewer role?").assertExists()
        onAllNodesWithText("Save role").onLast().performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        onNodeWithText("No account uses that email yet", substring = true).assertExists()
        assertEquals(3, server.platforms.size)

        // Both changes appear in the audit log.
        onNodeWithText("Audit log").performClick()
        waitForIdle()
        assertEquals(2, onAllNodesWithText("setAdminRole").fetchSemanticsNodes().size - 1)
    }
}
