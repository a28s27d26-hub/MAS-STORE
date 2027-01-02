package com.mas.store

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale

@Composable
fun AppIcon(app: App, size: Float, radius: Float, font: Float) {
    if (app.iconUrl.isNotBlank()) {
        AsyncImage(
            model = app.iconUrl,
            contentDescription = app.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(s(size))
                .clip(RoundedCornerShape(s(radius)))
                .border(s(1f), Bz.lineSoft, RoundedCornerShape(s(radius)))
        )
    } else {
        Mark(app.letter, size, radius, font)
    }
}

fun appsCount(n: Int): String = when {
    n == 1 -> "تطبيق واحد"
    n == 2 -> "تطبيقان"
    n <= 10 -> ar(n) + " تطبيقات"
    else -> ar(n) + " تطبيقًا"
}

fun ratingLabel(a: App): String = if (a.rating <= 0.0) "جديد" else "★ " + a.ratingText

fun monthAr(iso: String): String {
    val months = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
    val m = Regex("(\\d{4})-(\\d{2})-(\\d{2})").find(iso) ?: return "—"
    val idx = (m.groupValues[2].toIntOrNull() ?: 1) - 1
    val day = m.groupValues[3].toIntOrNull() ?: return "—"
    return if (idx in 0..11) ar(day) + " " + months[idx] else "—"
}

/** The preparing state: a spinning bronze ring the moment the app opens, until the catalogue is in. */
@Composable
fun PreparingScreen() {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "prep")
    val angle by t.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Restart
        ),
        label = "angle"
    )
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            val ring = s(58f)
            val strokeDp = s(3.2f)
            Canvas(Modifier.size(ring)) {
                val stroke = strokeDp.toPx()
                drawCircle(
                    color = Color(0x33F0D3A6),
                    radius = (size.minDimension - stroke) / 2f,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke)
                )
                rotate(angle) {
                    drawArc(
                        brush = Brush.sweepGradient(listOf(Color(0x00F0D3A6), Color(0xFFF0D3A6), Color(0xFFB9823F))),
                        startAngle = 0f,
                        sweepAngle = 120f,
                        useCenter = false,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    )
                }
            }
            DiamondMark(20f, 7f)
        }
        Spacer(Modifier.height(s(18f)))
        BzText("جاري التجهيز", 13f, FontWeight.Black, Bz.text, letterSpacing = 0.4f)
        Spacer(Modifier.height(s(6f)))
        BzText("MAS STORE", 7.5f, FontWeight.Bold, Color(0xFFD9C8AF), letterSpacing = 2.6f, latin = true)
    }
}

@Composable
fun StoreApp(route: androidx.compose.runtime.MutableState<Route>) {
    val first = route.value
    var tab by remember {
        mutableStateOf(
            when (first.open) {
                "search" -> 1
                "downloads" -> 2
                "developers" -> 3
                "account" -> 4
                else -> 0
            }
        )
    }
    var detail by remember { mutableStateOf(if (first.open == "detail" || first.open == "viewer" || first.open == "permission") first.app else null) }
    var viewerFirst by remember { mutableStateOf(first.open == "viewer") }
    var notifs by remember { mutableStateOf(first.open == "notifications") }
    var updatesOnly by remember { mutableStateOf(first.open == "updates") }

    LaunchedEffect(route.value) {
        val r = route.value
        when (r.open) {
            "detail" -> { detail = r.app; viewerFirst = false; updatesOnly = false; notifs = false }
            "viewer" -> { detail = r.app; viewerFirst = true; updatesOnly = false; notifs = false }
            "permission" -> { detail = r.app; viewerFirst = false; updatesOnly = false; notifs = false }
            "updates" -> { updatesOnly = true; notifs = false; detail = null }
            "notifications" -> { notifs = true; updatesOnly = false; detail = null }
            "search" -> { tab = 1; detail = null; updatesOnly = false; notifs = false }
            "downloads" -> { tab = 2; detail = null; updatesOnly = false; notifs = false }
            "developers" -> { tab = 3; detail = null; updatesOnly = false; notifs = false }
            "account" -> { tab = 4; detail = null; updatesOnly = false; notifs = false }
            "home" -> { tab = 0; detail = null; notifs = false; updatesOnly = false }
        }
    }

    BackHandler(enabled = detail != null || notifs || updatesOnly) {
        when {
            updatesOnly -> updatesOnly = false
            notifs -> notifs = false
            else -> detail = null
        }
    }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    // a real preparing state instead of five seconds of nothing
    var holdPrep by remember { mutableStateOf(first.open == "preparing") }
    var minShown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(650); minShown = true }
    BzBackground {
        if (holdPrep || !minShown || (Store.loading && Store.apps.isEmpty())) {
            PreparingScreen()
            return@BzBackground
        }
        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .weight(1f)
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                val id = detail
                when {
                    updatesOnly -> UpdatesScreen(onOpen = { detail = it }, onBack = { updatesOnly = false })
                    notifs -> NotificationsScreen(onOpen = { detail = it }, onBack = { notifs = false })
                    id != null -> AppDetailScreen(
                        appId = id,
                        onBack = { detail = null },
                        onOpenUpdates = { updatesOnly = true },
                        openViewer = viewerFirst,
                        onViewerShown = { viewerFirst = false }
                    )
                    tab == 0 -> StoreHome(
                        onOpen = { detail = it },
                        onBell = { notifs = true },
                        onUpdates = { updatesOnly = true },
                        onDev = { tab = 3 },
                        onSeeAll = { tab = 1 }
                    )
                    tab == 1 -> SearchScreen(onOpen = { detail = it })
                    tab == 2 -> DownloadsScreen(onOpen = { detail = it }, onOpenApp = { openApp(ctx, it) })
                    tab == 3 -> DevelopersScreen()
                    else -> AccountScreen(onUpdates = { updatesOnly = true })
                }
            }
            if (detail == null && !notifs && !updatesOnly) Box(Modifier.navigationBarsPadding()) {
                BottomBar(
                    items = listOf(
                        Triple("home", "المتجر", "المتجر"),
                        Triple("search", "بحث", "بحث"),
                        Triple("dl", "تنزيلاتي", "تنزيلاتي"),
                        Triple("code", "المطورين", "المطورين"),
                        Triple("user", "حسابي", "حسابي")
                    ),
                    selected = tab,
                    onSelect = { tab = it; detail = null; notifs = false; updatesOnly = false }
                )
            }
        }
    }
}

