package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import androidx.compose.ui.unit.Density
import com.khetantechnologies.urjaadmin.auth.SignInError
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

    private fun snapshot(name: String, width: Int, height: Int, fontScale: Float = 1f, content: @Composable () -> Unit) {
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

    @Composable
    private fun Themed(content: @Composable () -> Unit) = UrjaAdminTheme { content() }

    @Test
    fun componentGallery() {
        snapshot("gallery-phone", 390, 2400) { Gallery(WindowWidthClass.COMPACT) }
        snapshot("gallery-phone-font2x", 390, 3600, fontScale = 2f) { Gallery(WindowWidthClass.COMPACT) }
        snapshot("gallery-desktop", 1280, 1800) { Gallery(WindowWidthClass.EXPANDED) }
    }

    @Composable
    private fun Gallery(widthClass: WindowWidthClass) {
        UrjaAdminTheme {
            CompositionLocalProvider(LocalWindowWidthClass provides widthClass) {
                ComponentGallery(Modifier.background(UrjaTheme.colors.background))
            }
        }
    }
}
