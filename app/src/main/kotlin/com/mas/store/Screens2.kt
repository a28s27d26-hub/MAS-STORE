package com.mas.store

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun Tile(a: App, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Glass(
        modifier
            .height(s(132f))
            .clickable(onClick = onClick),
        radius = 22f
    ) {
        Column(Modifier.fillMaxSize().padding(s(13f))) {
            AppIcon(a, 36f, 11f, 12f)
            Spacer(Modifier.weight(1f))
            BzText(a.name, 11.5f, FontWeight.Black, Bz.text)
            Spacer(Modifier.height(s(3f)))
            BzText(ratingLabel(a) + " · " + a.category, 8.5f, FontWeight.Normal, Color(0x73F2E7D6))
        }
    }
}

@Composable
fun BackRow(title: String, subtitle: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(s(38f)).clickable(onClick = onBack),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BzIcon("chevleft", 12f, Color(0x8CF2E7D6))
        Spacer(Modifier.width(s(6f)))
        BzText(title, 9f, FontWeight.Bold, Color(0x6BF2E7D6), letterSpacing = 2.2f)
        Spacer(Modifier.weight(1f))
        BzText(subtitle, 9f, FontWeight.Bold, Color(0x6BF2E7D6), letterSpacing = 2.2f)
    }
}

