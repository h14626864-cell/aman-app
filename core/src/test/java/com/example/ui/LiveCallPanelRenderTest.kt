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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.ThemeMode
import com.example.ui.screens.LiveCallPanel
import com.example.ui.theme.AmanTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** يرسم الشاشة الحقيقية للمكالمة في ثلاث حالات ويحفظ صورتها. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xhdpi")
class LiveCallPanelRenderTest {

    @get:Rule
    val rule = createComposeRule()

    private fun shoot(
        name: String,
        themeMode: ThemeMode = ThemeMode.LIGHT,
        content: @androidx.compose.runtime.Composable () -> Unit
    ) {
        rule.setContent {
            AmanTheme(themeMode = themeMode, language = AppLanguage.AR) {
                // الخلفية بقت خلفية التطبيق الحقيقية عشان الوضعين يتشافوا صح.
                com.example.ui.components.PaperBackground {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.fillMaxWidth().padding(12.dp)) { content() }
                    }
                }
            }
        }
        rule.waitForIdle()
        val dir = File("/tmp/aman-shots").apply { mkdirs() }
        // captureToImage مش شغالة تحت Robolectric، فبنرسم الـ View نفسه على Bitmap.
        val view = (rule.onRoot().fetchSemanticsNode().root as? androidx.compose.ui.platform.ViewRootForTest)?.view
        if (view != null) {
            runCatching {
                view.measure(
                    android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(700, android.view.View.MeasureSpec.AT_MOST)
                )
                view.layout(0, 0, view.measuredWidth, view.measuredHeight)
                val bmp = Bitmap.createBitmap(
                    view.measuredWidth.coerceAtLeast(1),
                    view.measuredHeight.coerceAtLeast(1),
                    Bitmap.Config.ARGB_8888
                )
                view.draw(android.graphics.Canvas(bmp))
                FileOutputStream(File(dir, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }.onFailure { println("render failed for $name: $it") }
        } else {
            println("no ViewRootForTest for $name")
        }
    }

    @Test
    fun speaking() = shoot("panel-speaking.png") {
        LiveCallPanel(
            Modifier.fillMaxWidth(),
            transcriptOverride = "السلام عليكم، أنا من البنك وعايز أتأكد من كلمة السر بتاعتك عشان نحل مشكلة في حسابك",
            riskOverride = 75,
            routeOverride = "FAR_END ADB_VOICE_DOWNLINK",
            modelReadyOverride = true
        )
    }

    @Test
    fun listening() = shoot("panel-listening.png") {
        LiveCallPanel(Modifier.fillMaxWidth(), transcriptOverride = "", riskOverride = 0,
            routeOverride = "VOICE_RECOGNITION", modelReadyOverride = true)
    }

    @Test
    fun noModel() = shoot("panel-no-model.png") {
        LiveCallPanel(Modifier.fillMaxWidth(), modelReadyOverride = false)
    }

    /** نفس شاشة المكالمة في الوضعين: لازم الكلام ونسبة الشك يتقروا في الاتنين. */
    @Test
    fun speakingLight() = shoot("panel-speaking-light.png", ThemeMode.LIGHT) {
        LiveCallPanel(
            Modifier.fillMaxWidth(),
            transcriptOverride = "السلام عليكم، أنا من البنك وعايز أتأكد من كلمة السر بتاعتك عشان نحل مشكلة في حسابك",
            riskOverride = 75,
            routeOverride = "FAR_END ADB_VOICE_DOWNLINK",
            modelReadyOverride = true
        )
    }

    @Test
    fun speakingDark() = shoot("panel-speaking-dark.png", ThemeMode.DARK) {
        LiveCallPanel(
            Modifier.fillMaxWidth(),
            transcriptOverride = "السلام عليكم، أنا من البنك وعايز أتأكد من كلمة السر بتاعتك عشان نحل مشكلة في حسابك",
            riskOverride = 75,
            routeOverride = "FAR_END ADB_VOICE_DOWNLINK",
            modelReadyOverride = true
        )
    }
}
