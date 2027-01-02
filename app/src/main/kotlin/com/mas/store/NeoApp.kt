package com.mas.store

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun NeoRoot(route: MutableState<Route>) {
    val ctx = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    var detail by remember { mutableStateOf<String?>(null) }
    var auth by remember { mutableStateOf<String?>(null) }
    var seeAll by remember { mutableStateOf<Int?>(null) }

    Neo.syncSystem(ctx)
    Store.checkSelfUpdate()
    // the opening loader may last ten seconds; after that the store says it has no connection
    var loadAttempt by remember { mutableStateOf(0) }
    LaunchedEffect(loadAttempt) {
        delay(10_000)
        if (Store.loading && Store.apps.isEmpty()) {
            Store.loading = false
            Store.error = "timeout"
            android.util.Log.i("MasStore", "catalog did not arrive within ten seconds")
        }
    }
    // routes are how notifications and the screenshot run ask for a screen
    LaunchedEffect(route.value) {
        val r = route.value
        // any deep link except the auth screens leaves the auth screen behind
        if (r.open != "signup" && r.open != "signin" && r.open != null) auth = null
        when (r.open) {
            "detail", "viewer" -> if (!r.app.isNullOrBlank()) detail = r.app
            "downloads" -> { tab = 2; detail = null }
            "account" -> { tab = 3; detail = null }
            "games" -> { tab = 1; detail = null }
            "home" -> { tab = 0; detail = null }
            "signup" -> auth = "signup"
            "signin" -> auth = "signin"
        }
    }
    LaunchedEffect(Unit) {
        if (Acc.profile == null && !Store.prefs(ctx).getBoolean("asked_account", false)) {
            auth = "signup"
        }
    }
    // the store's own update: offered on launch, required after ten days
    var updOpen by remember { mutableStateOf(true) }
    var updForced by remember { mutableStateOf(false) }
    var updDaysLeft by remember { mutableStateOf(10L) }
    LaunchedEffect(Store.selfRelease, route.value) {
        // the harness can show the prompt on demand: --es upd demo --es upfdays N
        if (route.value.upd) {
            Store.demoUpdate = true
            val base = Store.selfRelease
            Store.selfRelease = Release("1.0.2", Cfg.VERSION_CODE + 1, base?.apkUrl ?: "", base?.notes ?: "")
            updDaysLeft = if (route.value.updDays >= 0) route.value.updDays.toLong() else 8L
            updForced = updDaysLeft <= 0L
            updOpen = true
            android.util.Log.i("MasStore", "update prompt (demo hook) forced=" + updForced)
            return@LaunchedEffect
        }
        val r = Store.selfRelease ?: return@LaunchedEffect
        if (r.versionCode <= BuildConfig.VERSION_CODE) return@LaunchedEffect
        val p = Store.prefs(ctx)
        val key = "upd_seen_" + r.versionCode
        var seen = p.getLong(key, 0L)
        if (seen == 0L) {
            seen = System.currentTimeMillis()
            p.edit().putLong(key, seen).apply()
        }
        val day = 24L * 60 * 60 * 1000
        val passed = (System.currentTimeMillis() - seen) / day
        updDaysLeft = (10L - passed).coerceAtLeast(0L)
        updForced = updDaysLeft <= 0L
        updOpen = true
        android.util.Log.i("MasStore", "update offered code=" + r.versionCode + " forced=" + updForced)
    }
    val rtl = Neo.rtl
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize().background(Neo.bg)) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
                Box(Modifier.weight(1f)) {
                    val d = detail
                    val a = auth
                    when {
                        // nothing to show yet: the gem and a skeleton, then an honest offline state
                        Store.apps.isEmpty() && Store.loading -> { NeoLoading() }
                        Store.apps.isEmpty() && Store.error != null -> {
                            NeoOffline(onRetry = {
                                Store.error = null
                                Store.loading = true
                                loadAttempt++
                                Store.refresh()
                            })
                        }
                        a != null -> AuthScreen(a,
                            onDone = {
                                Store.prefs(ctx).edit().putBoolean("asked_account", true).apply()
                                auth = null; tab = 3
                            },
                            onSwitch = { auth = if (a == "signup") "signin" else "signup" },
                            onSkip = {
                                Store.prefs(ctx).edit().putBoolean("asked_account", true).apply()
                                auth = null
                            })
                        d != null -> DetailScreen(d, onBack = { detail = null })
                        seeAll != null -> AllAppsScreen(seeAll!!, onOpen = { detail = it }, onBack = { seeAll = null })
                        tab == 0 -> HomeScreen(onOpen = { detail = it }, onBell = { tab = 3 }, onSeeAll = { seeAll = it }, bottomBar = { NeoBar(tab) { tab = it } })
                        tab == 1 -> HomeScreen(onOpen = { detail = it }, onBell = { tab = 3 }, onSeeAll = { seeAll = it }, gamesOnly = true, bottomBar = { NeoBar(tab) { tab = it } })
                        tab == 2 -> DownloadsScreen(onOpen = { detail = it }, bottomBar = { NeoBar(tab) { tab = it } })
                        else -> AccountScreen(onAuth = { auth = it }, bottomBar = { NeoBar(tab) { tab = it } })
                    }
                }
            }
            val rel = Store.selfRelease
            if (rel != null && updOpen && rel.versionCode > BuildConfig.VERSION_CODE) {
                UpdatePrompt(
                    rel = rel,
                    forced = updForced,
                    daysLeft = updDaysLeft,
                    onNow = {
                        Downloads.start(ctx, Store.selfApp(rel))
                        updOpen = false
                    },
                    onLater = { if (!updForced) updOpen = false }
                )
            }
        }
    }
    BackHandler(enabled = detail != null || auth != null || seeAll != null) {
        when {
            auth != null -> auth = null
            detail != null -> detail = null
            seeAll != null -> seeAll = null
        }
    }
}

