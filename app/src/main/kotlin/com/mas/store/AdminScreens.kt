package com.mas.store

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object Admin {
    var token by mutableStateOf<String?>(null)
    var apps by mutableStateOf<List<App>>(emptyList())
    var stats by mutableStateOf<JSONObject?>(null)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var devs by mutableStateOf<List<Triple<String, String, String>>>(emptyList())

    fun load(c: Context) {
        val t = token ?: return
        loading = true
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val list = Repo.adminApps(t)
                val st = Repo.adminStats(t)
                val dv = Repo.adminDevs(t)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    apps = list
                    stats = st
                    val devList = ArrayList<Triple<String, String, String>>()
                    for (i in 0 until dv.length()) {
                        val o = dv.getJSONObject(i)
                        devList.add(Triple(o.optString("name"), o.optString("contact"), o.optString("idea")))
                    }
                    devs = devList
                    loading = false
                    error = null
                }
            } catch (e: Exception) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    loading = false
                    error = e.message
                }
            }
        }
    }
}

@Composable
fun AdminApp(route: androidx.compose.runtime.MutableState<Route>) {
    val ctx = LocalContext.current
    val prefs = Store.prefs(ctx)
    var token by remember { mutableStateOf(prefs.getString("admin_token", null)) }
    var tab by remember { mutableStateOf(0) }
    var editId by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }

    LaunchedEffect(route.value) {
        val t = route.value.adminToken
        if (t != null) {
            prefs.edit().putString("admin_token", t).apply()
            token = t
        }
        if (route.value.open == "apps") tab = 1
    }

    LaunchedEffect(token) {
        Admin.token = token
        if (token != null) {
            Admin.load(ctx)
            while (true) {
                kotlinx.coroutines.delay(12000)
                Admin.load(ctx)
            }
        }
    }

    BackHandler(enabled = editId != null || adding) { editId = null; adding = false }

    BzBackground {
        if (token == null) {
            AdminLogin { t ->
                prefs.edit().putString("admin_token", t).apply()
                token = t
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).windowInsetsPadding(WindowInsets.statusBars)) {
                    if (adding || editId != null) {
                        AdminEdit(editId) { editId = null; adding = false; Admin.load(ctx) }
                    } else when (tab) {
                        0 -> AdminHome(onAdd = { adding = true }, onEdit = { editId = it }, onOpenDownloads = { tab = 2 })
                        1 -> AdminApps(onAdd = { adding = true }, onEdit = { editId = it })
                        2 -> AdminDownloads()
                        3 -> AdminDevs()
                        else -> AdminAccount { prefs.edit().remove("admin_token").apply(); token = null }
                    }
                }
                Box(Modifier.navigationBarsPadding()) {
                    BottomBar(
                        items = listOf(
                            Triple("chart", "لوحة", "لوحة"),
                            Triple("home", "التطبيقات", "التطبيقات"),
                            Triple("dl", "التنزيلات", "التنزيلات"),
                            Triple("code", "المطورين", "المطورين"),
                            Triple("user", "حسابي", "حسابي")
                        ),
                        selected = tab,
                        onSelect = { tab = it; editId = null; adding = false }
                    )
                }
            }
        }
    }
}


/** Turns a failed call into one short line we can read off a screenshot. */
private fun reason(e: Throwable?): String {
    val m = (e?.message ?: e?.javaClass?.simpleName ?: "خطأ غير معروف").replace("\n", " ")
    return if (m.length > 110) m.take(110) + "…" else m
}

