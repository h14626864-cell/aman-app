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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.ThemeMode
import com.example.ui.screens.ModelCardBody
import com.example.ui.screens.ModelDownloadUi
import com.example.ui.screens.ModelPhase
import com.example.ui.screens.ModelTestState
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

/** شريط تحميل الموديل وحالة الاختبار: نفس الكومبوزابل اللي في الإعدادات، بأرقام حقيقية. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xhdpi")
class ModelCardRenderTest {

    @get:Rule
    val rule = createComposeRule()

    private val total = 338_914_903L

    private fun shoot(name: String, theme: ThemeMode, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent {
            AmanTheme(themeMode = theme, language = AppLanguage.AR) {
                Box(Modifier.fillMaxSize().background(PaperPalette.paper), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.fillMaxWidth().padding(16.dp)) { content() }
                }
            }
        }
        rule.waitForIdle()
        val view = (rule.onRoot().fetchSemanticsNode().root as? ViewRootForTest)?.view ?: return
        val dir = File("/tmp/aman-shots").apply { mkdirs() }
        runCatching {
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(1600, android.view.View.MeasureSpec.AT_MOST)
            )
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            val bmp = Bitmap.createBitmap(view.measuredWidth, view.measuredHeight, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bmp))
            FileOutputStream(File(dir, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun card(ui: ModelDownloadUi, test: ModelTestState = ModelTestState.Idle) = @androidx.compose.runtime.Composable {
        ModelCardBody(ui = ui, test = test, recording = false, onDownload = {}, onRemove = {}, onTest = {})
    }

    @Test
    fun downloading37Light() = shoot(
        "model-downloading-37-light.png", ThemeMode.LIGHT,
        card(ModelDownloadUi(ModelPhase.DOWNLOADING, (total * 0.37).toLong(), total, resumable = false))
    )

    @Test
    fun downloading78Light() = shoot(
        "model-downloading-78-light.png", ThemeMode.LIGHT,
        card(ModelDownloadUi(ModelPhase.DOWNLOADING, (total * 0.78).toLong(), total, resumable = false))
    )

    @Test
    fun downloading37Dark() = shoot(
        "model-downloading-37-dark.png", ThemeMode.DARK,
        card(ModelDownloadUi(ModelPhase.DOWNLOADING, (total * 0.37).toLong(), total, resumable = false))
    )

    @Test
    fun pausedDark() = shoot(
        "model-paused-62-dark.png", ThemeMode.DARK,
        card(ModelDownloadUi(ModelPhase.PAUSED, (total * 0.62).toLong(), total, resumable = true))
    )

    @Test
    fun readyWithTranscriptLight() = shoot(
        "model-ready-heard-light.png", ThemeMode.LIGHT,
        card(
            ModelDownloadUi(ModelPhase.READY, total, total),
            ModelTestState.Heard("السلام عليكم، أنا بجرّب الموديل دلوقتي على تليفوني")
        )
    )

    @Test
    fun failedDark() = shoot(
        "model-failed-8-dark.png", ThemeMode.DARK,
        card(ModelDownloadUi(ModelPhase.FAILED, (total * 0.08).toLong(), total, resumable = true))
    )

    @Test
    fun barIsDeterminate() {
        shoot("model-check.png", ThemeMode.LIGHT, card(ModelDownloadUi(ModelPhase.DOWNLOADING, total / 2, total)))
        rule.onNodeWithTag("model_progress").assertExists()
        rule.onNodeWithText("50٪").assertExists()
    }

    @Test
    fun idleOffersDownload() {
        shoot("model-idle.png", ThemeMode.LIGHT, card(ModelDownloadUi(ModelPhase.IDLE, 0L, total)))
        rule.onNodeWithTag("model_download").assertExists()
    }
}
