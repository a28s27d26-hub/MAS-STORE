package com.mas.store

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp

@Composable
fun BzText(
    text: String,
    size: Float,
    weight: FontWeight = FontWeight.Normal,
    color: Color = Bz.text,
    letterSpacing: Float = 0f,
    align: TextAlign? = null,
    maxLines: Int = 1,
    lineHeight: Float = 0f,
    latin: Boolean = false,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = ts(size),
        fontWeight = weight,
        letterSpacing = ts(letterSpacing),
        textAlign = align,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        lineHeight = if (lineHeight > 0f) ts(lineHeight) else TextUnit.Unspecified,
        fontFamily = if (latin) FontFamily.SansSerif else Cairo
    )
}


/** Bronze gradient drawn against the element's real size, so the 160deg ramp reads the same on every shape. */
fun Modifier.bronzeFill(): Modifier = drawBehind {
    drawRect(
        Brush.linearGradient(
            0f to Bz.c1, 0.26f to Bz.c2, 0.48f to Bz.c3, 0.74f to Bz.c4, 1f to Bz.c5,
            start = Offset(0f, 0f), end = Offset(size.width * 0.42f, size.height)
        )
    )
}

fun Modifier.glassFill(): Modifier = drawBehind {
    drawRect(
        Brush.linearGradient(
            0f to Bz.glassHi, 0.44f to Bz.glassMid, 1f to Bz.glassLo,
            start = Offset(0f, 0f), end = Offset(size.width * 0.42f, size.height)
        )
    )
}

@Composable
fun Glass(
    modifier: Modifier = Modifier,
    radius: Float = 22f,
    border: Color = Bz.line,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier
            .clip(RoundedCornerShape(s(radius)))
            .glassFill()
            .border(s(1f), border, RoundedCornerShape(s(radius))),
        content = content
    )
}

@Composable
fun Bronze(
    modifier: Modifier = Modifier,
    radius: Float = 12f,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier
            .clip(RoundedCornerShape(s(radius)))
            .bronzeFill(),
        content = content
    )
}

@Composable
fun Pressable(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.975f else 1f, label = "press")
    Box(
        modifier
            .scale(sc)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
    ) { content() }
}

/** Bronze monogram tile used for app icons when no picture is available. */
@Composable
fun Mark(letter: String, size: Float, radius: Float, font: Float, modifier: Modifier = Modifier) {
    Bronze(modifier.size(s(size)), radius = radius) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            BzText(letter, font, FontWeight.Black, Bz.ink)
        }
    }
}


/** Store identity: logo 01 «ماسة» from the design package, on a dark glass tile. */
@Composable
fun DiamondMark(tile: Float = 32f, radius: Float = 9f) {
    Box(
        Modifier
            .size(s(tile))
            .clip(RoundedCornerShape(s(radius)))
            .background(Brush.linearGradient(listOf(Color(0xFF241708), Color(0xFF0E0905)), start = Offset(0f, 0f), end = Offset(60f, 120f)))
            .border(s(1f), Color(0x4DD8A86A), RoundedCornerShape(s(radius))),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(id = R.drawable.header_mark),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().padding(s(tile * 0.11f))
        )
    }
}

@Composable
fun SectionTitle(title: String, trailing: String? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = s(2f)).padding(top = s(18f), bottom = s(6f)),
        verticalAlignment = Alignment.Bottom
    ) {
        BzText(title, 11f, FontWeight.Black, Bz.dim, letterSpacing = 2.4f)
        Spacer(Modifier.weight(1f))
        if (trailing != null) BzText(trailing, 9.5f, FontWeight.Bold, Bz.gold)
    }
}

