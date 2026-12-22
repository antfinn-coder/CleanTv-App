package com.cleantv.launcher

import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.datastore.preferences.core.edit
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CleanTvApp() }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun CleanTvApp() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(Tab.HOME) }
    var apps by remember { mutableStateOf<List<TvApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var menuApp by remember { mutableStateOf<TvApp?>(null) }
    var showGuide by remember { mutableStateOf(false) }

    val pinned by ctx.dataStore.data.map { it[Keys.PINNED] ?: emptySet() }.collectAsState(emptySet())
    val hidden by ctx.dataStore.data.map { it[Keys.HIDDEN] ?: emptySet() }.collectAsState(emptySet())
    val theme by ctx.dataStore.data.map { it[Keys.THEME] ?: 0 }.collectAsState(0)

    LaunchedEffect(Unit) {
        apps = fetchApps(ctx)
        loading = false
        if (pinned.isEmpty() && apps.isNotEmpty()) {
            val defaults = apps.filter { !it.isSys }.take(6).map { it.pkg }.toSet()
            if (defaults.isNotEmpty()) ctx.dataStore.edit { it[Keys.PINNED] = defaults }
        }
    }

    BackHandler(enabled = tab != Tab.HOME) { tab = Tab.HOME }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = BgDark, surface = CardBg, primary = Cyan,
            onBackground = TxtMain, onSurface = TxtMain
        )
    ) {
        Box(Modifier.fillMaxSize().background(BgDark)) {
            ThemeBackdrop(theme)
            Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 20.dp)) {
                TopBar(
                    theme = theme,
                    onTheme = { scope.launch { ctx.dataStore.edit { it[Keys.THEME] = (theme + 1) % 4 } } },
                    onGuide = { showGuide = true }
                )
                Spacer(Modifier.height(16.dp))
                when (tab) {
                    Tab.HOME -> HomeView(
                        apps = apps, pinned = pinned, hidden = hidden, loading = loading,
                        onOpen = { openApp(ctx, it) },
                        onMenu = { menuApp = it },
                        onCleaner = { tab = Tab.CLEANER },
                        onDrawer = { tab = Tab.DRAWER },
                        onSettings = { openSettings(ctx, Settings.ACTION_SETTINGS) }
                    )
                    Tab.CLEANER -> CleanerView(
                        apps = apps,
                        onBack = { tab = Tab.HOME },
                        onDetails = { openAppDetails(ctx, it.pkg) }
                    )
                    Tab.DRAWER -> DrawerView(
                        apps = apps, pinned = pinned, hidden = hidden,
                        onBack = { tab = Tab.HOME },
                        onOpen = { openApp(ctx, it) },
                        onMenu = { menuApp = it }
                    )
                }
            }

            menuApp?.let { app ->
                val isPin = pinned.contains(app.pkg)
                val isHid = hidden.contains(app.pkg)
                Dialog(onDismissRequest = { menuApp = null }) {
                    Column(
                        Modifier.width(360.dp).clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF111622)).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(app.label, color = TxtMain, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(app.pkg, color = TxtSub, fontSize = 12.sp)
                        Spacer(Modifier.height(4.dp))
                        GlassCard(Modifier.fillMaxWidth(), Cyan, { menuApp = null; openApp(ctx, app) }) {
                            Text("Buka Aplikasi", Modifier.padding(14.dp), fontWeight = FontWeight.SemiBold)
                        }
                        GlassCard(Modifier.fillMaxWidth(), Emerald, {
                            scope.launch {
                                ctx.dataStore.edit {
                                    val m = pinned.toMutableSet()
                                    if (isPin) m.remove(app.pkg) else m.add(app.pkg)
                                    it[Keys.PINNED] = m
                                }
                            }
                            menuApp = null
                        }) {
                            Text(if (isPin) "Lepas dari Beranda" else "Sematkan ke Beranda", Modifier.padding(14.dp), fontWeight = FontWeight.SemiBold)
                        }
                        GlassCard(Modifier.fillMaxWidth(), Amber, {
                            scope.launch {
                                ctx.dataStore.edit {
                                    val h = hidden.toMutableSet()
                                    val p = pinned.toMutableSet()
                                    if (isHid) h.remove(app.pkg) else { h.add(app.pkg); p.remove(app.pkg) }
                                    it[Keys.HIDDEN] = h; it[Keys.PINNED] = p
                                }
                            }
                            menuApp = null
                        }) {
                            Text(if (isHid) "Tampilkan Aplikasi" else "Sembunyikan (Bloatware)", Modifier.padding(14.dp), fontWeight = FontWeight.SemiBold)
                        }
                        GlassCard(Modifier.fillMaxWidth(), Rose, { menuApp = null; openAppDetails(ctx, app.pkg) }) {
                            Text("Info Aplikasi / Force Stop / Uninstall", Modifier.padding(14.dp), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (showGuide) {
                Dialog(onDismissRequest = { showGuide = false }) {
                    Column(
                        Modifier.width(440.dp).clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF111622)).padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Jadikan CleanTV Launcher Utama", color = Cyan, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "1. Klik Buka Pengaturan Beranda di bawah lalu pilih CleanTV.\n" +
                            "2. Khusus Google TV, jalankan via ADB TV di HP:\n" +
                            "cmd package set-home-activity com.cleantv.launcher/.MainActivity",
                            color = TxtMain, fontSize = 13.sp, lineHeight = 18.sp
                        )
                        GlassCard(Modifier.fillMaxWidth(), Emerald, {
                            showGuide = false
                            openSettings(ctx, Settings.ACTION_HOME_SETTINGS)
                        }) {
                            Text("Buka Pengaturan Aplikasi Beranda", Modifier.padding(14.dp), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeView(
    apps: List<TvApp>, pinned: Set<String>, hidden: Set<String>, loading: Boolean,
    onOpen: (TvApp) -> Unit, onMenu: (TvApp) -> Unit, onCleaner: () -> Unit, onDrawer: () -> Unit, onSettings: () -> Unit
) {
    val favs = remember(apps, pinned, hidden) { apps.filter { pinned.contains(it.pkg) && !hidden.contains(it.pkg) } }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text("AKSES CEPAT & OPTIMASI", color = TxtSub, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                GlassCard(Modifier.weight(1f).height(92.dp), Emerald, onCleaner) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Smart Cleaner", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Emerald)
                        Text("Bersihkan sampah & cache", fontSize = 12.sp, color = TxtSub)
                    }
                }
                GlassCard(Modifier.weight(1f).height(92.dp), Cyan, onDrawer) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Semua Aplikasi", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Cyan)
                        Text("${apps.count { !hidden.contains(it.pkg) }} aplikasi terpasang", fontSize = 12.sp, color = TxtSub)
                    }
                }
                GlassCard(Modifier.weight(1f).height(92.dp), Amber, onSettings) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Pengaturan TV", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Amber)
                        Text("Wi-Fi, Bluetooth & Sistem", fontSize = 12.sp, color = TxtSub)
                    }
                }
            }
        }

        Column {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("APLIKASI FAVORIT (TAHAN OK UNTUK ATUR)", color = TxtSub, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                GlassCard(onClick = onDrawer) { Text("+ Tambah Aplikasi", Modifier.padding(12.dp, 6.dp), fontSize = 12.sp) }
            }
            Spacer(Modifier.height(10.dp))
            if (loading) {
                Text("Memuat daftar aplikasi...", color = TxtSub)
            } else if (favs.isEmpty()) {
                GlassCard(onClick = onDrawer) { Text("Belum ada favorit. Klik OK untuk pilih aplikasi.", Modifier.padding(20.dp)) }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(favs, key = { it.pkg }) { app ->
                        GlassCard(Modifier.width(168.dp).height(126.dp), Cyan, { onOpen(app) }, { onMenu(app) }) {
                            Column(Modifier.fillMaxSize().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Image(app.icon, app.label, contentScale = if (app.isBanner) ContentScale.Crop else ContentScale.Fit, modifier = Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(8.dp)))
                                Spacer(Modifier.height(6.dp))
                                Text(app.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardBg.copy(0.6f)).padding(14.dp, 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Navigasi Remote: Panah arah • OK buka • Tahan OK untuk Pin/Sembunyikan", color = TxtSub, fontSize = 11.sp)
            Text("0 Iklan • Ultra-Ringan", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CleanerView(apps: List<TvApp>, onBack: () -> Unit, onDetails: (TvApp) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var junk by remember { mutableStateOf<Pair<List<File>, Long>>(emptyList<File>() to 0L) }
    var status by remember { mutableStateOf("Memindai file sampah & cache...") }

    LaunchedEffect(Unit) {
        junk = scanJunk(ctx)
        status = String.format(Locale.US, "Ditemukan %d file sampah (%.2f MB)", junk.first.size, junk.second / 1048576.0)
    }

    val heavy = remember(apps) { apps.filter { !it.isSys || it.sizeMb > 25f }.sortedByDescending { it.sizeMb } }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassCard(onClick = onBack) { Text("← Beranda", Modifier.padding(12.dp, 8.dp), fontSize = 12.sp) }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("Smart Cleaner & RAM Optimizer", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(status, color = Emerald, fontSize = 12.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassCard(accent = Emerald, onClick = {
                    scope.launch {
                        val freed = deleteJunk(junk.first)
                        junk = scanJunk(ctx)
                        status = String.format(Locale.US, "Berhasil membersihkan %.2f MB sampah!", freed / 1048576.0)
                    }
                }) { Text("Hapus Sampah", Modifier.padding(14.dp, 8.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold) }

                GlassCard(accent = Cyan, onClick = {
                    val ok = runCatching { Runtime.getRuntime().exec(arrayOf("sh", "-c", "pm trim-caches 999G")).waitFor() == 0 }.getOrDefault(false)
                    if (ok) status = "Trim cache sistem berhasil!" else openSettings(ctx, Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
                }) { Text("Trim Cache Sistem", Modifier.padding(14.dp, 8.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("PILIH APLIKASI UNTUK PAKSA BERHENTI & HAPUS CACHE:", color = TxtSub, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(heavy, key = { it.pkg }) { app ->
                GlassCard(Modifier.fillMaxWidth(), Cyan, { onDetails(app) }) {
                    Row(Modifier.fillMaxWidth().padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(app.icon, app.label, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(app.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text("${app.pkg} • ${String.format(Locale.US, "%.1f MB", app.sizeMb)}", color = TxtSub, fontSize = 11.sp)
                            }
                        }
                        Text("Paksa Berhenti & Cache →", color = Rose, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerView(
    apps: List<TvApp>, pinned: Set<String>, hidden: Set<String>,
    onBack: () -> Unit, onOpen: (TvApp) -> Unit, onMenu: (TvApp) -> Unit
) {
    var showHidden by remember { mutableStateOf(false) }
    val list = remember(apps, hidden, showHidden) {
        if (showHidden) apps.filter { hidden.contains(it.pkg) } else apps.filter { !hidden.contains(it.pkg) }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassCard(onClick = onBack) { Text("← Beranda", Modifier.padding(12.dp, 8.dp), fontSize = 12.sp) }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(if (showHidden) "Tersembunyi (${list.size})" else "Semua Aplikasi (${list.size})", fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("OK buka • Tahan OK untuk Pin atau Sembunyikan", color = TxtSub, fontSize = 12.sp)
                }
            }
            GlassCard(accent = Amber, onClick = { showHidden = !showHidden }) {
                Text(if (showHidden) "Aplikasi Aktif" else "Tersembunyi (${hidden.size})", Modifier.padding(14.dp, 8.dp), fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        LazyVerticalGrid(GridCells.Adaptive(156.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(list, key = { it.pkg }) { app ->
                val isPin = pinned.contains(app.pkg)
                GlassCard(Modifier.height(128.dp), Cyan, { onOpen(app) }, { onMenu(app) }) {
                    Column(Modifier.fillMaxSize().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Image(app.icon, app.label, contentScale = if (app.isBanner) ContentScale.Crop else ContentScale.Fit, modifier = Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(8.dp)))
                        Spacer(Modifier.height(6.dp))
                        Text(if (isPin) "★ ${app.label}" else app.label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