@Composable
fun AppDetailScreen(appId: String, onBack: () -> Unit, onOpenUpdates: () -> Unit) {
    val ctx = LocalContext.current
    val app = Store.byId(appId)
    var reviews by remember { mutableStateOf<List<Review>>(emptyList()) }
    LaunchedEffect(appId) {
        runCatching { reviews = Repo.reviews(appId) }
    }
    if (app == null) {
        Column(Modifier.fillMaxSize().padding(s(16f))) {
            BackRow("صفحة التطبيق", "برونز", onBack)
            Spacer(Modifier.height(s(40f)))
            BzText("التطبيق غير متاح", 16f, FontWeight.Bold, Bz.text)
        }
        return
    }
    val installedCode = Store.installedCode(app.pkg)
    val dl = Downloads.map[app.id]
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = s(16f))
    ) {
        Spacer(Modifier.height(s(4f)))
        BackRow("صفحة التطبيق", "برونز · " + app.category, onBack)

        // pedestal
        Spacer(Modifier.height(s(8f)))
        Box(
            Modifier
                .fillMaxWidth()
                .height(s(300f))
                .clip(RoundedCornerShape(topStart = s(150f), topEnd = s(150f), bottomStart = s(26f), bottomEnd = s(26f)))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF3A2613), Color(0xFF1A1108), Color(0xFF0D0805)),
                        start = Offset(0f, 0f), end = Offset(100f, 900f)
                    )
                )
                .border(s(1f), Color(0x24FFE8C8), RoundedCornerShape(topStart = s(150f), topEnd = s(150f), bottomStart = s(26f), bottomEnd = s(26f)))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0x6BF0D3A6), Color(0x29C08C4C), Color(0x00000000)),
                        center = Offset(size.width / 2f, size.height * 0.28f),
                        radius = size.width * 0.34f
                    ),
                    radius = size.width * 0.30f,
                    center = Offset(size.width / 2f, size.height * 0.28f)
                )
            }
            Box(Modifier.align(Alignment.TopCenter).padding(top = s(96f))) {
                AppIcon(app, 96f, 26f, 34f)
            }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(s(56f))
                    .background(Brush.verticalGradient(listOf(Color(0x00000000), Color(0x80000000))))
            )
        }

        Spacer(Modifier.height(s(16f)))
        BzText(app.name, 26f, FontWeight.Black, Bz.text, letterSpacing = -0.8f, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(s(6f)))
        BzText(
            app.developer + " · " + ratingLabel(app) + " · " + shortSize(app.apkSize),
            10.5f, FontWeight.Normal, Color(0x73F2E7D6),
            align = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(s(16f)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(s(9f))) {
            Cell("الإصدار", app.versionName, Modifier.weight(1f))
            Cell("التنزيلات", ar(app.downloads), Modifier.weight(1f))
        }
        Spacer(Modifier.height(s(9f)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(s(9f))) {
            Cell("آخر تحديث", monthAr(app.updatedAt), Modifier.weight(1f))
            Cell("المتطلبات", app.minAndroid, Modifier.weight(1f))
        }

        if (app.description.isNotBlank()) {
            Spacer(Modifier.height(s(14f)))
            BzText(app.description, 11f, FontWeight.Normal, Color(0x85F2E7D6), lineHeight = 19.8f, maxLines = 8)
        }

        if (app.changelog.isNotBlank()) {
            SectionTitle("جديد في " + app.versionName)
            Glass(Modifier.fillMaxWidth(), radius = 14f) {
                Box(Modifier.padding(s(12f))) {
                    BzText(app.changelog, 10f, FontWeight.Normal, Color(0x80F2E7D6), lineHeight = 17f, maxLines = 6)
                }
            }
        }

        SectionTitle("آراء المستخدمين", if (reviews.isEmpty()) "لسه مفيش تقييمات" else app.ratingText + " من ٥")
        if (reviews.isEmpty()) {
            Glass(Modifier.fillMaxWidth(), radius = 14f) {
                Box(Modifier.padding(s(13f))) {
                    BzText("أول تقييم لتطبيق " + app.name + " هيظهر هنا.", 10f, FontWeight.Normal, Color(0x80F2E7D6), lineHeight = 16f, maxLines = 2)
                }
            }
        }
        if (reviews.isNotEmpty()) {
            reviews.take(4).forEach { r ->
                Glass(Modifier.fillMaxWidth().padding(bottom = s(8f)), radius = 14f) {
                    Column(Modifier.padding(horizontal = s(13f), vertical = s(11f))) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            BzText(r.author, 10.5f, FontWeight.Black, Bz.text)
                            Spacer(Modifier.weight(1f))
                            BzText("★★★★★", 9f, FontWeight.Bold, Bz.gold)
                        }
                        Spacer(Modifier.height(s(5f)))
                        BzText(r.body, 10f, FontWeight.Normal, Color(0x80F2E7D6), lineHeight = 16f, maxLines = 3)
                    }
                }
            }
        }
        Spacer(Modifier.height(s(90f)))
    }

    // install bar pinned at the bottom
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        val state = dl?.state
        val label = when {
            state == "downloading" -> "جاري التحميل · " + ar(((dl?.progress ?: 0f) * 100).toInt()) + "٪"
            state == "installing" -> "جاري التثبيت…"
            state == "error" -> "تعذر التحميل — حاول مرة أخرى"
            installedCode != null && installedCode < app.versionCode -> "تحديث " + app.name
            installedCode != null -> "فتح " + app.name
            else -> "تحميل من برونز"
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = s(16f)).padding(bottom = s(12f))) {
            if (state == "downloading" && dl != null) {
                ProgressBar(dl.progress, Modifier.padding(bottom = s(8f)))
            }
            Bronze(
                Modifier
                    .fillMaxWidth()
                    .height(s(52f))
                    .clickable {
                        if (installedCode != null && installedCode >= app.versionCode) openApp(ctx, app.pkg)
                        else Downloads.start(ctx, app)
                    },
                radius = 14f
            ) {
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BzIcon(if (installedCode != null && installedCode >= app.versionCode) "play" else "dl", 15f, Bz.ink)
                    Spacer(Modifier.width(s(8f)))
                    BzText(label, 13f, FontWeight.Black, Bz.ink)
                }
            }
        }
    }
}

