package com.khetantechnologies.urjaadmin

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.khetantechnologies.urjaadmin.auth.AdminServices
import com.khetantechnologies.urjaadmin.auth.LoopbackGoogleSignIn
import com.khetantechnologies.urjaadmin.auth.OsCredentialTokenStore
import com.khetantechnologies.urjaadmin.config.FirebaseFunctionsConfig
import com.khetantechnologies.urjaadmin.fixtures.CsvFileTooLargeException
import com.khetantechnologies.urjaadmin.i18n.LocalizationRegistry
import com.khetantechnologies.urjaadmin.i18n.Strings
import java.awt.Dimension
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Properties

// Window sizes from docs/design-system.md → Layout and navigation.
private const val DEFAULT_WIDTH_DP = 1280
private const val DEFAULT_HEIGHT_DP = 800
private const val MIN_WIDTH_PX = 360
private const val MIN_HEIGHT_PX = 600

fun main() {
    val services = createServices()
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = LocalizationRegistry.t(Strings.app_name),
            state = rememberWindowState(width = DEFAULT_WIDTH_DP.dp, height = DEFAULT_HEIGHT_DP.dp),
            resizable = true,
        ) {
            window.minimumSize = Dimension(MIN_WIDTH_PX, MIN_HEIGHT_PX)
            App(services, desktop = true, pickCsv = { chooseCsv(window) })
        }
    }
}

/** The most a fixtures CSV may be; a bigger file is refused rather than read into memory. */
private const val MAX_CSV_BYTES = 1_000_000L

/**
 * The Schedule import's file chooser (#41): the system open dialog, then the file's text. `null` when
 * cancelled; throws [CsvFileTooLargeException] or an I/O error, which the screen reports.
 */
private suspend fun chooseCsv(parent: Frame): String? {
    val dialog = FileDialog(parent, LocalizationRegistry.t(Strings.schedule_import_file), FileDialog.LOAD).apply {
        setFilenameFilter { _, name -> name.endsWith(".csv", ignoreCase = true) }
        isVisible = true
    }
    val file = dialog.file?.let { File(dialog.directory, it) } ?: return null
    return withContext(Dispatchers.IO) {
        if (file.length() > MAX_CSV_BYTES) throw CsvFileTooLargeException()
        file.readText()
    }
}

/** Settings come from the build-generated `urja-config.properties` (see desktopApp/build.gradle.kts). */
private fun createServices(): AdminServices {
    val settings = Properties().apply {
        Thread.currentThread().contextClassLoader.getResourceAsStream("urja-config.properties")?.use { load(it) }
    }
    fun setting(key: String): String = settings.getProperty(key).orEmpty().trim()
    return AdminServices(
        config = FirebaseFunctionsConfig.fromSettings(
            projectId = setting("urja.firebase.projectId"),
            region = setting("urja.firebase.region"),
            apiKey = setting("urja.firebase.apiKey"),
            emulatorBaseUrl = setting("urja.functionsEmulatorUrl"),
            authEmulatorUrl = setting("urja.authEmulatorUrl"),
        ),
        google = LoopbackGoogleSignIn(
            clientId = setting("urja.google.desktopClientId"),
            clientSecret = setting("urja.google.desktopClientSecret"),
        ),
        store = OsCredentialTokenStore(),
    )
}
