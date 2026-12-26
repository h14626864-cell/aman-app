package com.example.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.data.ScamNumbers
import com.example.model.AppLanguage
import com.example.model.ThemeMode
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProfileEditScreen
import com.example.ui.screens.SettingsScreen
import com.example.model.AmanSettings
import com.example.ui.screens.ProPageContent
import com.example.ui.theme.AmanTheme
import com.example.ui.theme.PaperPalette
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** يرسم الشاشات الحقيقية بعد توحيد الحواف ويحفظ صورها للمراجعة. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xhdpi")
class DesignRenderTest {

    @get:Rule
    val rule = createComposeRule()

    private fun shoot(
        name: String,
        themeMode: ThemeMode = ThemeMode.LIGHT,
        content: @androidx.compose.runtime.Composable () -> Unit
    ) {
        rule.setContent {
            AmanTheme(themeMode = themeMode, language = AppLanguage.AR) {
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
    fun proPage() = shoot("pro-page.png") {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            ProPageContent(pro = false, soon = false, onSubscribe = {}, onBackToLite = {}, onClose = {})
        }
    }

    @Test
    fun accountScreen() = shoot("account-screen.png") {
        AccountScreen()
    }

    /** نفس الشاشة بعد كتابة كلمة: زرار «إضافة» لازم يبقى بلون الـ primary مش رمادي. */
    @Test
    fun accountScreenWithKeyword() {
        shoot("account-keyword-before.png") { AccountScreen() }
        rule.onNodeWithTag("keyword_input").performTextInput("كلمة السر")
        rule.waitForIdle()
        val view = (rule.onRoot().fetchSemanticsNode().root as? ViewRootForTest)?.view ?: return
        runCatching {
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(1600, android.view.View.MeasureSpec.AT_MOST)
            )
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            val bmp = Bitmap.createBitmap(view.measuredWidth, view.measuredHeight, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bmp))
            FileOutputStream(File(File("/tmp/aman-shots").apply { mkdirs() }, "account-keyword-typed.png"))
                .use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** Lite: تبويب الحساب مفيش فيه أي حاجة عن الموديلات ولا عن تحليل بمزوّد. */
    @Test
    fun liteAccountHasNoModelCard() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ScamNumbers.setPro(ctx, false)
        shoot("account-lite.png") { AccountScreen() }
        rule.onNodeWithTag("pro_ai_card").assertDoesNotExist()
        rule.onAllNodesWithText("tiny · ٧٠ ميجا").assertCountEquals(0)
        rule.onAllNodesWithText("موديل الكلام جاهز ✓ (tiny)").assertCountEquals(0)
    }

    /** Pro: نفس الشاشة وفيها كارت الموديل. */
    @Test
    fun proAccountShowsModelCard() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ScamNumbers.setPro(ctx, true)
        shoot("account-pro.png") { AccountScreen() }
        rule.onNodeWithTag("pro_ai_card").assertExists()
    }

    /** نهاري: كروت نضيفة من غير كولاج ورق. */
    @Test
    fun accountLight() = shoot("theme-account-light.png", ThemeMode.LIGHT) { AccountScreen() }

    /** ليلي: نفس الشاشة بألوان الوضع الليلي. */
    @Test
    fun accountDark() = shoot("theme-account-dark.png", ThemeMode.DARK) { AccountScreen() }

    @Test
    fun proLight() = shoot("theme-pro-light.png", ThemeMode.LIGHT) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            ProPageContent(pro = false, soon = false, onSubscribe = {}, onBackToLite = {}, onClose = {})
        }
    }

    @Test
    fun proDark() = shoot("theme-pro-dark.png", ThemeMode.DARK) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            ProPageContent(pro = false, soon = false, onSubscribe = {}, onBackToLite = {}, onClose = {})
        }
    }

    /** شاشة الدخول في الوضعين - الحساب إجباري فدي أول حاجة المستخدم بيشوفها. */
    @Test
    fun authLight() = shoot("auth-light.png", ThemeMode.LIGHT) { AuthScreen(onDone = {}) }

    @Test
    fun authDark() = shoot("auth-dark.png", ThemeMode.DARK) { AuthScreen(onDone = {}) }

    @Test
    fun onboardingLight() = shoot("onboarding-light.png", ThemeMode.LIGHT) { OnboardingScreen(onStart = {}) }

    @Test
    fun onboardingDark() = shoot("onboarding-dark.png", ThemeMode.DARK) { OnboardingScreen(onStart = {}) }

    /** تعديل بياناتي في الوضعين: نفس الحقول مليانة من البروفايل المحفوظ. */
    @Test
    fun editProfileLight() {
        com.example.data.AuthStore.save(
            androidx.test.core.app.ApplicationProvider.getApplicationContext(),
            com.example.data.AuthStore.Profile("حمزة طلال", "+201229685284", "2001-02-06", "male", false)
        )
        shoot("profile-edit-light.png", ThemeMode.LIGHT) { ProfileEditScreen(onDone = {}, onCancel = {}) }
    }

    @Test
    fun editProfileDark() {
        com.example.data.AuthStore.save(
            androidx.test.core.app.ApplicationProvider.getApplicationContext(),
            com.example.data.AuthStore.Profile("حمزة طلال", "+201229685284", "2001-02-06", "male", false)
        )
        shoot("profile-edit-dark.png", ThemeMode.DARK) { ProfileEditScreen(onDone = {}, onCancel = {}) }
    }

    private fun settings() = AmanSettings()

    /** الإعدادات في الوضعين، ومعاها قسم الرنين والتحويل المباشر. */
    @Test
    fun settingsLight() = shoot("settings-light.png", ThemeMode.LIGHT) {
        SettingsScreen(
            settings = settings(), isDefaultDialer = true, onRefreshDefaultDialer = {},
            denoiserEngine = "spectral" to true, verifierEngine = "mfcc" to true,
            onSetLanguage = {}, onSetThemeMode = {}, onSetFamilySafeWord = {},
            onSetSensitivity = {}, onSetLiveNotesEnabled = {}, onOpenMicTest = {},
            onOpenDemoMode = {}, onOpenTestLab = {}, onOpenAudioRoute = {}, onDeleteAllVoiceData = {}
        )
    }

    @Test
    fun settingsDark() = shoot("settings-dark.png", ThemeMode.DARK) {
        SettingsScreen(
            settings = settings(), isDefaultDialer = true, onRefreshDefaultDialer = {},
            denoiserEngine = "spectral" to true, verifierEngine = "mfcc" to true,
            onSetLanguage = {}, onSetThemeMode = {}, onSetFamilySafeWord = {},
            onSetSensitivity = {}, onSetLiveNotesEnabled = {}, onOpenMicTest = {},
            onOpenDemoMode = {}, onOpenTestLab = {}, onOpenAudioRoute = {}, onDeleteAllVoiceData = {}
        )
    }
}