@Composable
fun Cell(k: String, v: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(s(14f)))
            .background(glassBrush(200f, 200f))
            .border(s(1f), Color(0x26FFE8C8), RoundedCornerShape(s(14f)))
            .padding(s(12f))
    ) {
        Column {
            BzText(k, 8f, FontWeight.Black, Color(0x6BF2E7D6), letterSpacing = 1.8f)
            Spacer(Modifier.height(s(5f)))
            BzText(v, 13f, FontWeight.Black, Bz.text)
        }
    }
}

@Composable
fun SearchScreen(onOpen: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val apps = Store.apps
    val res = if (q.isBlank()) apps else apps.filter {
        it.name.contains(q, true) || it.category.contains(q, true) || it.developer.contains(q, true)
    }
    Column(Modifier.fillMaxSize().padding(horizontal = s(16f))) {
        Spacer(Modifier.height(s(8f)))
        Row(Modifier.fillMaxWidth().height(s(48f)), verticalAlignment = Alignment.CenterVertically) {
            BzText("بحث", 20f, FontWeight.Black, Bz.text)
        }
        Glass(Modifier.fillMaxWidth().height(s(46f)), radius = 14f) {
            Row(Modifier.fillMaxSize().padding(horizontal = s(14f)), verticalAlignment = Alignment.CenterVertically) {
                BzIcon("search", 16f, Color(0x80F2E7D6))
                Spacer(Modifier.width(s(10f)))
                Box(Modifier.weight(1f)) {
                    if (q.isEmpty()) BzText("ابحث عن تطبيق أو لعبة", 11.5f, FontWeight.Normal, Color(0x59F2E7D6))
                    BasicTextField(
                        value = q,
                        onValueChange = { q = it },
                        singleLine = true,
                        textStyle = TextStyle(color = Bz.text, fontSize = ts(11.5f), fontFamily = Cairo)
                    )
                }
            }
        }
        Spacer(Modifier.height(s(10f)))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (res.isEmpty()) {
                Spacer(Modifier.height(s(40f)))
                BzText("لا يوجد تطبيق بهذا الاسم", 12f, FontWeight.Bold, Color(0x80F2E7D6), align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            res.forEach { a -> AppRow(a) { onOpen(a.id) } }
            Spacer(Modifier.height(s(20f)))
        }
    }
}

@Composable
fun DownloadsScreen(onOpen: (String) -> Unit, onOpenApp: (String) -> Unit) {
    val active = Downloads.map.entries.toList()
    val installedApps = Store.apps.filter { Store.installed.containsKey(it.pkg) }
    Column(Modifier.fillMaxSize().padding(horizontal = s(16f)).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(s(8f)))
        Row(Modifier.fillMaxWidth().height(s(48f)), verticalAlignment = Alignment.CenterVertically) {
            BzText("تنزيلاتي", 20f, FontWeight.Black, Bz.text)
        }
        if (active.isNotEmpty()) {
            SectionTitle("جاري الآن", ar(active.size))
            active.forEach { e ->
                val a = Store.byId(e.key)
                if (a != null) {
                    Glass(Modifier.fillMaxWidth().padding(bottom = s(8f)), radius = 16f) {
                        Column(Modifier.padding(s(12f))) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AppIcon(a, 34f, 10f, 12f)
                                Spacer(Modifier.width(s(10f)))
                                BzText(a.name, 12f, FontWeight.Bold, Bz.text)
                                Spacer(Modifier.weight(1f))
                                BzText(
                                    if (e.value.state == "installing") "تثبيت" else ar((e.value.progress * 100).toInt()) + "٪",
                                    10f, FontWeight.Black, Bz.gold
                                )
                            }
                            Spacer(Modifier.height(s(8f)))
                            ProgressBar(e.value.progress)
                        }
                    }
                }
            }
        }
        SectionTitle("المثبتة", ar(installedApps.size))
        if (installedApps.isEmpty()) {
            Spacer(Modifier.height(s(16f)))
            BzText("لا يوجد تطبيق مثبّت بعد", 11.5f, FontWeight.Normal, Color(0x73F2E7D6))
        }
        installedApps.forEach { a ->
            Row(
                Modifier.fillMaxWidth().height(s(66f)).clickable { onOpenApp(a.pkg) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIcon(a, 36f, 12f, 12f)
                Spacer(Modifier.width(s(12f)))
                Column(Modifier.weight(1f)) {
                    BzText(a.name, 12.5f, FontWeight.Bold, Bz.text)
                    Spacer(Modifier.height(s(3f)))
                    BzText("مثبّت · " + a.versionName, 9f, FontWeight.Normal, Color(0x6BF2E7D6))
                }
                BzText("فتح", 9.5f, FontWeight.Black, Bz.gold, letterSpacing = 0.8f)
            }
        }
        Spacer(Modifier.height(s(20f)))
    }
}

