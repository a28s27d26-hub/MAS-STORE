package com.mas.store

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The opening state: the gem and a skeleton of the page being filled, never an empty screen.
 * It stays for at most ten seconds; after that the store says it cannot reach the internet.
 */
@Composable
fun NeoLoading() {
    val t = rememberInfiniteTransition(label = "load")
    val a by t.animateFloat(0.35f, 0.85f, infiniteRepeatable(tween(850), RepeatMode.Reverse), label = "a")
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.End) {
                NText(t("store"), 21.5f, Neo.text, FontWeight.Bold, spacing = -0.4f)
                Spacer(Modifier.height(3.dp))
                NText(t("loading_store"), 10f, Neo.dim)
            }
            Spacer(Modifier.weight(1f))
            GemTile(46f, 0.9f + a * 0.1f)
        }
        Spacer(Modifier.height(18.dp))
        Skeleton(Modifier.fillMaxWidth().height(46.dp), 23f, a)
        Spacer(Modifier.height(10.dp))
        Skeleton(Modifier.fillMaxWidth().height(46.dp), 23f, a)
        Spacer(Modifier.height(18.dp))
        Skeleton(Modifier.fillMaxWidth().height(120.dp), 24f, a)
        Spacer(Modifier.height(12.dp))
        Skeleton(Modifier.fillMaxWidth().height(74.dp), 22f, a)
        Spacer(Modifier.height(10.dp))
        Skeleton(Modifier.fillMaxWidth().height(74.dp), 22f, a)
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun Skeleton(modifier: Modifier, radius: Float, a: Float) {
    Box(
        modifier.clip(RoundedCornerShape(radius.dp)).alpha(a)
            .background(Brush.linearGradient(listOf(Neo.raised, Neo.sunken)))
    )
}

/** The gem on a raised tile: the store's own mark, used on the opening and offline screens. */
@Composable
fun GemTile(size: Float, alpha: Float = 1f) {
    NeoPanel(Modifier.size(size.dp), radius = size * 0.28f, level = 0.7f) {
        Box(Modifier.fillMaxSize().padding(size.dp * 0.18f), contentAlignment = Alignment.Center) {
            Image(
                painter = painterResource(id = R.drawable.gem),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().alpha(alpha)
            )
        }
    }
}

/** No internet: the store says so plainly and offers one button that tries again. */
@Composable
fun NeoOffline(onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        GemTile(84f, 0.55f)
        Spacer(Modifier.height(22.dp))
        NText(t("offline_title"), 19f, Neo.text, FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        NText(t("offline_sub"), 12f, Neo.dim, align = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(22.dp))
        NeoPrimary(
            Modifier.fillMaxWidth().height(52.dp), radius = 17f, onClick = onRetry,
            label = t("retry"), size = 14f
        )
    }
}
