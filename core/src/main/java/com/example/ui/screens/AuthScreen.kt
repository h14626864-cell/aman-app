package com.example.ui.screens

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Account
import com.example.ui.i18n.str
import com.example.ui.components.TornPaperShape

/**
 * حساب بالاسم ورقم الموبايل: إنشاء أو دخول. مفيش إيميل ومفيش باسورد ومفيش تحقق.
 * التوكن اللي بيرجع من السيرفر بيتحفظ، فالحساب بيفضل مفتوح بعد قفل التطبيق.
 */
@Composable
fun AuthScreen(onDone: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var dob by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val msgTaken = str(R.string.auth_err_phone_taken)
    val msgNoAccount = str(R.string.auth_err_no_account)
    val msgNameMismatch = str(R.string.auth_err_name_mismatch)
    val msgPhone = str(R.string.auth_err_phone_bad)
    val msgDob = str(R.string.auth_err_dob)
    val msgName = str(R.string.auth_err_name_short)
    val msgMany = str(R.string.auth_err_too_many)
    val msgNetwork = str(R.string.auth_err_network)

    fun explain(reason: String?): String = when (reason) {
        "phone_taken" -> msgTaken
        "no_account" -> msgNoAccount
        "name_mismatch" -> msgNameMismatch
        "phone_bad" -> msgPhone
        "dob_bad" -> msgDob
        "name_short" -> msgName
        "too_many" -> msgMany
        else -> msgNetwork
    }

    /** ٨ أرقام يوم-شهر-سنة → yyyy-mm-dd، أو null لو التاريخ مش حقيقي. */
    fun isoDate(digits: String): String? {
        if (digits.length != 8) return null
        return runCatching {
            val date = java.time.LocalDate.of(
                digits.substring(4).toInt(), digits.substring(2, 4).toInt(), digits.substring(0, 2).toInt()
            )
            val oldest = java.time.LocalDate.of(1900, 1, 1)
            if (date.isBefore(oldest) || date.isAfter(java.time.LocalDate.now().minusYears(13))) null
            else date.toString()
        }.getOrNull()
    }

    fun submit() {
        if (name.trim().length < 2) { error = msgName; return }
        val digits = phone.filter(Char::isDigit)
        if (digits.length < 8) { error = msgPhone; return }
        var dobIso: String? = null
        if (creating) {
            dobIso = isoDate(dob)
            if (dobIso == null) { error = msgDob; return }
        }
        busy = true
        error = null
        val done: (Boolean, String?) -> Unit = { ok, reason ->
            busy = false
            if (ok) onDone() else error = explain(reason)
        }
        if (creating) Account.signUp(name, phone, dobIso, done) else Account.signIn(name, phone, done)
    }

    // ألوان الصورة المعتمدة: ثابتة في الوضعين لأن رأس الشاشة صورة فاتحة.
    val cream = Color(0xFFFAF3E4)
    val ink = Color(0xFF2F2A27)
    val coral = Color(0xFFD9704E)
    val teal = Color(0xFF356C7E)
    val line = Color(0xFFD3B493)

    @Composable
    fun Field(
        label: String, icon: ImageVector, value: String, tag: String, onChange: (String) -> Unit,
        hint: String, type: KeyboardType, mask: VisualTransformation
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = coral, modifier = Modifier.size(22.dp))
                Text(label, color = ink, style = MaterialTheme.typography.titleMedium)
            }
            BasicTextField(
                value = value,
                onValueChange = { onChange(it); error = null },
                singleLine = true,
                visualTransformation = mask,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = ink,
                    textDirection = if (type == KeyboardType.Text) TextDirection.Content else TextDirection.Ltr
                ),
                keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ImeAction.Next),
                cursorBrush = SolidColor(coral),
                modifier = Modifier.fillMaxWidth().testTag(tag),
                decorationBox = { inner ->
                    // ورقة كراسة مسطّرة بهامش، زي الصورة.
                    Box(
                        Modifier.fillMaxWidth().height(56.dp)
                            .border(1.5.dp, line, RoundedCornerShape(10.dp))
                            .drawBehind {
                                val rule = Color(0xFFBFD0DA)
                                listOf(0.3f, 0.72f).forEach {
                                    drawLine(rule, Offset(0f, size.height * it), Offset(size.width, size.height * it), 1.dp.toPx())
                                }
                                val x = if (layoutDirection == LayoutDirection.Ltr) 44.dp.toPx() else size.width - 44.dp.toPx()
                                // الهامش على الشمال في العربي، زي الصورة.
                                drawLine(line, Offset(size.width - x, 0f), Offset(size.width - x, size.height), 1.dp.toPx())
                            }
                            .padding(start = 14.dp, end = 54.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (value.isEmpty()) Text(hint, color = Color(0xFF8C847C))
                        inner()
                    }
                }
            )
        }
    }

    @Composable
    fun Note(content: @Composable RowScope.() -> Unit) = Row(
        Modifier.background(Color(0xFFF1E5CC), TornPaperShape(8, amplitude = 2.dp, segment = 8.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content
    )

    Column(
        Modifier.fillMaxSize().background(cream).verticalScroll(rememberScrollState())
            .imePadding().statusBarsPadding()
    ) {
        Image(
            painterResource(R.drawable.auth_header), contentDescription = str(R.string.auth_subtitle),
            contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth()
        )
        Column(
            Modifier.fillMaxWidth()
                .drawBehind { tornBands() }
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .shadow(6.dp, RoundedCornerShape(22.dp))
                    .background(cream, RoundedCornerShape(22.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    if (creating) str(R.string.auth_create_title) else str(R.string.auth_signin_title),
                    style = MaterialTheme.typography.headlineSmall, color = Color(0xFF9E5638),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().testTag("auth_title")
                )
                Field(str(R.string.auth_name), Icons.Outlined.Person, name, "auth_name",
                    { name = it.take(60) }, "أدخل اسمك بالكامل", KeyboardType.Text, VisualTransformation.None)
                Field(str(R.string.auth_phone), Icons.Outlined.Phone, phone, "auth_phone",
                    { phone = asciiDigits(it).take(15) }, "أدخل رقم هاتفك", KeyboardType.Phone, VisualTransformation.None)
                if (creating) {
                    Field(str(R.string.auth_dob), Icons.Outlined.Cake, dob, "auth_dob",
                        { dob = asciiDigits(it).take(8) }, str(R.string.auth_dob_hint), KeyboardType.Number, DateMask)
                }
                error?.let {
                    Text(it, color = Color(0xFFB3261E), modifier = Modifier.testTag("auth_error"))
                }
                Box(Modifier.align(Alignment.CenterHorizontally)) {
                    Note {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
                        Text("بياناتك محمية بالكامل", color = ink, style = MaterialTheme.typography.bodySmall)
                    }
                }
                // زرار بغرزة خياطة.
                Row(
                    Modifier.fillMaxWidth().height(62.dp)
                        .shadow(4.dp, RoundedCornerShape(14.dp))
                        .background(coral, RoundedCornerShape(14.dp))
                        .clickable(enabled = !busy) { submit() }
                        .testTag("auth_submit")
                        .drawBehind {
                            val inset = 7.dp.toPx()
                            drawRoundRect(
                                Color(0xFFF2C38A), Offset(inset, inset),
                                Size(size.width - 2 * inset, size.height - 2 * inset),
                                CornerRadius(9.dp.toPx()),
                                style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
                            )
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Verified, contentDescription = null, tint = cream)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (busy) str(R.string.auth_working)
                        else if (creating) "تسجيل"
                        else str(R.string.auth_signin_button),
                        style = MaterialTheme.typography.titleLarge, color = cream
                    )
                }
            }
            Box(Modifier.clickable(enabled = !busy) { creating = !creating; error = null }.testTag("auth_toggle")) {
                Note {
                    Text(
                        if (creating) str(R.string.auth_have_account) else str(R.string.auth_no_account),
                        color = teal, style = MaterialTheme.typography.titleSmall,
                        textDecoration = TextDecoration.Underline
                    )
                }
            }
        }
    }
}