@Composable
fun BzIcon(kind: String, sz: Float, color: Color, modifier: Modifier = Modifier, filled: Boolean = false) {
    Canvas(modifier.size(s(sz))) {
        val w = this.size.width
        val h = this.size.height
        val stroke = Stroke(width = w * 0.095f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(block: Path.() -> Unit): Path = Path().apply(block)
        when (kind) {
            "home" -> drawPath(p {
                moveTo(w * 0.14f, h * 0.45f); lineTo(w * 0.5f, h * 0.15f); lineTo(w * 0.86f, h * 0.45f)
                lineTo(w * 0.86f, h * 0.84f); lineTo(w * 0.14f, h * 0.84f); close()
            }, color, style = stroke)
            "search" -> {
                drawCircle(color, radius = w * 0.29f, center = Offset(w * 0.46f, h * 0.46f), style = stroke)
                drawLine(color, Offset(w * 0.68f, h * 0.68f), Offset(w * 0.86f, h * 0.86f), strokeWidth = w * 0.095f, cap = StrokeCap.Round)
            }
            "dl" -> {
                drawLine(color, Offset(w * 0.5f, h * 0.15f), Offset(w * 0.5f, h * 0.6f), strokeWidth = w * 0.095f, cap = StrokeCap.Round)
                drawPath(p {
                    moveTo(w * 0.33f, h * 0.44f); lineTo(w * 0.5f, h * 0.61f); lineTo(w * 0.67f, h * 0.44f)
                }, color, style = stroke)
                drawPath(p {
                    moveTo(w * 0.18f, h * 0.72f); lineTo(w * 0.18f, h * 0.8f)
                    lineTo(w * 0.82f, h * 0.8f); lineTo(w * 0.82f, h * 0.72f)
                }, color, style = stroke)
            }
            "code" -> {
                drawPath(p {
                    moveTo(w * 0.36f, h * 0.75f); lineTo(w * 0.17f, h * 0.5f); lineTo(w * 0.36f, h * 0.25f)
                }, color, style = stroke)
                drawPath(p {
                    moveTo(w * 0.64f, h * 0.25f); lineTo(w * 0.83f, h * 0.5f); lineTo(w * 0.64f, h * 0.75f)
                }, color, style = stroke)
            }
            "user" -> {
                drawCircle(color, radius = w * 0.19f, center = Offset(w * 0.5f, h * 0.35f), style = stroke)
                drawPath(p {
                    moveTo(w * 0.19f, h * 0.86f)
                    cubicTo(w * 0.24f, h * 0.63f, w * 0.4f, h * 0.6f, w * 0.5f, h * 0.6f)
                    cubicTo(w * 0.6f, h * 0.6f, w * 0.76f, h * 0.63f, w * 0.81f, h * 0.86f)
                }, color, style = stroke)
            }
            "filter" -> {
                for (i in 0..2) {
                    val y = h * (0.24f + i * 0.26f)
                    drawLine(color, Offset(w * 0.12f, y), Offset(w * 0.88f, y), strokeWidth = w * 0.085f, cap = StrokeCap.Round)
                    val kx = if (i == 0) w * 0.62f else if (i == 1) w * 0.36f else w * 0.7f
                    drawCircle(Neo.bg, radius = w * 0.075f, center = Offset(kx, y))
                    drawCircle(color, radius = w * 0.075f, center = Offset(kx, y), style = Stroke(width = w * 0.07f))
                }
            }
            "games" -> {
                drawRoundRect(
                    color,
                    topLeft = Offset(w * 0.1f, h * 0.24f),
                    size = androidx.compose.ui.geometry.Size(w * 0.8f, h * 0.52f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.2f),
                    style = stroke
                )
                drawCircle(color, radius = w * 0.045f, center = Offset(w * 0.36f, h * 0.5f))
                drawCircle(color, radius = w * 0.045f, center = Offset(w * 0.64f, h * 0.5f))
            }
            "bell" -> {
                drawPath(p {
                    moveTo(w * 0.26f, h * 0.66f)
                    cubicTo(w * 0.33f, h * 0.6f, w * 0.32f, h * 0.42f, w * 0.34f, h * 0.36f)
                    cubicTo(w * 0.38f, h * 0.2f, w * 0.62f, h * 0.2f, w * 0.66f, h * 0.36f)
                    cubicTo(w * 0.68f, h * 0.42f, w * 0.67f, h * 0.6f, w * 0.74f, h * 0.66f)
                    close()
                }, color, style = stroke)
                drawPath(p {
                    moveTo(w * 0.43f, h * 0.79f)
                    cubicTo(w * 0.46f, h * 0.85f, w * 0.54f, h * 0.85f, w * 0.57f, h * 0.79f)
                }, color, style = stroke)
            }
            "plus" -> {
                drawLine(color, Offset(w * 0.5f, h * 0.22f), Offset(w * 0.5f, h * 0.78f), w * 0.1f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.22f, h * 0.5f), Offset(w * 0.78f, h * 0.5f), w * 0.1f, StrokeCap.Round)
            }
            "chev" -> drawPath(p {
                moveTo(w * 0.62f, h * 0.24f); lineTo(w * 0.36f, h * 0.5f); lineTo(w * 0.62f, h * 0.76f)
            }, color, style = stroke)
            "chevleft" -> drawPath(p {
                moveTo(w * 0.38f, h * 0.24f); lineTo(w * 0.64f, h * 0.5f); lineTo(w * 0.38f, h * 0.76f)
            }, color, style = stroke)
            "star" -> {
                val path = p {
                    moveTo(w * 0.5f, h * 0.14f); lineTo(w * 0.61f, h * 0.39f); lineTo(w * 0.88f, h * 0.42f)
                    lineTo(w * 0.68f, h * 0.6f); lineTo(w * 0.74f, h * 0.86f); lineTo(w * 0.5f, h * 0.73f)
                    lineTo(w * 0.26f, h * 0.86f); lineTo(w * 0.32f, h * 0.6f); lineTo(w * 0.12f, h * 0.42f)
                    lineTo(w * 0.39f, h * 0.39f); close()
                }
                drawPath(path, color, style = if (filled) androidx.compose.ui.graphics.drawscope.Fill else stroke)
            }
            "chart" -> {
                drawLine(color, Offset(w * 0.14f, h * 0.16f), Offset(w * 0.14f, h * 0.84f), w * 0.09f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.14f, h * 0.84f), Offset(w * 0.86f, h * 0.84f), w * 0.09f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.34f, h * 0.72f), Offset(w * 0.34f, h * 0.52f), w * 0.1f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.53f, h * 0.72f), Offset(w * 0.53f, h * 0.34f), w * 0.1f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.72f, h * 0.72f), Offset(w * 0.72f, h * 0.44f), w * 0.1f, StrokeCap.Round)
            }
            "check" -> drawPath(p {
                moveTo(w * 0.2f, h * 0.52f); lineTo(w * 0.42f, h * 0.74f); lineTo(w * 0.8f, h * 0.28f)
            }, color, style = stroke)
            "play" -> drawPath(p {
                moveTo(w * 0.3f, h * 0.18f); lineTo(w * 0.82f, h * 0.5f); lineTo(w * 0.3f, h * 0.82f); close()
            }, color, style = androidx.compose.ui.graphics.drawscope.Fill)
            "edit" -> {
                drawPath(p {
                    moveTo(w * 0.16f, h * 0.84f); lineTo(w * 0.3f, h * 0.8f); lineTo(w * 0.78f, h * 0.32f)
                    lineTo(w * 0.62f, h * 0.16f); lineTo(w * 0.14f, h * 0.64f); close()
                }, color, style = stroke)
            }
            "trash" -> {
                drawPath(p {
                    moveTo(w * 0.22f, h * 0.28f); lineTo(w * 0.78f, h * 0.28f)
                }, color, style = stroke)
                drawPath(p {
                    moveTo(w * 0.3f, h * 0.28f); lineTo(w * 0.34f, h * 0.86f); lineTo(w * 0.66f, h * 0.86f); lineTo(w * 0.7f, h * 0.28f)
                }, color, style = stroke)
            }
            "close" -> {
                drawLine(color, Offset(w * 0.26f, h * 0.26f), Offset(w * 0.74f, h * 0.74f), w * 0.1f, StrokeCap.Round)
                drawLine(color, Offset(w * 0.74f, h * 0.26f), Offset(w * 0.26f, h * 0.74f), w * 0.1f, StrokeCap.Round)
            }
            "eye" -> {
                drawPath(p {
                    moveTo(w * 0.1f, h * 0.5f)
                    cubicTo(w * 0.28f, h * 0.22f, w * 0.72f, h * 0.22f, w * 0.9f, h * 0.5f)
                    cubicTo(w * 0.72f, h * 0.78f, w * 0.28f, h * 0.78f, w * 0.1f, h * 0.5f)
                    close()
                }, color, style = stroke)
                drawCircle(color, radius = w * 0.13f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)
            }
            "eyeoff" -> {
                drawPath(p {
                    moveTo(w * 0.1f, h * 0.5f)
                    cubicTo(w * 0.28f, h * 0.26f, w * 0.72f, h * 0.26f, w * 0.9f, h * 0.5f)
                }, color, style = stroke)
                drawLine(color, Offset(w * 0.2f, h * 0.78f), Offset(w * 0.8f, h * 0.22f), w * 0.095f, StrokeCap.Round)
            }
            "back" -> drawPath(p {
                moveTo(w * 0.62f, h * 0.2f); lineTo(w * 0.32f, h * 0.5f); lineTo(w * 0.62f, h * 0.8f)
            }, color, style = stroke)
        }
    }
}