@Composable
fun UpdatesScreen(onOpen: (String) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val updates = Store.updates
    Column(Modifier.fillMaxSize().padding(horizontal = s(16f))) {
        Spacer(Modifier.height(s(4f)))
        BackRow("التحديثات", "برونز", onBack)
        Spacer(Modifier.height(s(8f)))
        BzText(
            if (updates.isEmpty()) "كل تطبيقاتك محدّثة" else ar(updates.size) + " تطبيقات تحتاج تحديث",
            18f, FontWeight.Black, Bz.text
        )
        Spacer(Modifier.height(s(12f)))
        if (updates.isNotEmpty()) {
            Bronze(
                Modifier.fillMaxWidth().height(s(46f)).clickable {
                    updates.forEach { Downloads.start(ctx, it) }
                },
                radius = 12f
            ) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    BzIcon("dl", 14f, Bz.ink)
                    Spacer(Modifier.width(s(8f)))
                    BzText("تحديث الكل", 12.5f, FontWeight.Black, Bz.ink)
                }
            }
        }
        Spacer(Modifier.height(s(10f)))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            updates.forEach { a ->
                Row(Modifier.fillMaxWidth().height(s(72f)).clickable { onOpen(a.id) }, verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(a, 40f, 13f, 13f)
                    Spacer(Modifier.width(s(12f)))
                    Column(Modifier.weight(1f)) {
                        BzText(a.name, 12.5f, FontWeight.Bold, Bz.text)
                        Spacer(Modifier.height(s(3f)))
                        BzText("الإصدار " + a.versionName + " · " + shortSize(a.apkSize), 9f, FontWeight.Normal, Color(0x6BF2E7D6))
                    }
                    BzText("تحديث", 9.5f, FontWeight.Black, Bz.gold, letterSpacing = 0.8f)
                }
            }
            if (updates.isEmpty()) {
                val installedApps = Store.apps.filter { Store.installed.containsKey(it.pkg) }
                SectionTitle("تطبيقاتك", ar(installedApps.size))
                if (installedApps.isEmpty()) {
                    BzText("لسه مفيش تطبيق متثبت من المتجر", 11f, FontWeight.Normal, Color(0x73F2E7D6), lineHeight = 18f, maxLines = 2)
                }
                installedApps.forEach { a ->
                    Row(Modifier.fillMaxWidth().height(s(66f)).clickable { onOpen(a.id) }, verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(a, 36f, 12f, 12f)
                        Spacer(Modifier.width(s(12f)))
                        Column(Modifier.weight(1f)) {
                            BzText(a.name, 12.5f, FontWeight.Bold, Bz.text)
                            Spacer(Modifier.height(s(3f)))
                            BzText("محدّث · " + a.versionName, 9f, FontWeight.Normal, Color(0x6BF2E7D6))
                        }
                        BzIcon("check", 14f, Bz.gold)
                    }
                }
            }
            Spacer(Modifier.height(s(20f)))
        }
    }
}

