package com.example.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.ThemeMode
import com.example.ui.screens.LiteModelCardBody
import com.example.ui.screens.LiteModelUi
import com.example.ui.theme.AmanTheme
import com.example.ui.theme.PaperPalette
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** كارت موديل لايت (١٢٠ ميجا) في حالاته: مش منزّل، بينزّل، وقف، جاهز. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xhdpi")
class LiteModelRenderTest {

    @get:Rule
    val rule = createComposeRule()

    private fun shoot(name: String, ui: LiteModelUi, theme: ThemeMode = ThemeMode.LIGHT) {
        rule.setContent {
            AmanTheme(themeMode = theme, language = AppLanguage.AR) {
                Box(Modifier.fillMaxSize().background(PaperPalette.paper), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.fillMaxWidth().padding(16.dp)) {
                        LiteModelCardBody(ui = ui, onDownload = {}, onRemove = {})
                    }
                }
            }
        }
        rule.waitForIdle()
        val view = (rule.onRoot().fetchSemanticsNode().root as? ViewRootForTest)?.view ?: return
        val dir = File("/tmp/aman-shots").apply { mkdirs() }
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(1400, android.view.View.MeasureSpec.AT_MOST)
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val bmp = Bitmap.createBitmap(view.measuredWidth, view.measuredHeight, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        FileOutputStream(File(dir, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun idle() {
        shoot("lite-idle.png", LiteModelUi())
        rule.onNodeWithTag("whisper_card").assertExists()
        rule.onNodeWithTag("whisper_download").assertExists()
    }

    @Test
    fun downloading() {
        val ui = LiteModelUi(busy = true, done = 48_600_000L, total = 118_400_000L)
        shoot("lite-downloading.png", ui)
        rule.onNodeWithTag("whisper_progress").assertExists()
    }

    @Test
    fun failed() = shoot("lite-failed.png", LiteModelUi(failed = true, done = 12_300_000L, total = 118_400_000L))

    @Test
    fun ready() {
        shoot("lite-ready.png", LiteModelUi(ready = true))
        rule.onNodeWithTag("whisper_remove").assertExists()
    }

    @Test
    fun downloadingDark() =
        shoot("lite-downloading-dark.png", LiteModelUi(busy = true, done = 91_000_000L, total = 118_400_000L), ThemeMode.DARK)
}