@Composable
fun AdminLogin(onDone: (String) -> Unit) {
    var mode by remember { mutableStateOf("login") }        // login | create | forgot | recovery
    var key by remember { mutableStateOf("") }
    var key2 by remember { mutableStateOf("") }
    var recovery by remember { mutableStateOf("") }
    var newKey by remember { mutableStateOf("") }
    var shownCode by remember { mutableStateOf("") }
    var hasKey by remember { mutableStateOf<Boolean?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        hasKey = runCatching { Repo.adminHasKey() }.getOrNull()
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = s(24f)).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(s(70f)))
        DiamondMark(68f, 20f)
        Spacer(Modifier.height(s(18f)))
        BzText("MAS ADMIN", 22f, FontWeight.Black, Bz.text, letterSpacing = -0.6f)
        Spacer(Modifier.height(s(6f)))
        BzText("لوحة تحكم ماس ستور", 11f, FontWeight.Normal, Color(0xFFD9C8AF))
        Spacer(Modifier.height(s(24f)))

        when (mode) {
            "login" -> {
                Field("مفتاح الدخول", key, { key = it }, secret = true)
                Spacer(Modifier.height(s(12f)))
                Bronze(
                    Modifier.fillMaxWidth().height(s(50f)).clickable {
                        if (!busy && key.length >= 6) {
                            busy = true; msg = null
                            scope.launch {
                                val res = runCatching { Repo.adminLogin(key) }
                                if (res.isSuccess && res.getOrNull() != null) onDone(res.getOrNull()!!)
                                else if (res.isFailure) msg = "مفيش اتصال بالسيرفر — " + reason(res.exceptionOrNull())
                                else msg = "المفتاح غير صحيح"
                                busy = false
                            }
                        }
                    },
                    radius = 14f
                ) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        BzText(if (busy) "جاري الدخول…" else "دخول", 13f, FontWeight.Black, Bz.ink)
                    }
                }
                Spacer(Modifier.height(s(10f)))
                // always offered: if a key already exists the server refuses and says so, which is
                // far better than hiding the way in when the "is there a key?" call cannot answer
                Box(
                    Modifier.fillMaxWidth().height(s(44f)).clickable {
                        key = ""; key2 = ""; msg = null; mode = "create"
                    },
                    contentAlignment = Alignment.Center
                ) {
                    BzText("أول مرة؟ اعمل مفتاح جديد", 11.5f, FontWeight.Black, Bz.gold)
                }
                Box(
                    Modifier.fillMaxWidth().height(s(40f)).clickable {
                        recovery = ""; newKey = ""; msg = null; mode = "forgot"
                    },
                    contentAlignment = Alignment.Center
                ) {
                    BzText("نسيت المفتاح؟", 10.5f, FontWeight.Bold, Color(0xFFCBB89E))
                }
            }

            "create" -> {
                BzText(
                    "اكتب المفتاح اللي هتفتح بيه اللوحة (٦ حروف على الأقل)، وبعده هتلاقي كود استرجاع تحفظه.",
                    9.5f, FontWeight.Normal, Color(0xFFCBB89E), align = TextAlign.Center, lineHeight = 15f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(s(12f)))
                Field("المفتاح الجديد", key, { key = it }, secret = true)
                Spacer(Modifier.height(s(10f)))
                Field("اكتب المفتاح تاني", key2, { key2 = it }, secret = true)
                Spacer(Modifier.height(s(14f)))
                Bronze(
                    Modifier.fillMaxWidth().height(s(50f)).clickable {
                        if (!busy && key.length >= 6) {
                            busy = true; msg = null
                            scope.launch {
                                if (key != key2) {
                                    msg = "المفتاحين مش زي بعض"
                                } else {
                                    val code = recoveryCode()
                                    val res = runCatching { Repo.adminBootstrap(key, code) }
                                    if (res.isSuccess && res.getOrNull() != null) {
                                        shownCode = code
                                        mode = "recovery"
                                    } else if (res.isFailure) {
                                        // nothing about the check matters here: if the server cannot be
                                        // reached we say so and keep what he typed so he can retry
                                        msg = "مفيش اتصال بالسيرفر — " + reason(res.exceptionOrNull())
                                    } else {
                                        msg = "فيه مفتاح موجود بالفعل — استخدم «نسيت المفتاح؟»"
                                        hasKey = true
                                    }
                                }
                                busy = false
                            }
                        }
                    },
                    radius = 14f
                ) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        BzText(if (busy) "جاري الإنشاء…" else "إنشاء المفتاح", 13f, FontWeight.Black, Bz.ink)
                    }
                }
                Spacer(Modifier.height(s(8f)))
                Box(
                    Modifier.fillMaxWidth().height(s(38f)).clickable { mode = "login"; msg = null },
                    contentAlignment = Alignment.Center
                ) { BzText("رجوع", 10.5f, FontWeight.Bold, Color(0xFFCBB89E)) }
            }

            "forgot" -> {
                BzText(
                    "اكتب كود الاسترجاع اللي ظهرلك وقت إنشاء المفتاح، وبعده اختار مفتاح جديد.",
                    9.5f, FontWeight.Normal, Color(0xFFCBB89E), align = TextAlign.Center, lineHeight = 15f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(s(12f)))
                Field("كود الاسترجاع", recovery, { recovery = it })
                Spacer(Modifier.height(s(10f)))
                Field("المفتاح الجديد", newKey, { newKey = it }, secret = true)
                Spacer(Modifier.height(s(14f)))
                Bronze(
                    Modifier.fillMaxWidth().height(s(50f)).clickable {
                        if (!busy && recovery.length >= 8 && newKey.length >= 6) {
                            busy = true; msg = null
                            scope.launch {
                                val res = runCatching { Repo.adminResetKey(recovery, newKey) }
                                if (res.isSuccess && res.getOrNull() != null) onDone(res.getOrNull()!!)
                                else if (res.isFailure) msg = "مفيش اتصال بالسيرفر — " + reason(res.exceptionOrNull())
                                else msg = "كود الاسترجاع مش صح"
                                busy = false
                            }
                        }
                    },
                    radius = 14f
                ) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        BzText(if (busy) "جاري التعيين…" else "تعيين مفتاح جديد", 13f, FontWeight.Black, Bz.ink)
                    }
                }
                Spacer(Modifier.height(s(8f)))
                Box(
                    Modifier.fillMaxWidth().height(s(38f)).clickable { mode = "login"; msg = null },
                    contentAlignment = Alignment.Center
                ) { BzText("رجوع", 10.5f, FontWeight.Bold, Color(0xFFCBB89E)) }
            }

            else -> {
                BzText("احفظ كود الاسترجاع", 13f, FontWeight.Black, Bz.text, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(s(8f)))
                Glass(Modifier.fillMaxWidth(), radius = 16f) {
                    Box(Modifier.padding(s(16f)), contentAlignment = Alignment.Center) {
                        BzText(shownCode, 17f, FontWeight.Black, Bz.gold, letterSpacing = 2f, align = TextAlign.Center)
                    }
                }
                Spacer(Modifier.height(s(10f)))
                BzText(
                    "ده الكود الوحيد اللي بيعيدلك المفتاح لو نسيته. صوّره أو اكتبه في مكان آمن — مش هيظهر تاني.",
                    9.5f, FontWeight.Normal, Color(0xFFE9A07A), align = TextAlign.Center, lineHeight = 15f,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(s(14f)))
                Bronze(
                    Modifier.fillMaxWidth().height(s(50f)).clickable {
                        scope.launch {
                            val t = runCatching { Repo.adminLogin(key) }.getOrNull()
                            if (t != null) onDone(t) else msg = "المفتاح اتعمل — افتح اللوحة واكتبه"
                        }
                    },
                    radius = 14f
                ) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        BzText("حفظته — افتح اللوحة", 13f, FontWeight.Black, Bz.ink)
                    }
                }
            }
        }

        Spacer(Modifier.height(s(14f)))
        if (msg != null) {
            BzText(msg!!, 10.5f, FontWeight.Bold, Color(0xFFE9A07A), align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(s(20f)))
    }
}

