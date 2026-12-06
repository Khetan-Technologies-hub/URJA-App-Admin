package com.khetantechnologies.urjaadmin

import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = LocalizationRegistry.t(Strings.app_name),
    ) {
        App()
    }
}