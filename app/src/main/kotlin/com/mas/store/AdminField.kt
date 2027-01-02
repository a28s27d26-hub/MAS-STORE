package com.mas.store

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    single: Boolean = true,
    height: Float = 64f,
    secret: Boolean = false
) {
    var shown by remember { mutableStateOf(true) }   // visible while typing; the eye hides it
    Glass(Modifier.fillMaxWidth().height(s(height)), radius = 14f) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = s(14f), end = s(if (secret) 46f else 14f)),
            contentAlignment = Alignment.CenterStart
        ) {
            // label above the value, the pair centred in the field, with a fixed line height so the
            // text and the dots never sink into the bottom border
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.Center
            ) {
                BzText(label, 7.5f, FontWeight.Black, Color(0xFFB9A489), letterSpacing = 1.4f)
                Spacer(Modifier.height(s(4f)))
                BasicTextField(
                    value = value,
                    onValueChange = onChange,
                    singleLine = single,
                    textStyle = TextStyle(
                        color = Bz.text,
                        fontSize = ts(11.5f),
                        lineHeight = ts(15f),
                        fontFamily = Cairo
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Bz.gold),
                    visualTransformation = if (shown) androidx.compose.ui.text.input.VisualTransformation.None
                    else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (secret) {
                Box(
                    Modifier.align(Alignment.CenterEnd).size(s(34f)).clickable { shown = !shown },
                    contentAlignment = Alignment.Center
                ) {
                    BzIcon(if (shown) "eye" else "eyeoff", 16f, Color(0xFFB9A489))
                }
            }
        }
    }
}



/** The admin's back header: title on one side, a small caption and a back arrow. */
@Composable
fun BackRow(title: String, caption: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clickable { onBack() }, contentAlignment = Alignment.Center) {
            BzIcon("back", 16f, Bz.text)
        }
        Spacer(Modifier.width(8.dp))
        Column {
            BzText(title, 15f, FontWeight.Black, Bz.text)
            BzText(caption, 7.5f, FontWeight.Bold, Color(0xFFD9C8AF), letterSpacing = 1.6f)
        }
        Spacer(Modifier.weight(1f))
    }
}

/** Arabic month for an ISO date, used by the admin's «today» line. */
fun monthAr(iso: String): String {
    val months = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )
    val m = Regex("(\\d{4})-(\\d{2})-(\\d{2})").find(iso) ?: return iso
    val mi = (m.groupValues[2].toIntOrNull() ?: 1) - 1
    val d = m.groupValues[3].toIntOrNull() ?: 1
    return if (mi in months.indices) ar(d) + " " + months[mi] else iso
}

/** The store icon of an app: the uploaded image, or the first letter on a bronze tile. */
@Composable
fun AppIcon(a: App, size: Float, radius: Float, font: Float) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(s(radius))
    Box(
        Modifier
            .size(s(size))
            .clip(shape)
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Bz.c1, Bz.c4)))
    ) {
        if (a.iconUrl.isNotBlank()) {
            coil.compose.AsyncImage(
                model = a.iconUrl,
                contentDescription = a.name,
                modifier = Modifier.fillMaxSize().clip(shape)
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                BzText(a.letter, font, FontWeight.Black, Bz.ink)
            }
        }
    }
}