private fun todayAr(): String {
    val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return monthAr(f.format(Date()))
}

private fun recoveryCode(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    fun part(): String = (1..4).map { chars[(Math.random() * chars.length).toInt()] }.joinToString("")
    return part() + "-" + part() + "-" + part()
}

@Composable
fun AdminHome(onAdd: () -> Unit, onEdit: (String) -> Unit, onOpenDownloads: () -> Unit) {
    val st = Admin.stats
    val apps = Admin.apps
    val total = st?.optInt("downloads_total", 0) ?: 0
    val count = st?.optInt("apps_count", apps.size) ?: apps.size
    val drafts = st?.optInt("drafts", 0) ?: 0
    val rating = st?.optDouble("rating", 0.0) ?: 0.0
    val today = st?.optInt("today", 0) ?: 0
    val series = st?.optJSONArray("series")

    Column(Modifier.fillMaxSize().padding(horizontal = s(16f)).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(s(10f)))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column {
                BzText("لوحة برونز", 9f, FontWeight.Black, Bz.gold, letterSpacing = 2.8f)
                Spacer(Modifier.height(s(9f)))
                BzText("ماس ستور", 25f, FontWeight.Black, Bz.text, letterSpacing = -1f)
            }
            Spacer(Modifier.weight(1f))
            BzText(todayAr(), 9f, FontWeight.Black, Color(0xFFB9A489), letterSpacing = 2.8f)
        }
        Spacer(Modifier.height(s(16f)))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(s(9f))) {
            StatBlock(ar(total), "تنزيل", "+" + ar(today) + " اليوم", Modifier.weight(1f))
            StatBlock(ar(count), "تطبيقات", ar(drafts) + " مسودة", Modifier.weight(1f))
            StatBlock(ar(String.format("%.1f", rating)), "التقييم", "من ٥", Modifier.weight(1f))
        }
        Spacer(Modifier.height(s(16f)))
        Bars(series)
        SectionTitle("التطبيقات", ar(apps.size) + " تطبيق")
        apps.forEach { a ->
            AdminRow(a) { onEdit(a.id) }
        }
        Spacer(Modifier.height(s(14f)))
        Bronze(
            Modifier.fillMaxWidth().height(s(52f)).clickable(onClick = onAdd),
            radius = 14f
        ) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                BzIcon("plus", 14f, Bz.ink)
                Spacer(Modifier.width(s(8f)))
                BzText("أضف تطبيق", 13f, FontWeight.Black, Bz.ink)
            }
        }
        Spacer(Modifier.height(s(20f)))
    }
}