/** قصاصات ورق ملونة مقطوعة ورا الكارت. */
private fun DrawScope.tornBands() {
    fun band(color: Long, from: Float, to: Float) {
        fun edge(y: Float, dy: Float) = Path().apply {
            moveTo(0f, size.height * y)
            for (i in 1..24) lineTo(size.width * i / 24, size.height * (y - 0.07f * i / 24) + dy + (i * 37 % 11) - 5f)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(edge(from, -8f), Color(0xFFFFFBF1))
        drawPath(edge(from, 0f), Color(color))
    }
    band(0xFFE5A086, 0.34f, 1f)
    band(0xFF9DC0BF, 0.62f, 1f)
    band(0xFFF1D9B0, 1.0f, 1f)
}

/** بيحوّل الأرقام العربية ٠-٩ لإنجليزي، لأن السيرفر بيشيل أي حاجة غير 0-9. */
private fun asciiDigits(s: String) = s.mapNotNull { it.digitToIntOrNull()?.toString() }.joinToString("")

/** بيعرض 25121999 كـ 25/12/1999 والمستخدم بيكتب أرقام بس. */
private val DateMask = VisualTransformation { raw ->
    val d = raw.text
    val out = buildString {
        d.forEachIndexed { i, c -> if (i == 2 || i == 4) append('/'); append(c) }
    }
    TransformedText(AnnotatedString(out), object : OffsetMapping {
        override fun originalToTransformed(offset: Int) =
            (offset + (if (offset > 2) 1 else 0) + (if (offset > 4) 1 else 0)).coerceAtMost(out.length)
        override fun transformedToOriginal(offset: Int) =
            (offset - (if (offset > 2) 1 else 0) - (if (offset > 5) 1 else 0)).coerceIn(0, d.length)
    })
}
