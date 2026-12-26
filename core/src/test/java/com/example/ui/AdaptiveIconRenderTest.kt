package com.example.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * يرسم أيقونة التطبيق الحقيقية (adaptive icon من الموارد) عشان تتشاف قبل ما تدخل البيلد،
 * ويطلّع كمان مقاسات اللانشر وطبقات الخلفية/المقدمة منفصلة.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xxhdpi")
class AdaptiveIconRenderTest {

    private val dir = File("/tmp/aman-icon").apply { mkdirs() }

    private fun save(bmp: Bitmap, name: String) {
        FileOutputStream(File(dir, name)).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun icon(): AdaptiveIconDrawable =
        ApplicationProvider.getApplicationContext<android.content.Context>()
            .getDrawable(com.example.R.mipmap.ic_launcher) as AdaptiveIconDrawable

    /** الأيقونة كاملة بدون قناع، ٤٣٢ بكسل = ١٠٨dp على ٤x. */
    @Test
    fun fullSquare() {
        val size = 432
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val d = icon().apply { setBounds(0, 0, size, size) }
        d.draw(c)
        save(bmp, "icon-square-432.png")
    }

    private fun masked(name: String, shape: (Canvas, Int) -> Unit) {
        val size = 432
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        shape(c, size)
        val d = icon().apply { setBounds(0, 0, size, size) }
        d.draw(c)
        save(bmp, name)
    }

    @Test
    fun circleMask() = masked("icon-circle-432.png") { c, s ->
        val p = Path().apply { addCircle(s / 2f, s / 2f, s / 2f, Path.Direction.CW) }
        c.clipPath(p)
    }

    @Test
    fun squircleMask() = masked("icon-squircle-432.png") { c, s ->
        val r = s * 0.28f
        val p = Path().apply { addRoundRect(RectF(0f, 0f, s.toFloat(), s.toFloat()), r, r, Path.Direction.CW) }
        c.clipPath(p)
    }

    /** طبقة المقدمة لوحدها على شفاف، وطبقة الخلفية لوحدها. */
    @Test
    fun layers() {
        val size = 432
        val fg = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        icon().foreground.setBounds(0, 0, size, size)
        icon().foreground.draw(Canvas(fg))
        save(fg, "icon-foreground-only.png")

        val bg = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        icon().background.setBounds(0, 0, size, size)
        icon().background.draw(Canvas(bg))
        save(bg, "icon-background-only.png")
    }

    /** مقاسات اللانشر: نفس اللي بيتولد في mipmap-* للنسخ قبل أندرويد ٨. */
    @Test
    fun launcherSizes() {
        val sizes = mapOf("mdpi" to 48, "hdpi" to 72, "xhdpi" to 96, "xxhdpi" to 144, "xxxhdpi" to 192)
        for ((dpi, px) in sizes) {
            val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val p = Path().apply { addCircle(px / 2f, px / 2f, px / 2f, Path.Direction.CW) }
            c.clipPath(p)
            icon().apply { setBounds(0, 0, px, px) }.draw(c)
            save(bmp, "launcher-$dpi-${px}px.png")
            // نسخة مربعة بحواف مدورة للـ roundIcon
            val round = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val c2 = Canvas(round)
            val r = px * 0.22f
            c2.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, px.toFloat(), px.toFloat()), r, r, Path.Direction.CW) })
            icon().apply { setBounds(0, 0, px, px) }.draw(c2)
            save(round, "round-$dpi-${px}px.png")
        }
    }

    /** الأيقونة على خلفية فاتحة وغامقة زي ما هتبان على شاشة الهوم. */
    @Test
    fun onWallpapers() {
        for ((name, bgColor) in listOf("wall-light" to Color.parseColor("#EDE7DC"), "wall-dark" to Color.parseColor("#171310"))) {
            val size = 432
            val bmp = Bitmap.createBitmap(size * 2, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(bgColor)
            val icon = icon().apply { setBounds(size / 2, size / 8, size / 2 + size * 3 / 4, size / 8 + size * 3 / 4) }
            icon.draw(c)
            save(bmp, "icon-on-$name.png")
        }
    }
}
