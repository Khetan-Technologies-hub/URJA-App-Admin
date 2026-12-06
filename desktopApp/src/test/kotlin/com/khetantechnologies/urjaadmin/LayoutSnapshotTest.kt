package com.khetantechnologies.urjaadmin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import com.khetantechnologies.urjaadmin.ui.theme.UrjaTheme
import androidx.compose.ui.unit.Density
import com.khetantechnologies.urjaadmin.model.AdminRole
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
        snapshot("shell-phone", 390, 844) { App() }
        snapshot("shell-phone-font2x", 390, 844, fontScale = 2f) { App() }
        snapshot("shell-tablet", 800, 1000) { App() }
        snapshot("shell-desktop", 1280, 800) { App() }
        snapshot("shell-desktop-min", 360, 600) { App() }
        snapshot("shell-scorer", 1280, 800) { App(previewRole = AdminRole.SCORER) }
        snapshot("shell-no-role", 390, 844) { App(previewRole = null) }
    }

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
