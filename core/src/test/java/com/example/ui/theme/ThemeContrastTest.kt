package com.example.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * التباين في الوضعين لازم يعدّي 4.5:1 للنص العادي.
 * الاختبار ده بيمنع أي لون جديد يكسر القراية، بدل ما نعتمد على العين.
 */
class ThemeContrastTest {

    private fun channel(c: Float): Double {
        val v = c.toDouble()
        return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(color: androidx.compose.ui.graphics.Color): Double =
        0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)

    private fun ratio(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun assertReadable(
        name: String,
        fg: androidx.compose.ui.graphics.Color,
        bg: androidx.compose.ui.graphics.Color,
        min: Double = 4.5
    ) {
        val r = ratio(fg, bg)
        assertTrue("$name contrast ${"%.2f".format(r)} is below $min:1", r >= min)
    }

    @Test
    fun lightPaletteIsReadable() {
        val p = LightPaperColors
        assertReadable("ink on paper", p.ink, p.paper)
        assertReadable("soft ink on paper", p.inkSoft, p.paper)
        assertReadable("faint ink on paper", p.inkFaint, p.paper)
        assertReadable("red on paper", p.red, p.paper)
        assertReadable("green on paper", p.green, p.paper)
        // الأصفر خردلي لون تأكيد على ليبل صغير، مش نص قراية: 3:1 هو حد النص الكبير.
        assertReadable("mustard on paper", p.mustard, p.paper, min = 3.0)
        assertReadable("teal on paper", p.teal, p.paper)
        // زر ممتلئ: لون النص فوق الأحمر
        assertReadable("onPrimary on primary", p.paper, p.red)
    }

    @Test
    fun darkPaletteIsReadable() {
        val p = DarkPaperColors
        assertReadable("ink on paper", p.ink, p.paper)
        assertReadable("soft ink on paper", p.inkSoft, p.paper)
        assertReadable("faint ink on paper", p.inkFaint, p.paper)
        assertReadable("red on paper", p.red, p.paper)
        assertReadable("green on paper", p.green, p.paper)
        assertReadable("mustard on paper", p.mustard, p.paper, min = 3.0)
        assertReadable("teal on paper", p.teal, p.paper)
        // نفس الزر في الوضع الليلي: الحبر الغامق فوق السالمون
        assertReadable("onPrimary on primary", p.kraft, p.red)
    }

    /** الشريحة المختارة: النص على الخلفية المصبوغة. */
    @Test
    fun selectedChipLabelIsReadable() {
        fun blend(fg: androidx.compose.ui.graphics.Color, bg: androidx.compose.ui.graphics.Color, a: Float) =
            androidx.compose.ui.graphics.Color(
                red = fg.red * a + bg.red * (1 - a),
                green = fg.green * a + bg.green * (1 - a),
                blue = fg.blue * a + bg.blue * (1 - a),
                alpha = 1f
            )
        val light = LightPaperColors
        val lightFill = blend(light.red, light.paperWarm, 0.14f)
        assertReadable("light chip label on tinted fill", light.redDeep, lightFill)

        val dark = DarkPaperColors
        val darkFill = blend(dark.red, dark.paperWarm, 0.18f)
        assertReadable("dark chip label on tinted fill", dark.ink, darkFill)
    }
}
