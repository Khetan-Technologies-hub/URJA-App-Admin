package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.Composable
import com.khetantechnologies.urjaadmin.model.AdminRole
import com.khetantechnologies.urjaadmin.ui.shell.AppShell
import com.khetantechnologies.urjaadmin.ui.theme.UrjaAdminTheme

/**
 * Shared root for Android, iOS and Desktop. Until sign-in lands the shell starts with a preview
 * role; afterwards the role comes from the signed-in user's `role` claim.
 */
@Composable
fun App(previewRole: AdminRole? = AdminRole.OWNER) {
    UrjaAdminTheme {
        AppShell(initialRole = previewRole)
    }
}