@Composable
fun StatBlock(value: String, label: String, delta: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(s(20f)))
            .background(glassBrush(200f, 300f))
            .border(s(1f), Color(0x2EFFE8C8), RoundedCornerShape(s(20f)))
            .padding(horizontal = s(12f), vertical = s(14f))
    ) {
        Column {
            BzText(value, 17f, FontWeight.Black, Bz.text, letterSpacing = -0.7f)
            Spacer(Modifier.height(s(6f)))
            BzText(label, 8f, FontWeight.Black, Color(0xFFB9A489), letterSpacing = 1.4f)
            Spacer(Modifier.height(s(5f)))
            BzText(delta, 8f, FontWeight.Black, Bz.gold)
        }
    }
}

@Composable
fun Bars(series: JSONArray?, apps: List<App> = emptyList()) {
    val values = ArrayList<Float>()
    if (series != null) {
        for (i in 0 until series.length()) values.add(series.getJSONObject(i).optInt("c", 0).toFloat())
    }
    val max = (values.maxOrNull() ?: 0f).coerceAtLeast(1f)
    Row(
        Modifier
            .fillMaxWidth()
            .height(s(104f))
            .padding(bottom = s(0f)),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(s(9f))
    ) {
        // the row runs right-to-left, so newest first puts today on the right like the mockup
        val list = (if (values.isEmpty()) List(7) { 0f } else values).reversed()
        list.forEachIndexed { i, v ->
            val h = (0.14f + 0.86f * (v / max)).coerceIn(0.1f, 1f)
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(h)
                    .clip(RoundedCornerShape(topStart = s(6f), topEnd = s(6f), bottomStart = s(2f), bottomEnd = s(2f)))
                    .background(
                        if (i == 0) Brush.verticalGradient(listOf(Color(0xFFFFF3DD), Bz.c2))
                        else Brush.verticalGradient(listOf(Bz.c1, Color(0xFFA2703A)))
                    )
            )
        }
    }
    Box(Modifier.fillMaxWidth().height(s(1f)).background(Color(0x24FFE8C8)))
}

@Composable
fun AdminRow(a: App, onEdit: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(s(66f)).clickable(onClick = onEdit),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(a, 36f, 12f, 12f)
        Spacer(Modifier.width(s(12f)))
        Column(Modifier.weight(1f)) {
            BzText(a.name, 12.5f, FontWeight.Bold, Bz.text)
            Spacer(Modifier.height(s(3f)))
            BzText(ar(a.downloads) + " تنزيل · " + a.versionName, 9f, FontWeight.Normal, Color(0xFFD9C8AF))
        }
        BzText(if (a.published) "منشور" else "مسودة", 9.5f, FontWeight.Black, if (a.published) Bz.gold else Color(0xFFB0A08C), letterSpacing = 0.8f)
    }
}