@Composable
fun NotificationsScreen(onOpen: (String) -> Unit, onBack: () -> Unit) {
    val updates = Store.updates
    val newest = Store.apps.take(3)
    Column(Modifier.fillMaxSize().padding(horizontal = s(16f)).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(s(4f)))
        BackRow("التنبيهات", "برونز", onBack)
        Spacer(Modifier.height(s(8f)))
        if (updates.isNotEmpty()) {
            Glass(Modifier.fillMaxWidth(), radius = 16f) {
                Column(Modifier.padding(s(13f))) {
                    BzText(ar(updates.size) + " تطبيقات تحتاج تحديث", 12.5f, FontWeight.Black, Bz.text)
                    Spacer(Modifier.height(s(4f)))
                    BzText(updates.take(3).joinToString("، ") { it.name }, 9.5f, FontWeight.Normal, Color(0x80F2E7D6), maxLines = 2)
                }
            }
            Spacer(Modifier.height(s(8f)))
        }
        SectionTitle("تطبيقات جديدة", ar(newest.size))
        newest.forEach { a ->
            Row(Modifier.fillMaxWidth().height(s(66f)).clickable { onOpen(a.id) }, verticalAlignment = Alignment.CenterVertically) {
                AppIcon(a, 36f, 12f, 12f)
                Spacer(Modifier.width(s(12f)))
                Column(Modifier.weight(1f)) {
                    BzText(a.name, 12.5f, FontWeight.Bold, Bz.text)
                    Spacer(Modifier.height(s(3f)))
                    BzText("أُضيف " + monthAr(a.createdAt), 9f, FontWeight.Normal, Color(0x6BF2E7D6))
                }
                BzText("عرض", 9.5f, FontWeight.Black, Bz.gold)
            }
        }
        Spacer(Modifier.height(s(20f)))
    }
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, single: Boolean = true, height: Float = 46f) {
    Glass(Modifier.fillMaxWidth().height(s(height)), radius = 14f) {
        Column(Modifier.padding(horizontal = s(14f), vertical = s(9f))) {
            BzText(label, 8f, FontWeight.Black, Color(0x59F2E7D6), letterSpacing = 1.4f)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = single,
                textStyle = TextStyle(color = Bz.text, fontSize = ts(11.5f), fontFamily = Cairo),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun DevelopersScreen() {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var idea by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().padding(horizontal = s(16f)).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(s(8f)))
        Row(Modifier.fillMaxWidth().height(s(48f)), verticalAlignment = Alignment.CenterVertically) {
            BzText("المطورين", 20f, FontWeight.Black, Bz.text)
            Spacer(Modifier.weight(1f))
            Pill("قريبًا")
        }
        Spacer(Modifier.height(s(10f)))
        Box(
            Modifier
                .fillMaxWidth()
                .height(s(190f))
                .clip(RoundedCornerShape(s(26f)))
                .background(Brush.linearGradient(listOf(Color(0xFF3A2613), Color(0xFF1A1108), Color(0xFF0E0905)), start = Offset(0f, 0f), end = Offset(120f, 600f)))
                .border(s(1f), Color(0x24FFE8C8), RoundedCornerShape(s(26f)))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(listOf(Bz.c1, Bz.c3, Color(0xFF6D451D)), center = Offset(size.width * 0.85f, size.height * 0.1f), radius = size.width * 0.4f),
                    radius = size.width * 0.3f, center = Offset(size.width * 0.85f, size.height * 0.1f)
                )
            }
            Column(Modifier.align(Alignment.BottomStart).padding(s(18f))) {
                BzText("انحت تطبيقك معانا", 22f, FontWeight.Black, Bz.text, letterSpacing = -0.8f)
                Spacer(Modifier.height(s(6f)))
                BzText("برونز بيفتح الباب للمطورين: ارفع تطبيقك، ووصّله لكل المستخدمين من مكان واحد.", 10.5f, FontWeight.Normal, Color(0x80F2E7D6), lineHeight = 17f, maxLines = 3)
            }
        }
        Spacer(Modifier.height(s(16f)))
        SectionTitle("سجّل اهتمامك")
        if (sent) {
            Glass(Modifier.fillMaxWidth(), radius = 16f) {
                Row(Modifier.padding(s(16f)), verticalAlignment = Alignment.CenterVertically) {
                    BzIcon("check", 18f, Bz.gold)
                    Spacer(Modifier.width(s(10f)))
                    BzText("وصلنا طلبك، هنكلّمك أول ما باب النشر يفتح", 11.5f, FontWeight.Bold, Bz.text, maxLines = 2)
                }
            }
        } else {
            Field("الاسم", name, { name = it })
            Spacer(Modifier.height(s(8f)))
            Field("وسيلة تواصل (تليجرام / إيميل)", contact, { contact = it })
            Spacer(Modifier.height(s(8f)))
            Field("فكرة التطبيق", idea, { idea = it }, single = false, height = 86f)
            Spacer(Modifier.height(s(12f)))
            Bronze(
                Modifier.fillMaxWidth().height(s(48f)).clickable {
                    if (!busy && name.isNotBlank()) {
                        busy = true
                        scope.launch {
                            runCatching { Repo.developerRequest(name, contact, idea) }
                                .onSuccess { sent = true }
                            busy = false
                        }
                    }
                },
                radius = 14f
            ) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    BzText(if (busy) "جاري الإرسال…" else "أرسل الطلب", 12.5f, FontWeight.Black, Bz.ink)
                }
            }
        }
        Spacer(Modifier.height(s(24f)))
    }
}

