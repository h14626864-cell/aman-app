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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.example.model.AmanSettings
import com.example.model.AppLanguage
import com.example.model.ThemeMode
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.SettingsScreen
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

/**
 * The app's language is its own switch, not the phone locale: these render the English side from the
 * real composables so a resource move that only kept Arabic working cannot slip through.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "en-rUS-ldltr-w411dp-h891dp-xhdpi")
class EnglishCopyRenderTest {

    @get:Rule
    val rule = createComposeRule()

    private fun shoot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent {
            AmanTheme(themeMode = ThemeMode.LIGHT, language = AppLanguage.EN) {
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

    @Test
    fun settingsEnglish() {
        shoot("english-settings.png") {
            SettingsScreen(
                settings = AmanSettings(), isDefaultDialer = true, onRefreshDefaultDialer = {},
                denoiserEngine = "spectral" to true, verifierEngine = "mfcc" to true,
                onSetLanguage = {}, onSetThemeMode = {}, onSetFamilySafeWord = {},
                onSetSensitivity = {}, onSetLiveNotesEnabled = {}, onOpenMicTest = {},
                onOpenDemoMode = {}, onOpenTestLab = {}, onOpenAudioRoute = {}, onDeleteAllVoiceData = {}
            )
        }
        rule.onNodeWithText("Settings & Privacy").assertExists()
        rule.onNodeWithText("Language & Appearance").assertExists()
    }

    @Test
    fun authEnglish() {
        shoot("english-auth.png") { AuthScreen(onDone = {}) }
        rule.onNodeWithText("Create your account to start").assertExists()
        rule.onNodeWithText("Create account").assertExists()
    }
}
