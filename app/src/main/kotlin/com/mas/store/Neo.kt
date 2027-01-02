package com.mas.store

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * «نيومورفك» — the chosen design. One surface colour per mode, depth from two soft shadows:
 * light from the top-left, dark from the bottom-right. Nothing else carries the depth.
 */
object Neo {
    /** true = dark mode */
    var dark by mutableStateOf(true)
    var lang by mutableStateOf("ar")           // "ar" | "en"
    var followSystem by mutableStateOf(false)

    private val darkBg = Color(0xFF2B2F36)
    private val lightBg = Color(0xFFE9EDF4)

    val bg: Color get() = if (dark) darkBg else lightBg
    val text: Color get() = if (dark) Color(0xFFEAEDF3) else Color(0xFF1F242D)
    val dim: Color get() = if (dark) Color(0xFF9AA3B2) else Color(0xFF6C7686)
    val faint: Color get() = if (dark) Color(0xFF6F7887) else Color(0xFF9AA3B2)
    val accent: Color get() = if (dark) Color(0xFF6D8BFF) else Color(0xFF3B5BDB)
    val accentDeep: Color get() = if (dark) Color(0xFF4C6BE7) else Color(0xFF2F4BC7)
    val onAccent: Color get() = Color(0xFFFFFFFF)
    /** a raised surface: the same family as the background, one step lighter */
    val raised: Color get() = if (dark) Color(0xFF373C48) else Color(0xFFF4F7FC)
    /** a well: pressed into the background, one step darker */
    val sunken: Color get() = if (dark) Color(0xFF23262C) else Color(0xFFDCE1EA)
    val light: Color get() = if (dark) Color(0xFF4E5666) else Color(0xFFFFFFFF)
    val shade: Color get() = if (dark) Color(0xFF0C0E12) else Color(0xFFAEB8C9)

    fun load(c: Context) {
        val p = Store.prefs(c)
        followSystem = p.getBoolean("neo_follow", false)
        dark = if (followSystem) systemDark(c) else p.getBoolean("neo_dark", true)
        lang = p.getString("neo_lang", "ar") ?: "ar"
    }

    fun setDark(c: Context, v: Boolean, follow: Boolean = false) {
        dark = v; followSystem = follow
        Store.prefs(c).edit().putBoolean("neo_dark", v).putBoolean("neo_follow", follow).commit()
    }

    fun setLang(c: Context, v: String) {
        lang = v
        Store.prefs(c).edit().putString("neo_lang", v).commit()
    }

    fun systemDark(c: Context): Boolean =
        (c.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    fun syncSystem(c: Context) {
        if (followSystem) dark = systemDark(c)
    }

    val rtl: Boolean get() = lang == "ar"
}

/** Text with the design's type scale. Size is in sp at the standard scale. */
@Composable
fun NText(
    s: String,
    size: Float,
    color: Color = Neo.text,
    weight: FontWeight = FontWeight.Normal,
    align: TextAlign? = null,
    spacing: Float = 0f,
    maxLines: Int = Int.MAX_VALUE,
    modifier: Modifier = Modifier
) {
    val arabic = s.any { it.code in 0x0600..0x06FF }
    Text(
        text = s,
        modifier = modifier,
        color = color,
        fontSize = size.sp,
        fontWeight = weight,
        textAlign = align,
        maxLines = maxLines,
        letterSpacing = spacing.sp,
        fontFamily = if (arabic) Cairo else null,
        style = TextStyle(lineHeight = (size * 1.32f).sp)
    )
}

/** The design's text style for editable fields. */
fun neoStyle(size: Float, color: Color = Neo.text): TextStyle =
    TextStyle(color = color, fontSize = size.sp, fontFamily = Cairo, lineHeight = (size * 1.3f).sp)

/** A raised panel: the surface plus a soft light shadow up-left and a dark one down-right. */
@Composable
fun NeoPanel(
    modifier: Modifier = Modifier,
    radius: Float = 22f,
    level: Float = 1f,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(radius.dp)
    Box(
        modifier
            .shadow(
                elevation = (30f * level).dp,
                shape = shape,
                ambientColor = Neo.shade,
                spotColor = Neo.shade,
                clip = false
            )
            .clip(shape)
            .background(Neo.raised)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Neo.light.copy(alpha = if (Neo.dark) 0.28f else 0.9f),
                        Neo.raised,
                        Neo.shade.copy(alpha = if (Neo.dark) 0.30f else 0.55f)
                    )
                ),
                shape = shape
            ),
        content = content
    )
}

/** An inset well: the same surface, but lit from the inside (search field, segment track). */
@Composable
fun NeoInset(
    modifier: Modifier = Modifier,
    radius: Float = 26f,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(radius.dp)
    Box(
        modifier
            .clip(shape)
            .background(Neo.sunken)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        Neo.shade.copy(alpha = if (Neo.dark) 0.55f else 0.7f),
                        Neo.sunken,
                        Neo.light.copy(alpha = if (Neo.dark) 0.22f else 0.8f)
                    )
                ),
                shape = shape
            ),
        content = content
    )
}

/** The one filled control in the design: the blue install button. */
@Composable
fun NeoPrimary(
    modifier: Modifier = Modifier,
    radius: Float = 18f,
    enabled: Boolean = true,
    onClick: () -> Unit,
    label: String,
    size: Float = 13f
) {
    Box(
        modifier
            .shadow(12.dp, RoundedCornerShape(radius.dp), ambientColor = Neo.accentDeep.copy(alpha = 0.55f), spotColor = Neo.accentDeep.copy(alpha = 0.65f))
            .clip(RoundedCornerShape(radius.dp))
            .background(Brush.linearGradient(listOf(Neo.accentDeep, Neo.accent)))
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) { NText(label, size, Neo.onAccent, FontWeight.Bold) }
}

/** A quiet control: raised surface with the accent as text only. */
@Composable
fun NeoQuiet(
    modifier: Modifier = Modifier,
    radius: Float = 18f,
    onClick: () -> Unit,
    label: String,
    size: Float = 13f,
    tint: Color = Neo.accent
) {
    NeoInset(modifier, radius) {
        Box(Modifier.fillMaxSize().clickable { onClick() }, contentAlignment = Alignment.Center) {
            NText(label, size, tint, FontWeight.Bold)
        }
    }
}
