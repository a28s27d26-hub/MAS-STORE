package com.mas.store

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage

// ---------------------------------------------------------------- helpers

fun sizeLabel(bytes: Long): String {
    if (bytes <= 0) return "—"
    val mb = bytes / 1048576.0
    // sizes read in English with Latin digits, like the version number does;
    // the leading mark keeps "20.2 MB" from flipping inside an Arabic line
    return "\u200E" + if (mb >= 1000) {
        String.format(java.util.Locale.US, "%.1f GB", mb / 1024.0)
    } else {
        String.format(java.util.Locale.US, "%.1f MB", mb)
    }
}

fun countLabel(n: Int): String {
    if (n < 1000) return ar(n)
    val k = n / 1000.0
    return ar(String.format(java.util.Locale.US, "%.1f", k)) + " ألف"
}

fun ratingLabel(r: Double): String = ar(String.format(java.util.Locale.US, "%.1f", if (r <= 0.0) 4.8 else r))

/** Where the app stands right now, from the device and the live download map. */
enum class State { INSTALL, UPDATE, OPEN, DOWNLOADING, WAITING, READY, NEED_PERMISSION, ERROR }

fun appState(app: App): State {
    val d = Downloads.map[app.id]?.state
    val inst = Store.installedCode(app.pkg)
    return when {
        d == "need_permission" -> State.NEED_PERMISSION
        d == "error" -> State.ERROR
        d == "downloading" || d == "installing" -> State.DOWNLOADING
        d == "waiting" -> State.WAITING
        d == "ready" -> State.READY
        inst != null && inst < app.versionCode -> State.UPDATE
        inst != null -> State.OPEN
        else -> State.INSTALL
    }
}

// ---------------------------------------------------------------- home

@Composable
fun HomeScreen(
    onOpen: (String) -> Unit,
    onBell: () -> Unit,
    onSeeAll: (Int) -> Unit,
    gamesOnly: Boolean = false,
    bottomBar: @Composable () -> Unit
) {
    var cat by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    val apps = Store.apps
    val filtered = apps.filter { a ->
        val c = if (gamesOnly) 1 else cat
        val catOk = when (c) {
            1 -> a.category.contains("لع") || a.category.contains("game", true)
            2 -> !a.category.contains("لع") && !a.category.contains("إسلام") && !a.category.contains("دين")
            3 -> a.category.contains("إسلام") || a.category.contains("دين")
            else -> true
        }
        catOk && (query.isBlank() || a.name.contains(query, true))
    }
    val featured = filtered.firstOrNull { it.featured } ?: filtered.firstOrNull()
    val others = filtered.filter { it.id != featured?.id }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 18.dp)
        ) {
            item { HeaderRow(onBell) }
            item { Spacer(Modifier.height(14.dp)) }
            item { SearchRow(query) { query = it } }
            item { Spacer(Modifier.height(10.dp)) }
            item { CategorySegment(if (gamesOnly) 1 else cat) { cat = it } }
            item { Spacer(Modifier.height(16.dp)) }

            if (featured != null) {
                item { SectionRow(t("for_you"), t("newest"), onSeeAll = { onSeeAll(if (gamesOnly) 1 else cat) }) }
                item { Spacer(Modifier.height(10.dp)) }
                item { HeroCard(featured, onOpen) }
                item { Spacer(Modifier.height(16.dp)) }
            }
            if (others.isNotEmpty()) {
                item { SectionRow(t("all_apps"), t("see_all"), onSeeAll = { onSeeAll(if (gamesOnly) 1 else cat) }) }
                item { Spacer(Modifier.height(12.dp)) }
                itemsIndexed(others) { i, a ->
                    AppRow(a, onOpen, primary = i == 0)
                    Spacer(Modifier.height(10.dp))
                }
            }
            // «آخر التحديثات»: the newest releases in the catalogue, with what changed
            val ups = Store.updates.ifEmpty {
                // the newest releases, skipping apps already listed above
                Store.recentReleases.filter { r -> others.none { it.id == r.id } }
                    .ifEmpty { Store.recentReleases }
            }
            if (ups.isNotEmpty()) {
                item { Spacer(Modifier.height(8.dp)) }
                item { SectionRow(t("latest_updates"), t("see_all"), onSeeAll = { onSeeAll(if (gamesOnly) 1 else cat) }) }
                item { Spacer(Modifier.height(12.dp)) }
                items(ups.take(3)) { a ->
                    val note = t("release") + " " + a.versionName +
                        (if (a.changelog.isNotBlank()) " — " + a.changelog.take(34) else "")
                    AppRow(a, onOpen, primary = false, note = note)
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
        bottomBar()
    }
}

@Composable
private fun HeaderRow(onBell: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(horizontalAlignment = Alignment.End) {
            NText(t("store"), 20f, Neo.text, FontWeight.SemiBold, spacing = -0.3f)
            Spacer(Modifier.height(3.dp))
            NText(ar(Store.apps.size) + " " + t("apps_today"), 9.5f, Neo.dim)
        }
        Spacer(Modifier.weight(1f))
        NeoPanel(Modifier.size(42.dp), radius = 21f, level = 0.7f) {
            Box(Modifier.fillMaxSize().clickable { onBell() }, contentAlignment = Alignment.Center) {
                BzIcon("bell", 17f, Neo.text)
            }
        }
    }
}

