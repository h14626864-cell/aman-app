package com.example.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.ui.screens.AccountScreen
import com.example.ui.theme.AmanTheme
import com.example.ui.theme.PaperPalette
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * The account tab has to sit at the visual far left, and in an Arabic app that means it is the LAST
 * item of an RTL row, not the first. This renders the real bottom bar and the real account screen,
 * checks the position, and writes PNGs so the layout can be looked at instead of argued about.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xhdpi")
class NavLayoutScreenshotTest {

    @get:Rule
    val rule = createComposeRule()

    private fun save(bitmap: Bitmap, name: String) {
        val dir = File("/tmp/aman-shots").apply { mkdirs() }
        FileOutputStream(File(dir, name)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    @Test
    fun accountTabIsVisuallyLeftmostInArabic() {
        // الشريط فيه أنيميشن مستمر، فالساعة بتتقدم بإيدينا بدل ما الاختبار يستنى idle للأبد.
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AmanTheme(language = AppLanguage.AR) {
                Box(
                    Modifier.fillMaxSize().background(PaperPalette.paper),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    LiquidGlassBottomNavBar(
                        currentTab = MainTab.KEYPAD,
                        onSelectTab = {},
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    )
                }
            }
        }
        rule.mainClock.advanceTimeBy(600)

        val account = rule.onNodeWithTag("nav_account").fetchSemanticsNode().boundsInRoot
        val settings = rule.onNodeWithTag("nav_settings").fetchSemanticsNode().boundsInRoot
        val keypad = rule.onNodeWithTag("nav_keypad").fetchSemanticsNode().boundsInRoot

        // الصورة بتتحفظ لو البيئة بتسمح بالرسم؛ بعض بيئات الاختبار بترفض captureToImage.
        runCatching { save(rule.onRoot().captureToImage().asAndroidBitmap(), "nav-rtl.png") }
        println("nav bounds: account.left=${account.left} settings.left=${settings.left} keypad.left=${keypad.left}")

        assertTrue(
            "account tab should be left of settings (account=${account.left}, settings=${settings.left})",
            account.left < settings.left
        )
        assertTrue(
            "account tab should be the leftmost item (account=${account.left}, keypad=${keypad.left})",
            account.left < keypad.left
        )
    }

    @Test
    fun accountScreenRenders() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            AmanTheme(language = AppLanguage.AR) {
                Box(Modifier.fillMaxSize().background(PaperPalette.paper)) {
                    AccountScreen()
                }
            }
        }
        rule.mainClock.advanceTimeBy(600)
        runCatching { save(rule.onRoot().captureToImage().asAndroidBitmap(), "account-ar.png") }
    }
}