@Composable
fun AdminApps(onAdd: () -> Unit, onEdit: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = s(16f)).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(s(10f)))
        Row(Modifier.fillMaxWidth().height(s(48f)), verticalAlignment = Alignment.CenterVertically) {
            BzText("التطبيقات", 20f, FontWeight.Black, Bz.text)
            Spacer(Modifier.weight(1f))
        }
        Admin.apps.forEach { a -> AdminRow(a) { onEdit(a.id) } }
        Spacer(Modifier.height(s(16f)))
        Bronze(Modifier.fillMaxWidth().height(s(52f)).clickable(onClick = onAdd), radius = 14f) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                BzIcon("plus", 14f, Bz.ink)
                Spacer(Modifier.width(s(8f)))
                BzText("أضف تطبيق", 13f, FontWeight.Black, Bz.ink)
            }
        }
        Spacer(Modifier.height(s(20f)))
    }
}

data class ApkInfo(val pkg: String, val versionName: String, val versionCode: Int, val size: Long, val icon: ByteArray?)

fun readApk(ctx: Context, uri: Uri): ApkInfo? {
    return try {
        val tmp = File(ctx.cacheDir, "inspect.apk")
        ctx.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
        val pm = ctx.packageManager
        val info = pm.getPackageArchiveInfo(tmp.absolutePath, 0) ?: return null
        info.applicationInfo?.sourceDir = tmp.absolutePath
        info.applicationInfo?.publicSourceDir = tmp.absolutePath
        var icon: ByteArray? = null
        try {
            val d = pm.getApplicationIcon(info.applicationInfo)
            val bmp = if (d is BitmapDrawable) d.bitmap else {
                val w = if (d.intrinsicWidth > 0) d.intrinsicWidth else 192
                val h = if (d.intrinsicHeight > 0) d.intrinsicHeight else 192
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, w, h); d.draw(android.graphics.Canvas(it)) }
            }
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.PNG, 92, out)
            icon = out.toByteArray()
        } catch (_: Throwable) {
        }
        @Suppress("DEPRECATION")
        val code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
        ApkInfo(info.packageName ?: "", info.versionName ?: "1.0", code, tmp.length(), icon)
    } catch (e: Exception) {
        null
    }
}

