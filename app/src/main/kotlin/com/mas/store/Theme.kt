package com.mas.store

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Design width of the source mockup (screen 484 x 1068 at 1x). */
const val DESIGN_W = 452f

object Bz {
    val bg = Color(0xFF0F0A06)
    val deep = Color(0xFF070503)
    val text = Color(0xFFFBF4E7)
    val cream = Color(0xFFF0D3A6)
    val gold = Color(0xFFE0B57E)
    val ink = Color(0xFF20140A)
    val c1 = Color(0xFFF0D3A6)
    val c2 = Color(0xFFD8A86A)
    val c3 = Color(0xFFB9823F)
    val c4 = Color(0xFF7A4D22)
    val c5 = Color(0xFFC99A5C)
    val line = Color(0x33FFE8C8)
    val lineSoft = Color(0x1FFFE8C8)
    val glassHi = Color(0x24FFF0D7)
    val glassMid = Color(0x0AFFE1B9)
    val glassLo = Color(0x4D000000)
    val dim = Color(0xFFDCCAB1)
    val dim2 = Color(0xFFCBB89E)
    val dim3 = Color(0xFFBEAB91)
    val dim4 = Color(0xFFAB9982)
}

fun bronzeBrush(w: Float, h: Float): Brush = Brush.linearGradient(
    0f to Bz.c1, 0.26f to Bz.c2, 0.48f to Bz.c3, 0.74f to Bz.c4, 1f to Bz.c5,
    start = Offset(0f, 0f), end = Offset(w * 0.36f, h)
)

fun glassBrush(w: Float, h: Float): Brush = Brush.linearGradient(
    0f to Bz.glassHi, 0.44f to Bz.glassMid, 1f to Bz.glassLo,
    start = Offset(0f, 0f), end = Offset(w * 0.36f, h)
)

val Cairo = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold),
    Font(R.font.cairo_black, FontWeight.Black),
)

val LocalS = staticCompositionLocalOf { 1f }
val LocalT = staticCompositionLocalOf { 1f }

@Composable fun s(px: Float): Dp = (px * LocalS.current).dp
@Composable fun ts(px: Float): TextUnit = (px * LocalS.current * LocalT.current).sp

private fun arDigits(s: String): String {
    val map = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    val sb = StringBuilder()
    for (ch in s) sb.append(if (ch in '0'..'9') map[ch - '0'] else ch)
    return sb.toString()
}

fun ar(n: Long): String {
    val raw = n.toString()
    val sb = StringBuilder()
    var c = 0
    for (i in raw.indices.reversed()) {
        sb.append(raw[i])
        c++
        if (c % 3 == 0 && i != 0) sb.append('٬')
    }
    return arDigits(sb.reverse().toString())
}

fun ar(n: Int): String = ar(n.toLong())

fun ar(s: String): String = arDigits(s)

fun shortSize(bytes: Long): String = sizeEn(bytes)

/** Size in English units, the way a store shows it: 105 MB, 1.2 GB. */
fun sizeEn(bytes: Long): String {
    if (bytes <= 0) return "—"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    if (gb >= 1.0) return trimNum(gb) + " GB"
    val mb = bytes / (1024.0 * 1024.0)
    if (mb >= 1.0) return trimNum(mb) + " MB"
    val kb = bytes / 1024.0
    return trimNum(kb) + " KB"
}

private fun trimNum(v: Double): String {
    val s = if (v >= 100) String.format(java.util.Locale.US, "%.0f", v)
    else if (v >= 10) String.format(java.util.Locale.US, "%.1f", v)
    else String.format(java.util.Locale.US, "%.1f", v)
    return s.trimEnd('0').trimEnd('.')
}

@Composable
fun BzBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize().background(Bz.bg)) {
        Box(Modifier.fillMaxSize().background(
            Brush.radialGradient(
                colors = listOf(Color(0x33D8A86A), Color(0x00D8A86A)),
                center = Offset(0.90f * 1000f, -0.08f * 2200f),
                radius = 900f
            )
        ))
        Box(Modifier.fillMaxSize().background(
            Brush.radialGradient(
                colors = listOf(Color(0x447A4D22), Color(0x007A4D22)),
                center = Offset(0.04f * 1000f, 0.40f * 2200f),
                radius = 780f
            )
        ))
        Box(Modifier.fillMaxSize().background(
            Brush.radialGradient(
                colors = listOf(Color(0x8C3C240E), Color(0x003C240E)),
                center = Offset(0.60f * 1000f, 1.08f * 2200f),
                radius = 820f
            )
        ))
        content()
    }
}

@Composable
fun BzTheme(content: @Composable () -> Unit) {
    val w = LocalConfiguration.current.screenWidthDp.toFloat()
    val scale = if (w <= 0f) 1f else w / DESIGN_W
    CompositionLocalProvider(
        LocalS provides scale,
        LocalT provides Prefs.fontScale,
        androidx.compose.ui.platform.LocalLayoutDirection provides LayoutDirection.Rtl
    ) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                background = Bz.bg,
                surface = Bz.bg,
                onBackground = Bz.text,
                onSurface = Bz.text,
                primary = Bz.cream,
                onPrimary = Bz.ink
            ),
            typography = Typography(),
            content = content
        )
    }
}