/** The store's own update, on the design's surface: offered, then required after ten days. */
@Composable
fun UpdatePrompt(rel: Release, forced: Boolean, daysLeft: Long, onNow: () -> Unit, onLater: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0xB3000000)).clickable(enabled = false) {},
        contentAlignment = Alignment.Center
    ) {
        NeoPanel(Modifier.fillMaxWidth().padding(horizontal = 26.dp), radius = 26f) {
            Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.End) {
                NText(t("upd_title"), 19f, Neo.text, FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                NText(
                    t("upd_have") + " " + ar(Cfg.VERSION) + "  ·  " + t("release") + " " + ar(rel.versionName),
                    11.5f, Neo.dim
                )
                if (rel.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    NText(rel.notes.take(120), 11.5f, Neo.text, align = TextAlign.End, maxLines = 3)
                }
                Spacer(Modifier.height(10.dp))
                NText(
                    if (forced) t("upd_forced") else t("upd_days") + " " + ar(daysLeft.toString()) + " " + t("day_word"),
                    11f, if (forced) Color(0xFFE06A6A) else Neo.faint, FontWeight.Bold
                )
                Spacer(Modifier.height(16.dp))
                NeoPrimary(Modifier.fillMaxWidth().height(50.dp), radius = 16f, onClick = onNow, label = t("upd_now"), size = 14f)
                if (!forced) {
                    Spacer(Modifier.height(10.dp))
                    NeoQuiet(Modifier.fillMaxWidth().height(46.dp), radius = 14f, onClick = onLater, label = t("upd_later"), size = 13f, tint = Neo.dim)
                }
            }
        }
    }
}

