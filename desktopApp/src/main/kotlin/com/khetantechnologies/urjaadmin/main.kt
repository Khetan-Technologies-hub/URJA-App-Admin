package com.khetantechnologies.urjaadmin

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import java.awt.Dimension

// Window sizes from docs/design-system.md → Layout and navigation.
private const val DEFAULT_WIDTH_DP = 1280
private const val DEFAULT_HEIGHT_DP = 800
private const val MIN_WIDTH_PX = 360
private const val MIN_HEIGHT_PX = 600

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = LocalizationRegistry.t(Strings.app_name),
        state = rememberWindowState(width = DEFAULT_WIDTH_DP.dp, height = DEFAULT_HEIGHT_DP.dp),
        resizable = true,
    ) {
        window.minimumSize = Dimension(MIN_WIDTH_PX, MIN_HEIGHT_PX)
        App()
    }
}