fun openApp(ctx: android.content.Context, pkg: String) {
    val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
    if (i != null) {
        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }
    }
}

@Composable
fun Header(onBell: () -> Unit, updatesCount: Int) {
    Row(Modifier.fillMaxWidth().height(s(48f)), verticalAlignment = Alignment.CenterVertically) {
        DiamondMark(32f, 9f)
        Spacer(Modifier.width(s(10f)))
        Column {
            BzText("ماس ستور", 17f, FontWeight.Black, Bz.text, letterSpacing = -0.4f)
            BzText("MAS STORE", 8f, FontWeight.Bold, Color(0xFFD9C8AF), letterSpacing = 2.4f, latin = true)
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .size(s(31f))
                .clip(RoundedCornerShape(s(9f)))
                .border(s(1f), Color(0x59D8A86A), RoundedCornerShape(s(9f)))
                .clickable(onClick = onBell),
            contentAlignment = Alignment.Center
        ) {
            BzIcon("bell", 15f, Bz.gold)
            if (updatesCount > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = s(4f), end = s(4f))
                        .size(s(7f))
                        .clip(CircleShape)
                        .background(Bz.c1)
                )
            }
        }
    }
}

@Composable
fun StoreHome(
    onOpen: (String) -> Unit,
    onBell: () -> Unit,
    onUpdates: () -> Unit,
    onDev: () -> Unit,
    onSeeAll: () -> Unit
) {
    val apps = Store.apps
    val updates = Store.updates
    val featured = Store.featured
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = s(16f))
    ) {
        Spacer(Modifier.height(s(8f)))
        Header(onBell, updates.size)

        // sculpt / featured
        if (featured != null) {
            Spacer(Modifier.height(s(14f)))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(s(286f))
                    .clip(RoundedCornerShape(s(34f)))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF3A2613), Color(0xFF1A1108), Color(0xFF0E0905)),
                            start = Offset(0f, 0f), end = Offset(120f, 900f)
                        )
                    )
                    .border(s(1f), Color(0x24FFE8C8), RoundedCornerShape(s(34f)))
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Bz.c1, Bz.c3, Color(0xFF6D451D), Color(0xFF2E1D0C)),
                            center = Offset(w * 0.92f, h * 0.08f), radius = w * 0.42f
                        ),
                        radius = w * 0.33f, center = Offset(w * 0.92f, h * 0.02f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFF8A5C2C), Color(0xFF4A2E13), Color(0xFF1C1108)),
                            center = Offset(w * 0.1f, h * 0.95f), radius = w * 0.36f
                        ),
                        radius = w * 0.28f, center = Offset(w * 0.02f, h * 1.02f)
                    )
                }
                Glass(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(s(16f))
                        .fillMaxWidth(),
                    radius = 22f,
                    border = Color(0x38FFE8C8)
                ) {
                    Column(Modifier.padding(horizontal = s(16f), vertical = s(15f))) {
                        BzText("منحوتة الشهر", 8.5f, FontWeight.Black, Bz.cream, letterSpacing = 3f)
                        Spacer(Modifier.height(s(10f)))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(featured, 56f, 16f, 19f)
                            Spacer(Modifier.width(s(12f)))
                            Column {
                                BzText(featured.name, 25f, FontWeight.Black, Bz.text, letterSpacing = -1f)
                                Spacer(Modifier.height(s(4f)))
                                BzText(
                                    featured.category + " · " + ratingLabel(featured) + " · " + shortSize(featured.apkSize),
                                    10f, FontWeight.Normal, Color(0xFFD9C8AF)
                                )
                            }
                        }
                        Spacer(Modifier.height(s(13f)))
                        Bronze(
                            Modifier
                                .fillMaxWidth()
                                .height(s(42f))
                                .clickable { onOpen(featured.id) },
                            radius = 12f
                        ) {
                            Row(
                                Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BzIcon("dl", 14f, Bz.ink)
                                Spacer(Modifier.width(s(7f)))
                                BzText("تثبيت · " + ar(featured.downloads) + " تنزيل", 12.5f, FontWeight.Black, Bz.ink)
                            }
                        }
                    }
                }
            }
        }

        val selected = apps.filter { it.id != featured?.id }.take(3)
        if (selected.isNotEmpty()) {
            SectionTitle("مختارة", appsCount(selected.size))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(s(10f))) {
                selected.forEach { a ->
                    Tile(a, Modifier.width(s(146f))) { onOpen(a.id) }
                }
            }
        }
        Spacer(Modifier.height(s(2f)))
        SectionTitle("كل التطبيقات", appsCount(apps.size))
        Column {
            apps.forEach { a ->
                AppRow(a) { onOpen(a.id) }
            }
        }
        Spacer(Modifier.height(s(12f)))
        DevRow(onDev)
        Spacer(Modifier.height(s(18f)))
    }
}

