package com.example.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.example.model.AppLanguage
import com.example.model.ThemeMode
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.AmanTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** شاشة الحساب الحقيقية (إيميل + باسورد) في الوضعين، ومن الكومبوزابل نفسه. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xhdpi")
class AuthRenderTest {

    @get:Rule
    val rule = createComposeRule()

    private fun shoot(name: String, theme: ThemeMode) {
        rule.waitForIdle()
        val view = (rule.onRoot().fetchSemanticsNode().root as? ViewRootForTest)?.view ?: return
        val dir = File("/tmp/aman-shots").apply { mkdirs() }
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(1800, android.view.View.MeasureSpec.AT_MOST)
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val bmp = Bitmap.createBitmap(view.measuredWidth, view.measuredHeight, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        FileOutputStream(File(dir, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun setAuth(theme: ThemeMode) {
        rule.setContent {
            AmanTheme(themeMode = theme, language = AppLanguage.AR) {
                Box(Modifier.fillMaxSize()) { AuthScreen(onDone = {}) }
            }
        }
    }

    @Test
    fun signInLight() {
        setAuth(ThemeMode.LIGHT)
        shoot("auth-signin-light.png", ThemeMode.LIGHT)
        rule.onNodeWithTag("auth_name").assertExists()
        rule.onNodeWithTag("auth_phone").assertExists()
        rule.onNodeWithTag("auth_submit").assertExists()
        rule.onNodeWithTag("auth_toggle").assertExists()
    }

    @Test
    fun signInDark() {
        setAuth(ThemeMode.DARK)
        shoot("auth-signin-dark.png", ThemeMode.DARK)
    }

    @Test
    fun createLight() {
        setAuth(ThemeMode.LIGHT)
        rule.onNodeWithTag("auth_toggle").performClick()
        rule.onNodeWithTag("auth_dob").assertExists()
        shoot("auth-create-light.png", ThemeMode.LIGHT)
    }

    @Test
    fun createDark() {
        setAuth(ThemeMode.DARK)
        rule.onNodeWithTag("auth_toggle").performClick()
        shoot("auth-create-dark.png", ThemeMode.DARK)
    }
}
