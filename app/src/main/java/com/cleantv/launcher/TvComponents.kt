package com.cleantv.launcher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.tv.material3.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val Context.dataStore by preferencesDataStore(name = "cleantv_prefs")

object Keys {
    val PINNED = stringSetPreferencesKey("pinned_apps")
    val HIDDEN = stringSetPreferencesKey("hidden_apps")
    val THEME = intPreferencesKey("wallpaper_id")
}

data class TvApp(
    val pkg: String,
    val label: String,
    val icon: ImageBitmap,
    val isBanner: Boolean,
    val isSys: Boolean,
    val sizeMb: Float
)

enum class Tab { HOME, CLEANER, DRAWER }

val BgDark = Color(0xFF080A0F)
val CardBg = Color(0xFF141824)
val Cyan = Color(0xFF00E5FF)
val Emerald = Color(0xFF10B981)
val Amber = Color(0xFFF59E0B)
val Rose = Color(0xFFF43F5E)
val TxtMain = Color(0xFFF8FAFC)
val TxtSub = Color(0xFF94A3B8)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    accent: Color = Cyan,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = CardBg.copy(alpha = 0.88f),
            contentColor = TxtMain,
            focusedContainerColor = Color(0xFF1B2438),
            focusedContentColor = TxtMain
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))),
            focusedBorder = Border(BorderStroke(2.5.dp, accent))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        glow = ClickableSurfaceDefaults.glow(
            focusedGlow = Glow(elevationColor = accent.copy(alpha = 0.35f), elevation = 14.dp)
        ),
        content = content
    )
}

@Composable
fun ThemeBackdrop(theme: Int) {
    Canvas(Modifier.fillMaxSize()) {
        when (theme) {
            0 -> drawRect(Brush.radialGradient(listOf(Color(0xFF0E1D2F), BgDark), Offset(size.width * 0.25f, size.height * 0.2f), size.width * 0.75f))
            1 -> drawRect(Brush.linearGradient(listOf(Color(0xFF091B26), Color(0xFF0D1326), BgDark)))
            2 -> {
                drawRect(BgDark)
                val step = 64.dp.toPx()
                var x = 0f; while (x < size.width) { drawLine(Cyan.copy(0.05f), Offset(x, 0f), Offset(x, size.height), 1f); x += step }
                var y = 0f; while (y < size.height) { drawLine(Cyan.copy(0.05f), Offset(0f, y), Offset(size.width, y), 1f); y += step }
            }
            else -> drawRect(Color(0xFF030406))
        }
    }
}

@Composable
fun TopBar(theme: Int, onTheme: () -> Unit, onGuide: () -> Unit) {
    val ctx = LocalContext.current
    var clock by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var ram by remember { mutableStateOf("RAM --") }
    var disk by remember { mutableStateOf("Ruang --") }
    var online by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val tf = SimpleDateFormat("HH:mm", Locale.getDefault())
        val df = SimpleDateFormat("EEE, dd MMM", Locale.getDefault())
        while (true) {
            val now = Date()
            clock = tf.format(now)
            date = df.format(now)
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            ram = "RAM Bebas: ${mi.availMem / 1048576}MB"
            val st = StatFs(Environment.getDataDirectory().path)
            disk = String.format(Locale.US, "Sisa: %.1f GB", (st.availableBlocksLong * st.blockSizeLong) / 1073741824.0)
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            online = cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
            delay(3000)
        }
    }

    val themes = listOf("Obsidian", "Aurora", "Grid", "OLED")
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text("CleanTV", color = TxtMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Ultra-Light TV OS", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(ram, Emerald)
            Pill(disk, Cyan)
            Pill(if (online) "Online" else "Offline", if (online) Emerald else Amber)
            GlassCard(onClick = onTheme) { Text("Tema: ${themes[theme % 4]}", Modifier.padding(12.dp, 7.dp), fontSize = 12.sp) }
            GlassCard(onClick = onGuide) { Text("Set Default", Modifier.padding(12.dp, 7.dp), fontSize = 12.sp) }
            Column(horizontalAlignment = Alignment.End) {
                Text(clock, color = TxtMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(date, color = TxtSub, fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun Pill(text: String, color: Color) {
    Row(Modifier.clip(CircleShape).background(CardBg.copy(0.85f)).padding(10.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, color = TxtMain, fontSize = 12.sp)
    }
}

suspend fun fetchApps(ctx: Context): List<TvApp> = withContext(Dispatchers.IO) {
    val pm = ctx.packageManager
    val map = linkedMapOf<String, TvApp>()
    val res = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0) +
              pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
    for (r in res) {
        val pkg = r.activityInfo?.packageName ?: continue
        if (pkg == ctx.packageName || map.containsKey(pkg)) continue
        val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: continue
        val label = r.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pm.getApplicationLabel(info).toString()
        val banner = runCatching { pm.getApplicationBanner(info) }.getOrNull()
        val drw = banner ?: r.loadIcon(pm)
        val isBan = banner != null
        val size = runCatching { File(info.sourceDir).length() / 1048576f }.getOrDefault(0f)
        map[pkg] = TvApp(pkg, label, drw.toImg(if (isBan) 320 else 144, if (isBan) 180 else 144), isBan, (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0, size)
    }
    map.values.sortedBy { it.label.lowercase(Locale.getDefault()) }
}

fun Drawable.toImg(w: Int, h: Int): ImageBitmap {
    val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    setBounds(0, 0, c.width, c.height)
    draw(c)
    return b.asImageBitmap()
}

fun openApp(ctx: Context, app: TvApp) {
    val i = ctx.packageManager.getLeanbackLaunchIntentForPackage(app.pkg) ?: ctx.packageManager.getLaunchIntentForPackage(app.pkg)
    if (i != null) runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    else Toast.makeText(ctx, "Gagal membuka ${app.label}", Toast.LENGTH_SHORT).show()
}

fun openAppDetails(ctx: Context, pkg: String) {
    runCatching {
        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

fun openSettings(ctx: Context, action: String) {
    runCatching { ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}

suspend fun scanJunk(ctx: Context): Pair<List<File>, Long> = withContext(Dispatchers.IO) {
    val list = mutableListOf<File>()
    var total = 0L
    val dirs = listOfNotNull(ctx.cacheDir, ctx.externalCacheDir, Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS))
    for (d in dirs) {
        if (!d.exists() || !d.canRead()) continue
        d.walkTopDown().maxDepth(3).forEach { f ->
            if (f.isFile) {
                val n = f.name.lowercase(Locale.getDefault())
                if (f.absolutePath.contains("/cache") || n.endsWith(".apk") || n.endsWith(".tmp") || n.endsWith(".log")) {
                    list.add(f); total += f.length()
                }
            }
        }
    }
    list to total
}

suspend fun deleteJunk(files: List<File>): Long = withContext(Dispatchers.IO) {
    var freed = 0L
    for (f in files) {
        val len = f.length()
        if (runCatching { f.delete() }.getOrDefault(false)) freed += len
    }
    freed
}