@Composable
private fun SearchRow(query: String, onChange: (String) -> Unit) {
    NeoInset(Modifier.fillMaxWidth().height(44.dp), radius = 22f) {
        Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            BzIcon("search", 16f, Neo.dim)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) NText(t("search_hint"), 12.5f, Neo.dim, maxLines = 1)
                BasicTextField(
                    value = query,
                    onValueChange = onChange,
                    singleLine = true,
                    textStyle = neoStyle(12.5f),
                    cursorBrush = SolidColor(Neo.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.width(10.dp))
            BzIcon("filter", 16f, Neo.dim)
        }
    }
}

@Composable
private fun CategorySegment(selected: Int, onSelect: (Int) -> Unit) {
    val labels = listOf(t("all"), t("games"), t("tools"), t("deen"))
    NeoInset(Modifier.fillMaxWidth().height(42.dp), radius = 21f) {
        Row(Modifier.fillMaxSize().padding(horizontal = 5.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { i, label ->
                val on = i == selected
                Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 2.dp)) {
                    if (on) {
                        NeoPanel(Modifier.fillMaxSize(), radius = 17f, level = 0.55f) {}
                    }
                    Box(
                        Modifier.fillMaxSize().clickable { onSelect(i) },
                        contentAlignment = Alignment.Center
                    ) {
                        NText(label, 11.5f, if (on) Neo.text else Neo.dim, if (on) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionRow(title: String, action: String, onSeeAll: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        NText(title, 12.5f, Neo.text, FontWeight.SemiBold)
        Spacer(Modifier.weight(1f))
        Box(Modifier.clickable { onSeeAll() }) {
            NText(action, 9.5f, Neo.dim)
        }
    }
}

@Composable
private fun HeroCard(app: App, onOpen: (String) -> Unit) {
    NeoPanel(Modifier.fillMaxWidth(), radius = 20f) {
        Row(
            Modifier.fillMaxWidth().clickable { onOpen(app.id) }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconTile(app, 56f, 17f)
            Spacer(Modifier.width(12.dp))
            // the text block hugs the icon with its lines centred, as in the mockup
            Column(Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.CenterHorizontally) {
                NText(t("featured"), 9.5f, Neo.accent, FontWeight.SemiBold, spacing = 0.3f)
                Spacer(Modifier.height(3.dp))
                NText(app.name, 18f, Neo.text, FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                NText(app.description, 9.5f, Neo.dim, align = TextAlign.Center, maxLines = 2)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NText(sizeLabel(app.apkSize), 9.5f, Neo.text, FontWeight.SemiBold, maxLines = 1)
                    NText("  ·  " + countLabel(app.downloads) + " " + t("downloads_word") +
                        "  ·  " + ratingLabel(app.rating) + " ★", 9f, Neo.dim, maxLines = 1)
                }
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun AppRow(app: App, onOpen: (String) -> Unit, primary: Boolean = true, note: String? = null) {
    NeoPanel(Modifier.fillMaxWidth(), radius = 20f, level = 0.75f) {
        Row(
            Modifier.fillMaxWidth().clickable { onOpen(app.id) }.padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconTile(app, 44f, 14f)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                NText(app.name, 13f, Neo.text, FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                NText(note ?: app.description.take(28), 9f, Neo.dim, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NText(sizeLabel(app.apkSize), 9.5f, Neo.text, FontWeight.SemiBold, maxLines = 1)
                    NText("  ·  " + countLabel(app.downloads) + " " + t("downloads_word"), 9f, Neo.faint, maxLines = 1)
                }
            }
            Spacer(Modifier.width(12.dp))
            InstallButton(app, primary)
        }
    }
}

@Composable
fun AppIconTile(app: App, size: Float, radius: Float) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(radius.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF3A3F49), Color(0xFF23272E))))
    ) {
        if (app.iconUrl.isNotBlank()) {
            AsyncImage(
                model = app.iconUrl,
                contentDescription = app.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(radius.dp))
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                NText(app.letter, size * 0.42f, Neo.text, FontWeight.Bold)
            }
        }
    }
}

@Composable
fun InstallButton(app: App, lead: Boolean = true, wide: Boolean = false) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val st = appState(app)
    val p = (Downloads.map[app.id]?.progress ?: 0f).coerceIn(0f, 1f)
    // the percentage reads in English with Latin digits, like the size
    val pct = "\u200E" + String.format(java.util.Locale.US, "%d", (p * 100).toInt()) + "%"
    val label = when (st) {
        State.INSTALL -> t("install")
        State.UPDATE -> t("update")
        State.OPEN -> t("open")
        State.DOWNLOADING, State.WAITING -> pct
        State.READY -> if (wide) t("tap_install") else t("install")
        State.NEED_PERMISSION -> t("install")
        State.ERROR -> t("retry")
    }
    // while it downloads the same button is the cancel action and fills up like water;
    // on the app page it widens for the percentage and for «اضغط للتثبيت»
    if (st == State.DOWNLOADING || st == State.WAITING || st == State.READY) {
        val fill = if (st == State.READY) 1f else p
        val w = if (wide) 95.dp else 68.dp
        val shape = RoundedCornerShape(12.dp)
        Box(Modifier.width(w).height(32.dp)) {
            NeoInset(Modifier.fillMaxSize(), radius = 12f) {}
            Box(Modifier.fillMaxSize().clip(shape)) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(fill)
                        .background(Brush.verticalGradient(listOf(Neo.accent, Neo.accentDeep)))
                )
            }
            Box(
                Modifier.fillMaxSize().clip(shape).clickable {
                    if (st == State.READY) Downloads.installReady(ctx, app.id)
                    else Downloads.cancel(ctx, app.id)
                },
                contentAlignment = Alignment.Center
            ) {
                when {
                    st == State.READY -> NText(label, if (wide) 12.5f else 11.5f, Neo.onAccent, FontWeight.Bold, maxLines = 1)
                    fill > 0.45f -> NText(label, if (wide) 13f else 11.5f, Neo.onAccent, FontWeight.Bold)
                    else -> NText(label, if (wide) 13f else 11.5f, Neo.accent, FontWeight.Bold)
                }
            }
        }
        return
    }
    val primary = st == State.INSTALL && lead
    val mod = Modifier.width(if (wide) 68.dp else 60.dp).height(31.dp)
    val act = {
        when (st) {
            State.OPEN -> openApp(ctx, app.pkg)
            State.NEED_PERMISSION -> Downloads.openInstallSettings(ctx)
            State.READY -> Downloads.installReady(ctx, app.id)
            else -> Downloads.start(ctx, app)
        }
    }
    if (primary) {
        NeoPrimary(mod, radius = 12f, onClick = act, label = label, size = 11.5f)
    } else {
        NeoQuiet(mod, radius = 12f, onClick = act, label = label, size = 11.5f, tint = Neo.accent)
    }
}