@Composable
fun NavItem(kind: String, label: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(s(64f)).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BzIcon(kind, 20f, if (selected) Bz.gold else Color(0xFF9C8B76))
        Spacer(Modifier.height(s(5f)))
        BzText(label, 9f, FontWeight.Bold, if (selected) Bz.gold else Color(0xFF9C8B76), align = TextAlign.Center)
    }
}

@Composable
fun BottomBar(items: List<Triple<String, String, String>>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(s(84f))
            .background(Color(0xF0070503))
            .border(0.6.dp, Color(0x3DD8A86A))
            .padding(top = s(14f), bottom = s(12f)),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { i, it ->
            NavItem(it.first, it.second, selected == i) { onSelect(i) }
        }
    }
}

@Composable
fun Pill(text: String, color: Color = Bz.gold, bg: Color = Color(0x1FD8A86A)) {
    Box(
        Modifier
            .clip(RoundedCornerShape(s(20f)))
            .background(bg)
            .padding(horizontal = s(9f), vertical = s(4f))
    ) { BzText(text, 9f, FontWeight.Black, color, letterSpacing = 0.6f) }
}

@Composable
fun Dot(color: Color = Bz.gold, sz: Float = 5f) {
    Canvas(Modifier.size(s(sz))) { drawCircle(color, radius = this.size.width / 2f) }
}

@Composable
fun ProgressBar(progress: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(s(4f))
            .clip(RoundedCornerShape(s(4f)))
            .background(Color(0x33FFE8C8))
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(s(4f)))
                .background(bronzeBrush(300f, 8f))
        )
    }
}
