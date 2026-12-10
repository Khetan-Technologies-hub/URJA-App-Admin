package com.khetantechnologies.urjaadmin

import com.khetantechnologies.urjaadmin.model.AdminPlatform
import androidx.compose.ui.window.ComposeUIViewController
import com.khetantechnologies.urjaadmin.auth.AdminServices

/** Called from Swift with services built from the Swift Google sign-in bridge and Keychain store. */
fun MainViewController(services: AdminServices) = ComposeUIViewController { App(services, platform = AdminPlatform.IOS) }