@Composable
fun AdminEdit(appId: String?, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val existing = appId?.let { id -> Admin.apps.firstOrNull { it.id == id } }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var pkg by remember { mutableStateOf(existing?.pkg ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: "أدوات") }
    var developer by remember { mutableStateOf(existing?.developer ?: "MAS STUDIO") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var changelog by remember { mutableStateOf(existing?.changelog ?: "") }
    var versionName by remember { mutableStateOf(existing?.versionName ?: "1.0") }
    var versionCode by remember { mutableStateOf((existing?.versionCode ?: 1).toString()) }
    var apkUrl by remember { mutableStateOf(existing?.apkUrl ?: "") }
    var apkSize by remember { mutableStateOf(existing?.apkSize ?: 0L) }
    var iconUrl by remember { mutableStateOf(existing?.iconUrl ?: "") }
    var minAndroid by remember { mutableStateOf(existing?.minAndroid ?: "أندرويد ٧ أو أحدث") }
    var published by remember { mutableStateOf(existing?.published ?: true) }
    var featured by remember { mutableStateOf(existing?.featured ?: false) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun uploadAll(uri: Uri, isApk: Boolean) {
        busy = true
        note = if (isApk) "جاري رفع الـ APK…" else "جاري رفع الأيقونة…"
        scope.launch {
            try {
                val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                if (isApk) {
                    val info = readApk(ctx, uri)
                    val path = "store/apk/" + UUID.randomUUID().toString().replace("-", "") + ".apk"
                    val url = Repo.uploadBytes(path, bytes, "application/vnd.android.package-archive")
                    apkUrl = url
                    apkSize = bytes.size.toLong()
                    if (info != null) {
                        if (pkg.isBlank()) pkg = info.pkg
                        if (info.versionName.isNotBlank()) versionName = info.versionName
                        if (info.versionCode > 0) versionCode = info.versionCode.toString()
                        if (iconUrl.isBlank() && info.icon != null) {
                            val ip = "store/icon/" + UUID.randomUUID().toString().replace("-", "") + ".png"
                            iconUrl = Repo.uploadBytes(ip, info.icon, "image/png")
                        }
                    }
                    note = "تم رفع الـ APK"
                } else {
                    val path = "store/icon/" + UUID.randomUUID().toString().replace("-", "") + ".png"
                    iconUrl = Repo.uploadBytes(path, bytes, "image/png")
                    note = "تم رفع الأيقونة"
                }
            } catch (e: Exception) {
                note = "فشل الرفع: " + (e.message ?: "")
            }
            busy = false
        }
    }

    val apkPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) uploadAll(uri, true)
    }
    val imgPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) uploadAll(uri, false)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = s(16f)).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(s(4f)))
        BackRow(if (existing == null) "تطبيق جديد" else "تعديل التطبيق", "MAS ADMIN", onDone)
        Spacer(Modifier.height(s(10f)))

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (iconUrl.isNotBlank()) {
                coil.compose.AsyncImage(
                    model = iconUrl, contentDescription = null,
                    modifier = Modifier.size(s(64f)).clip(RoundedCornerShape(s(18f))).border(s(1f), Bz.line, RoundedCornerShape(s(18f)))
                )
            } else {
                Mark(if (name.isBlank()) "؟" else name.substring(0, 1), 64f, 18f, 24f)
            }
            Spacer(Modifier.width(s(12f)))
            Column {
                Bronze(Modifier.height(s(38f)).clickable { if (!busy) imgPicker.launch("image/*") }, radius = 10f) {
                    Box(Modifier.padding(horizontal = s(14f)), contentAlignment = Alignment.Center) {
                        BzText("اختر أيقونة", 11f, FontWeight.Black, Bz.ink)
                    }
                }
                Spacer(Modifier.height(s(8f)))
                Bronze(Modifier.height(s(38f)).clickable { if (!busy) apkPicker.launch("*/*") }, radius = 10f) {
                    Box(Modifier.padding(horizontal = s(14f)), contentAlignment = Alignment.Center) {
                        BzText(if (busy) "جاري الرفع…" else "ارفع APK", 11f, FontWeight.Black, Bz.ink)
                    }
                }
            }
        }
        if (note != null) {
            Spacer(Modifier.height(s(8f)))
            BzText(note!!, 9.5f, FontWeight.Bold, Bz.gold)
        }

        Spacer(Modifier.height(s(14f)))
        Field("اسم التطبيق", name, { name = it })
        Spacer(Modifier.height(s(8f)))
        Field("اسم الحزمة (package)", pkg, { pkg = it })
        Spacer(Modifier.height(s(8f)))
        Row(horizontalArrangement = Arrangement.spacedBy(s(8f))) {
            Box(Modifier.weight(1f)) { Field("الإصدار", versionName, { versionName = it }) }
            Box(Modifier.weight(1f)) { Field("رقم الإصدار", versionCode, { versionCode = it.filter { c -> c.isDigit() } }) }
        }
        Spacer(Modifier.height(s(8f)))
        Row(horizontalArrangement = Arrangement.spacedBy(s(8f))) {
            Box(Modifier.weight(1f)) { Field("التصنيف", category, { category = it }) }
            Box(Modifier.weight(1f)) { Field("المطور", developer, { developer = it }) }
        }
        Spacer(Modifier.height(s(8f)))
        Field("الوصف", description, { description = it }, single = false, height = 84f)
        Spacer(Modifier.height(s(8f)))
        Field("جديد في هذا الإصدار", changelog, { changelog = it }, single = false, height = 70f)
        Spacer(Modifier.height(s(8f)))
        Field("المتطلبات", minAndroid, { minAndroid = it })
        Spacer(Modifier.height(s(8f)))
        Field("رابط الـ APK (اختياري لو رفعت ملف)", apkUrl, { apkUrl = it })

        Spacer(Modifier.height(s(12f)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BzText("منشور", 12f, FontWeight.Bold, Bz.text)
            Spacer(Modifier.weight(1f))
            Switch(on = published, onChange = { published = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BzText("منحوتة الشهر (مميز)", 12f, FontWeight.Bold, Bz.text)
            Spacer(Modifier.weight(1f))
            Switch(on = featured, onChange = { featured = it })
        }

        Spacer(Modifier.height(s(16f)))
        Bronze(
            Modifier.fillMaxWidth().height(s(52f)).clickable {
                if (!busy && name.isNotBlank() && pkg.isNotBlank()) {
                    busy = true
                    note = "جاري الحفظ…"
                    scope.launch {
                        try {
                            val j = JSONObject()
                            if (existing != null) j.put("id", existing.id)
                            j.put("name", name)
                            j.put("package_name", pkg)
                            j.put("category", category)
                            j.put("developer", developer)
                            j.put("description", description)
                            j.put("changelog", changelog)
                            j.put("version_name", versionName)
                            j.put("version_code", versionCode.toIntOrNull() ?: 1)
                            j.put("apk_url", apkUrl)
                            j.put("apk_size", apkSize)
                            j.put("icon_url", iconUrl)
                            j.put("min_android", minAndroid)
                            j.put("published", published)
                            j.put("featured", featured)
                            Repo.adminSave(Admin.token ?: "", j)
                            onDone()
                        } catch (e: Exception) {
                            note = "فشل الحفظ: " + (e.message ?: "")
                        }
                        busy = false
                    }
                }
            },
            radius = 14f
        ) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                BzText(if (busy) "لحظة…" else "احفظ التطبيق", 13f, FontWeight.Black, Bz.ink)
            }
        }
        if (existing != null) {
            Spacer(Modifier.height(s(10f)))
            Box(
                Modifier.fillMaxWidth().height(s(46f)).clickable {
                    scope.launch {
                        runCatching { Repo.adminDelete(Admin.token ?: "", existing.id) }
                        onDone()
                    }
                },
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BzIcon("trash", 14f, Color(0xFFE9A07A))
                    Spacer(Modifier.width(s(8f)))
                    BzText("حذف التطبيق", 11.5f, FontWeight.Black, Color(0xFFE9A07A))
                }
            }
        }
        Spacer(Modifier.height(s(30f)))
    }
}