@Composable
fun AccountScreen(onUpdates: () -> Unit) {
    val ctx = LocalContext.current
    val installedCount = Store.installed.size
    Column(Modifier.fillMaxSize().padding(horizontal = s(16f)).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(s(8f)))
        Row(Modifier.fillMaxWidth().height(s(48f)), verticalAlignment = Alignment.CenterVertically) {
            BzText("حسابي", 20f, FontWeight.Black, Bz.text)
        }
        Glass(Modifier.fillMaxWidth(), radius = 20f) {
            Row(Modifier.padding(s(16f)), verticalAlignment = Alignment.CenterVertically) {
                Mark("M", 46f, 14f, 18f)
                Spacer(Modifier.width(s(12f)))
                Column {
                    BzText("MAS STORE", 14f, FontWeight.Black, Bz.text)
                    Spacer(Modifier.height(s(3f)))
                    BzText("الإصدار " + Cfg.VERSION + " · برونز", 9.5f, FontWeight.Normal, Color(0x73F2E7D6))
                }
            }
        }
        Spacer(Modifier.height(s(12f)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(s(9f))) {
            Cell("تطبيقاتي", ar(installedCount), Modifier.weight(1f))
            Cell("التحديثات", ar(Store.updates.size), Modifier.weight(1f))
        }
        Spacer(Modifier.height(s(14f)))
        SectionTitle("إعدادات")
        AccountRow("تحديثات التطبيقات", ar(Store.updates.size) + " متاح", onUpdates)
        AccountRow("تحديث الكتالوج", if (Store.loading) "…" else "الآن", { Store.refresh() })
        AccountRow("التنبيهات", "مفعّلة", {
            runCatching {
                val i = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                i.putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(i)
            }
        })
        Spacer(Modifier.height(s(14f)))
        BzText("صنع في برونز · MAS BRONZE", 9f, FontWeight.Bold, Color(0x40F2E7D6), letterSpacing = 2f, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(s(24f)))
    }
}

@Composable
fun AccountRow(title: String, trailing: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(s(52f)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BzText(title, 12f, FontWeight.Bold, Bz.text)
        Spacer(Modifier.weight(1f))
        BzText(trailing, 10f, FontWeight.Black, Bz.gold)
        Spacer(Modifier.width(s(6f)))
        BzIcon("chev", 12f, Color(0x59F2E7D6))
    }
}
