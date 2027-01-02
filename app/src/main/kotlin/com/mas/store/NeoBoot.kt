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
 * The opening state: the gem inside a circular ring, never an empty screen.
 * It stays for at most ten seconds; after that the store says it cannot reach the internet.
 */
@Composable
fun NeoLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.fillMaxSize(),
                    color = Neo.accent,
                    strokeWidth = 3.dp,
                    trackColor = Neo.sunken
                )
                GemTile(64f)
            }
            Spacer(Modifier.height(18.dp))
            NText(t("loading_store"), 12f, Neo.dim, FontWeight.SemiBold)
        }
    }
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