@Composable
fun Switch(on: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier
            .size(s(46f), s(26f))
            .clip(RoundedCornerShape(s(20f)))
            .background(if (on) bronzeBrush(100f, 40f) else Brush.linearGradient(listOf(Color(0x33FFE8C8), Color(0x22FFE8C8))))
            .clickable { onChange(!on) }
    ) {
        Box(
            Modifier
                .align(if (on) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = s(3f))
                .size(s(20f))
                .clip(RoundedCornerShape(s(20f)))
                .background(if (on) Bz.ink else Color(0x99F2E7D6))
        )
    }
}

@Composable
fun AdminDownloads() {
    Column(Modifier.fillMaxSize().padding(horizontal = s(16f)).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(s(10f)))
        Row(Modifier.fillMaxWidth().height(s(48f)), verticalAlignment = Alignment.CenterVertically) {
            BzText("التنزيلات", 20f, FontWeight.Black, Bz.text)
        }
        val total = Admin.stats?.optInt("downloads_total", 0) ?: 0
        Row(horizontalArrangement = Arrangement.spacedBy(s(9f))) {
            StatBlock(ar(total), "إجمالي التنزيل", "", Modifier.weight(1f))
            StatBlock(ar(Admin.stats?.optInt("today", 0) ?: 0), "اليوم", "", Modifier.weight(1f))
        }
        SectionTitle("حسب التطبيق", ar(Admin.apps.size))
        Admin.apps.sortedByDescending { it.downloads }.forEach { a ->
            Row(Modifier.fillMaxWidth().height(s(58f)), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(a, 32f, 10f, 11f)
                Spacer(Modifier.width(s(10f)))
                BzText(a.name, 12f, FontWeight.Bold, Bz.text, modifier = Modifier.weight(1f))
                BzText(ar(a.downloads), 12f, FontWeight.Black, Bz.gold)
            }
        }
        Spacer(Modifier.height(s(24f)))
    }
}

