package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * مقياس واحد للحواف في كل التطبيق.
 *
 * كل عنصر - كارت، شيت، ديالوج، زرار، شيب، خانة كتابة، شريط التنقل، لوحة المكالمة، صف قائمة -
 * بياخد شكله من هنا. مفيش RoundedCornerShape مكتوب في شاشة؛ لو لقيت واحد، يبقى ده الباج.
 */
val AmanShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

/** الحواف الدائرية بالكامل: شريط التنقل، الشرائح، والكروت اللي شكلها كبسولة. */
val AmanPill = RoundedCornerShape(percent = 50)