@Composable
fun NeoBar(selected: Int, onSelect: (Int) -> Unit) {
    val items = listOf(
        "home" to t("tab_store"),
        "games" to t("tab_games"),
        "dl" to t("tab_downloads"),
        "user" to t("tab_account")
    )
    // a floating pill with a clear gap on both sides, as in the mockup
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 7.dp)) {
        NeoPanel(Modifier.fillMaxWidth().height(62.dp), radius = 21f, level = 0.8f) {
            Row(Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                items.forEachIndexed { i, (icon, label) ->
                    val on = i == selected
                    Box(Modifier.weight(1f).fillMaxHeight().clickable { onSelect(i) }, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                                if (on) NeoPanel(Modifier.size(34.dp), radius = 12f, level = 0.45f) {}
                                BzIcon(icon, 17f, if (on) Neo.accent else Neo.dim)
                            }
                            Spacer(Modifier.height(2.dp))
                            NText(label, 9f, if (on) Neo.text else Neo.dim, if (on) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- fields

@Composable
fun NeoField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    secret: Boolean = false,
    numeric: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text
) {
    var shown by remember { mutableStateOf(!secret) }
    Column(Modifier.fillMaxWidth()) {
        NText(label, 11f, Neo.dim, FontWeight.Bold)
        Spacer(Modifier.height(7.dp))
        NeoInset(Modifier.fillMaxWidth().height(54.dp), radius = 18f) {
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    BasicTextField(
                        value = value,
                        onValueChange = { v -> onChange(if (numeric) v.filter { it.isDigit() } else v) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else keyboard),
                        textStyle = neoStyle(14f),
                        cursorBrush = SolidColor(Neo.accent),
                        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (secret) {
                    Box(Modifier.size(30.dp).clickable { shown = !shown }, contentAlignment = Alignment.Center) {
                        BzIcon(if (shown) "eye" else "eyeoff", 17f, Neo.dim)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- auth

@Composable
fun AuthScreen(mode: String, onDone: () -> Unit, onSwitch: () -> Unit, onSkip: () -> Unit) {
    val ctx = LocalContext.current
    var first by remember { mutableStateOf("") }
    var last by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var pass2 by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    val signup = mode == "signup"

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 18.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GemTile(46f)
            Spacer(Modifier.weight(1f))
            if (signup) Box(Modifier.clickable { onSkip() }) { NText(t("skip"), 12f, Neo.dim) }
        }
        Spacer(Modifier.height(22.dp))
        NText(t("signup_title"), 25f, Neo.text, FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        NText(t("signup_sub"), 11.5f, Neo.dim)
        Spacer(Modifier.height(22.dp))

        if (signup) {
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(1f)) { NeoField(t("first"), first, { first = it }) }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f)) { NeoField(t("last"), last, { last = it }) }
            }
            Spacer(Modifier.height(14.dp))
            NeoField(t("age"), age, { age = it }, numeric = true)
            Spacer(Modifier.height(14.dp))
        }
        NeoField(t("email"), email, { email = it }, keyboard = KeyboardType.Email)
        Spacer(Modifier.height(14.dp))
        NeoField(t("password"), pass, { pass = it }, secret = true, keyboard = KeyboardType.Password)
        Spacer(Modifier.height(8.dp))
        NText(t("pass_rule"), 10.5f, if (pass.isNotEmpty() && !Acc.passwordOk(pass)) Color(0xFFE06A6A) else Neo.faint)
        if (signup) {
            Spacer(Modifier.height(14.dp))
            NeoField(t("confirm"), pass2, { pass2 = it }, secret = true, keyboard = KeyboardType.Password)
        }
        Spacer(Modifier.height(20.dp))
        if (msg != null) {
            NText(msg!!, 11.5f, Color(0xFFE06A6A), align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
        }
        NeoPrimary(
            Modifier.fillMaxWidth().height(54.dp),
            radius = 18f,
            enabled = !Acc.busy,
            onClick = {
                msg = null
                if (signup) {
                    if (first.isBlank() || last.isBlank()) { msg = t("need_name"); return@NeoPrimary }
                    val a = age.toIntOrNull()
                    if (a == null || a < 5 || a > 100) { msg = t("need_age"); return@NeoPrimary }
                    if (!Acc.emailOk(email)) { msg = t("need_email"); return@NeoPrimary }
                    if (!Acc.passwordOk(pass)) { msg = t("pass_weak"); return@NeoPrimary }
                    if (pass != pass2) { msg = t("pass_mismatch"); return@NeoPrimary }
                    Thread {
                        val ok = Acc.signUp(ctx, first, last, a, email, pass)
                        post { if (ok) onDone() else msg = Acc.error }
                    }.start()
                } else {
                    if (!Acc.emailOk(email)) { msg = t("need_email"); return@NeoPrimary }
                    if (pass.length < 6) { msg = t("pass_weak"); return@NeoPrimary }
                    Thread {
                        val ok = Acc.signIn(ctx, email, pass)
                        post { if (ok) onDone() else msg = Acc.error }
                    }.start()
                }
            },
            label = if (Acc.busy) t("busy") else if (signup) t("create") else t("sign_in"),
            size = 14f
        )
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().clickable { msg = null; onSwitch() }, contentAlignment = Alignment.Center) {
            NText(if (signup) t("have_account") else t("no_account"), 12f, Neo.accent, FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Runs a UI update on the main thread from a worker thread. */
private fun post(block: () -> Unit) {
    android.os.Handler(android.os.Looper.getMainLooper()).post(block)
}

// ---------------------------------------------------------------- account

@Composable
fun AccountScreen(onAuth: (String) -> Unit, bottomBar: @Composable () -> Unit) {
    val ctx = LocalContext.current
    var profile by remember { mutableStateOf(Acc.profile) }
    LaunchedEffect(Acc.profile) { profile = Acc.profile }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Spacer(Modifier.height(14.dp))
            NText(t("tab_account"), 24f, Neo.text, FontWeight.Bold)
            Spacer(Modifier.height(18.dp))

            val p = profile
            if (p == null) {
                NeoPanel(Modifier.fillMaxWidth(), radius = 22f) {
                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        NText(t("account_needed"), 14f, Neo.text, FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        NText(t("signup_sub"), 11f, Neo.dim, align = TextAlign.Center)
                        Spacer(Modifier.height(16.dp))
                        NeoPrimary(Modifier.fillMaxWidth().height(50.dp), radius = 16f, onClick = { onAuth("signin") }, label = t("sign_in"), size = 14f)
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.clickable { onAuth("signup") }) { NText(t("no_account"), 11.5f, Neo.accent) }
                    }
                }
            } else {
                NeoPanel(Modifier.fillMaxWidth(), radius = 24f) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(54.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Neo.accentDeep, Neo.accent))), contentAlignment = Alignment.Center) {
                                NText(p.fullName.take(1), 22f, Neo.onAccent, FontWeight.Bold)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                NText(p.fullName, 18f, Neo.text, FontWeight.Bold)
                                Spacer(Modifier.height(3.dp))
                                NText(p.email, 11.5f, Neo.dim)
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        NeoInset(Modifier.fillMaxWidth().height(52.dp), radius = 16f) {
                            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                NText(t("id_label"), 11f, Neo.dim, FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                NText(p.publicId, 17f, Neo.accent, FontWeight.Bold, spacing = 2.5f)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))
            NText(t("appearance"), 13f, Neo.dim, FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            NeoPanel(Modifier.fillMaxWidth(), radius = 22f) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BzIcon("eye", 17f, Neo.dim)
                        Spacer(Modifier.width(10.dp))
                        NText(t("theme"), 13f, Neo.text, FontWeight.Bold)
                    }
                    Spacer(Modifier.height(12.dp))
                    val opts = listOf(t("dark"), t("light"), t("phone"))
                    Row(Modifier.fillMaxWidth()) {
                        opts.forEachIndexed { i, label ->
                            val on = when (i) {
                                0 -> !Neo.dark && !Neo.followSystem
                                1 -> !Neo.dark && !Neo.followSystem
                                else -> Neo.followSystem
                            }
                            val active = if (i == 0) (!Neo.followSystem && Neo.dark) else if (i == 1) (!Neo.followSystem && !Neo.dark) else Neo.followSystem
                            Box(Modifier.weight(1f)) {
                                if (active) NeoPrimary(Modifier.fillMaxWidth().height(42.dp), radius = 14f, onClick = {}, label = label, size = 12f)
                                else NeoQuiet(Modifier.fillMaxWidth().height(42.dp), radius = 14f, onClick = {
                                    when (i) {
                                        0 -> Neo.setDark(ctx, true, false)
                                        1 -> Neo.setDark(ctx, false, false)
                                        else -> Neo.setDark(ctx, Neo.systemDark(ctx), true)
                                    }
                                }, label = label, size = 12f, tint = Neo.dim)
                            }
                            if (i < 2) Spacer(Modifier.width(10.dp))
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BzIcon("chev", 17f, Neo.dim)
                        Spacer(Modifier.width(10.dp))
                        NText(t("language"), 13f, Neo.text, FontWeight.Bold)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth()) {
                        listOf("ar" to t("arabic"), "en" to t("english")).forEachIndexed { i, (code, label) ->
                            Box(Modifier.weight(1f)) {
                                if (Neo.lang == code) NeoPrimary(Modifier.fillMaxWidth().height(42.dp), radius = 14f, onClick = {}, label = label, size = 12f)
                                else NeoQuiet(Modifier.fillMaxWidth().height(42.dp), radius = 14f, onClick = { Neo.setLang(ctx, code) }, label = label, size = 12f, tint = Neo.dim)
                            }
                            if (i == 0) Spacer(Modifier.width(10.dp))
                        }
                    }
                }
            }
            if (profile != null) {
                Spacer(Modifier.height(18.dp))
                NeoQuiet(Modifier.fillMaxWidth().height(50.dp), radius = 16f, onClick = {
                    Acc.signOut(ctx); profile = null
                }, label = t("sign_out"), size = 13f, tint = Color(0xFFE06A6A))
            }
            Spacer(Modifier.height(20.dp))
        }
        bottomBar()
    }
}

// ---------------------------------------------------------------- downloads

@Composable
fun DownloadsScreen(onOpen: (String) -> Unit, bottomBar: @Composable () -> Unit) {
    val dctx = LocalContext.current
    val active = Downloads.map.entries.toList()
    val installed = Store.apps.filter { Store.installed.containsKey(it.pkg) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Spacer(Modifier.height(14.dp))
            NText(t("downloads_title"), 24f, Neo.text, FontWeight.Bold)
            Spacer(Modifier.height(18.dp))
            if (active.isEmpty() && installed.isEmpty()) {
                NText(t("no_downloads"), 12f, Neo.dim)
            }
            active.forEach { e ->
                val a = Store.byId(e.key)
                if (a != null) {
                    NeoPanel(Modifier.fillMaxWidth(), radius = 20f, level = 0.7f) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIconTile(a, 44f, 14f)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                NText(a.name, 14f, Neo.text, FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                NText(ar((e.value.progress * 100).toInt()) + "٪", 11f, Neo.dim)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            if (installed.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                NText(t("installed_apps") + " · " + ar(installed.size), 13f, Neo.dim, FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                installed.forEach { a ->
                    NeoPanel(Modifier.fillMaxWidth(), radius = 20f, level = 0.7f) {
                        Row(Modifier.fillMaxWidth().clickable { onOpen(a.id) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIconTile(a, 44f, 14f)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                NText(a.name, 14f, Neo.text, FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                NText(t("installed") + " · " + a.versionName, 10.5f, Neo.dim)
                            }
                            NeoQuiet(Modifier.width(64.dp).height(34.dp), radius = 12f, onClick = {
                                openApp(dctx, a.pkg)
                            }, label = t("open"), size = 11.5f)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        bottomBar()
    }
}

// ---------------------------------------------------------------- all apps

@Composable
fun AllAppsScreen(cat: Int, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val apps = Store.apps.filter { a ->
        when (cat) {
            1 -> a.category.contains("لع")
            2 -> !a.category.contains("لع") && !a.category.contains("إسلام") && !a.category.contains("دين")
            3 -> a.category.contains("إسلام") || a.category.contains("دين")
            else -> true
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clickable { onBack() }, contentAlignment = Alignment.Center) { BzIcon("back", 18f, Neo.text) }
            Spacer(Modifier.width(8.dp))
            NText(t("all_apps"), 20f, Neo.text, FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))
        apps.forEach { a ->
            NeoPanel(Modifier.fillMaxWidth(), radius = 22f, level = 0.7f) {
                Row(Modifier.fillMaxWidth().clickable { onOpen(a.id) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    InstallButton(a)
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        NText(a.name, 15f, Neo.text, FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        NText(sizeLabel(a.apkSize) + " · " + countLabel(a.downloads) + " " + t("downloads_word"), 10f, Neo.dim)
                    }
                    Spacer(Modifier.width(12.dp))
                    AppIconTile(a, 50f, 15f)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(20.dp))
    }
}

// ---------------------------------------------------------------- detail

@Composable
fun DetailScreen(appId: String, onBack: () -> Unit) {
    val app = Store.byId(appId)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clickable { onBack() }, contentAlignment = Alignment.Center) { BzIcon("back", 18f, Neo.text) }
            Spacer(Modifier.weight(1f))
            NText(app?.category ?: "", 11f, Neo.dim)
        }
        if (app == null) {
            Spacer(Modifier.height(30.dp))
            NText(t("no_results"), 14f, Neo.dim)
            return@Column
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                NText(app.name, 24f, Neo.text, FontWeight.Bold)
                Spacer(Modifier.height(5.dp))
                // the size is its own prominent line, English with Latin digits
                NText(sizeLabel(app.apkSize), 16f, Neo.text, FontWeight.Bold)
                Spacer(Modifier.height(7.dp))
                NText(app.developer, 11.5f, Neo.dim)
                Spacer(Modifier.height(8.dp))
                NText(countLabel(app.downloads) + " " + t("downloads_word") + " · " + ratingLabel(app.rating) + " ★", 10.5f, Neo.dim)
            }
            Spacer(Modifier.width(14.dp))
            AppIconTile(app, 84f, 24f)
        }
        Spacer(Modifier.height(18.dp))
        // the app page is where the button widens: percentage while downloading,
        // then «اضغط للتثبيت»
        InstallButton(app, wide = true)
        Spacer(Modifier.height(20.dp))
        NText(t("about"), 13f, Neo.dim, FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        NeoPanel(Modifier.fillMaxWidth(), radius = 20f, level = 0.6f) {
            NText(app.description, 12.5f, Neo.text, modifier = Modifier.padding(16.dp), align = TextAlign.End)
        }
        if (app.screenshots.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            NText(t("screens"), 13f, Neo.dim, FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            androidx.compose.foundation.lazy.LazyRow(Modifier.height(150.dp)) {
                items(app.screenshots.size) { i ->
                    NeoPanel(Modifier.padding(end = 10.dp).width(250.dp).height(140.dp), radius = 18f, level = 0.6f) {
                        coil.compose.AsyncImage(
                            model = app.screenshots[i], contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp))
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth()) {
            InfoCell(t("version"), app.versionName, Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            InfoCell(t("requirement"), app.minAndroid, Modifier.weight(1f))
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun InfoCell(k: String, v: String, modifier: Modifier) {
    NeoPanel(modifier.height(72.dp), radius = 18f, level = 0.6f) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.Center) {
            NText(k, 10f, Neo.dim, FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            NText(v, 12.5f, Neo.text, FontWeight.Bold)
        }
    }
}

fun openApp(ctx: android.content.Context, pkg: String) {
    val i = ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return
    i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(i) }
}

/** One labelled row in the admin account list. */
@Composable
fun AccountRow(label: String, value: String, onClick: () -> Unit) {
    NeoPanel(Modifier.fillMaxWidth().padding(bottom = 10.dp), radius = 18f, level = 0.6f) {
        Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            NText(label, 12.5f, Neo.text, FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            NText(value, 11.5f, Neo.dim)
        }
    }
}