@Composable
fun AdminDevs() {
    Column(Modifier.fillMaxSize().padding(horizontal = s(16f)).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(s(10f)))
        Row(Modifier.fillMaxWidth().height(s(48f)), verticalAlignment = Alignment.CenterVertically) {
            BzText("طلبات المطورين", 20f, FontWeight.Black, Bz.text)
            Spacer(Modifier.weight(1f))
            Pill("قريبًا")
        }
        BzText(
            "كل اللي يسجّل اهتمامه في قسم المطورين هيوصلك هنا.",
            10.5f, FontWeight.Normal, Color(0xFFCBB89E), lineHeight = 17f, maxLines = 3
        )
        Spacer(Modifier.height(s(14f)))
        if (Admin.devs.isEmpty()) {
            BzText("لا توجد طلبات بعد", 11.5f, FontWeight.Bold, Color(0xFFB9A489))
        }
        Admin.devs.forEach { d ->
            Glass(Modifier.fillMaxWidth().padding(bottom = s(8f)), radius = 16f) {
                Column(Modifier.padding(s(13f))) {
                    BzText(d.first, 12f, FontWeight.Black, Bz.text)
                    Spacer(Modifier.height(s(4f)))
                    BzText(d.second, 9.5f, FontWeight.Normal, Bz.gold)
                    Spacer(Modifier.height(s(4f)))
                    BzText(d.third, 9.5f, FontWeight.Normal, Color(0xFFD9C8AF), maxLines = 3, lineHeight = 15f)
                }
            }
        }
        Spacer(Modifier.height(s(24f)))
    }
}

@Composable
fun AdminAccount(onLogout: () -> Unit) {
    val actx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize().padding(horizontal = s(16f)).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(s(10f)))
        Row(Modifier.fillMaxWidth().height(s(48f)), verticalAlignment = Alignment.CenterVertically) {
            BzText("حسابي", 20f, FontWeight.Black, Bz.text)
        }
        Glass(Modifier.fillMaxWidth(), radius = 20f) {
            Row(Modifier.padding(s(16f)), verticalAlignment = Alignment.CenterVertically) {
                DiamondMark(46f, 14f)
                Spacer(Modifier.width(s(12f)))
                Column {
                    BzText("MAS ADMIN", 14f, FontWeight.Black, Bz.text)
                    Spacer(Modifier.height(s(3f)))
                    BzText("الإصدار " + Cfg.VERSION + " · برونز", 9.5f, FontWeight.Normal, Color(0xFFCBB89E))
                }
            }
        }
        Spacer(Modifier.height(s(14f)))
        var changeOpen by remember { mutableStateOf(false) }
        var oldKey by remember { mutableStateOf("") }
        var freshKey by remember { mutableStateOf("") }
        var changeMsg by remember { mutableStateOf<String?>(null) }
        val cscope = rememberCoroutineScope()
        AccountRow("تحديث البيانات", "الآن", { Admin.load(actx) })
        AccountRow("تغيير مفتاح الدخول", if (changeOpen) "إخفاء" else "تغيير", { changeOpen = !changeOpen; changeMsg = null })
        if (changeOpen) {
            Spacer(Modifier.height(s(8f)))
            Field("المفتاح الحالي", oldKey, { oldKey = it }, secret = true)
            Spacer(Modifier.height(s(8f)))
            Field("المفتاح الجديد", freshKey, { freshKey = it }, secret = true)
            Spacer(Modifier.height(s(10f)))
            Bronze(
                Modifier.fillMaxWidth().height(s(46f)).clickable {
                    if (oldKey.length >= 6 && freshKey.length >= 6) {
                        cscope.launch {
                            val t = runCatching { Repo.adminChangeKey(oldKey, freshKey) }.getOrNull()
                            if (t != null) {
                                Admin.token = t
                                actx.getSharedPreferences("mas_admin", android.content.Context.MODE_PRIVATE)
                                    .edit().putString("admin_token", t).apply()
                                changeMsg = "المفتاح اتغيّر"
                                oldKey = ""; freshKey = ""
                            } else {
                                changeMsg = "المفتاح الحالي مش صح"
                            }
                        }
                    }
                },
                radius = 12f
            ) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    BzText("حفظ المفتاح الجديد", 11.5f, FontWeight.Black, Bz.ink)
                }
            }
            if (changeMsg != null) {
                Spacer(Modifier.height(s(8f)))
                BzText(changeMsg!!, 10f, FontWeight.Bold, Color(0xFFE9A07A), align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
        AccountRow("تسجيل الخروج", "", onLogout)
        Spacer(Modifier.height(s(24f)))
    }
}