@Composable
fun AppRow(a: App, onClick: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val installedCode = Store.installedCode(a.pkg)
    val dl = Downloads.map[a.id]
    Row(
        Modifier
            .fillMaxWidth()
            .height(s(66f))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(a, 36f, 12f, 12f)
        Spacer(Modifier.width(s(12f)))
        Column(Modifier.weight(1f)) {
            BzText(a.name, 12.5f, FontWeight.Bold, Bz.text)
            Spacer(Modifier.height(s(3f)))
            val sub = when {
                dl != null && dl.state == "downloading" -> ar((dl.progress * 100).toInt()) + "٪"
                dl != null && dl.state == "installing" -> "جاري التثبيت"
                dl != null && dl.state == "done" -> "مثبّت"
                installedCode != null && installedCode < a.versionCode -> "تحديث متاح · " + a.versionName
                installedCode != null -> "مثبّت · " + a.versionName
                else -> ar(a.downloads) + " تنزيل"
            }
            BzText(sub, 9f, FontWeight.Normal, Color(0xFFD9C8AF))
        }
        val label = when {
            dl != null && dl.state == "downloading" -> ar((dl.progress * 100).toInt()) + "٪"
            dl != null && dl.state == "installing" -> "تثبيت"
            installedCode != null && installedCode < a.versionCode -> "تحديث"
            installedCode != null -> "فتح"
            else -> "تثبيت"
        }
        BzText(label, 9.5f, FontWeight.Black, Bz.gold, letterSpacing = 0.8f)
    }
}

@Composable
fun DevRow(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(s(54f))
            .clip(RoundedCornerShape(s(16f)))
            .background(
                Brush.linearGradient(
                    listOf(Color(0x24D8A86A), Color(0x05D8A86A)),
                    start = Offset(0f, 0f), end = Offset(400f, 0f)
                )
            )
            .border(s(1f), Color(0x52D8A86A), RoundedCornerShape(s(16f)))
            .clickable(onClick = onClick)
            .padding(horizontal = s(13f)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BzIcon("code", 14f, Bz.gold)
        Spacer(Modifier.width(s(10f)))
        Column {
            BzText("المطورين", 10.5f, FontWeight.Black, Bz.text, letterSpacing = 0.8f)
            BzText("انحت تطبيقك معانا", 8.5f, FontWeight.Normal, Color(0xFFD9C8AF))
        }
        Spacer(Modifier.weight(1f))
        BzText("قريبًا", 8.5f, FontWeight.Black, Bz.gold, letterSpacing = 1.6f)
    }
}
