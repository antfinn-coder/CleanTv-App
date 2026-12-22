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
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.tv.material3.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.dataStore by preferencesDataStore(name = "cleantv_prefs")

private object PrefKeys {
    val PINNED_APPS = stringSetPreferencesKey("pinned_apps")
    val HIDDEN_APPS = stringSetPreferencesKey("hidden_apps")
    val WALLPAPER_ID = intPreferencesKey("wallpaper_id")
}

data class TvAppInfo(
    val packageName: String,
    val label: String,
    val bannerOrIcon: ImageBitmap,
    val isBanner: Boolean,
    val isSystemApp: Boolean,
    val apkSizeMb: Float
)

data class JunkScanResult(
    val files: List<File>,
    val totalBytes: Long
)

enum class ScreenRoute {
    HOME, CLEANER, DRAWER
}

private val BgObsidian = Color(0xFF080A0F)
private val CardGlass = Color(0xFF141824)
private val AccentCyan = Color(0xFF00E5FF)
private val AccentEmerald = Color(0xFF10B981)
private val AccentAmber = Color(0xFFF59E0B)
private val AccentRose = Color(0xFFF43F5E)
private val TextPrimary = Color(0xFFF8FAFC)
private val TextSecondary = Color(0xFF94A3B8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CleanTvRootApp()
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun CleanTvRootApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentRoute by remember { mutableStateOf(ScreenRoute.HOME) }
    var allApps by remember { mutableStateOf<List<TvAppInfo>>(emptyList()) }
    var isLoadingApps by remember { mutableStateOf(true) }
    var selectedAppForMenu by remember { mutableStateOf<TvAppInfo?>(null) }
    var showLauncherGuideDialog by remember { mutableStateOf(false) }

    val pinnedPackages by context.dataStore.data
        .map { it[PrefKeys.PINNED_APPS] ?: emptySet() }
        .collectAsState(initial = emptySet())

    val hiddenPackages by context.dataStore.data
        .map { it[PrefKeys.HIDDEN_APPS] ?: emptySet() }
        .collectAsState(initial = emptySet())

    val wallpaperId by context.dataStore.data
        .map { it[PrefKeys.WALLPAPER_ID] ?: 0 }
        .collectAsState(initial = 0)

    LaunchedEffect(Unit) {
        allApps = loadInstalledTvApps(context)
        isLoadingApps = false
        if (pinnedPackages.isEmpty() && allApps.isNotEmpty()) {
            val defaults = allApps.filter { !it.isSystemApp }.take(6).map { it.packageName }.toSet()
            if (defaults.isNotEmpty()) {
                context.dataStore.edit { it[PrefKeys.PINNED_APPS] = defaults }
            }
        }
    }

    BackHandler(enabled = currentRoute != ScreenRoute.HOME) {
        currentRoute = ScreenRoute.HOME
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = BgObsidian,
            surface = CardGlass,
            primary = AccentCyan,
            onBackground = TextPrimary,
            onSurface = TextPrimary
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgObsidian)
        ) {
            WallpaperCanvas(wallpaperId = wallpaperId)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 36.dp, vertical = 24.dp)
            ) {
                TopSystemStatusBar(
                    wallpaperId = wallpaperId,
                    onCycleWallpaper = {
                        scope.launch {
                            context.dataStore.edit { prefs ->
                                prefs[PrefKeys.WALLPAPER_ID] = (wallpaperId + 1) % 4
                            }
                        }
                    },
                    onOpenLauncherGuide = { showLauncherGuideDialog = true }
                )

                Spacer(modifier = Modifier.height(20.dp))

                when (currentRoute) {
                    ScreenRoute.HOME -> HomeLauncherScreen(
                        allApps = allApps,
                        pinnedPackages = pinnedPackages,
                        hiddenPackages = hiddenPackages,
                        isLoading = isLoadingApps,
                        onLaunchApp = { launchTvApp(context, it) },
                        onLongPressApp = { selectedAppForMenu = it },
                        onNavigateCleaner = { currentRoute = ScreenRoute.CLEANER },
                        onNavigateDrawer = { currentRoute = ScreenRoute.DRAWER },
                        onOpenSystemSettings = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                })
                            }
                        }
                    )

                    ScreenRoute.CLEANER -> SmartCleanerScreen(
                        allApps = allApps,
                        onBack = { currentRoute = ScreenRoute.HOME },
                        onOpenAppDetails = { openAppSystemDetails(context, it.packageName) }
                    )

                    ScreenRoute.DRAWER -> AppDrawerScreen(
                        allApps = allApps,
                        pinnedPackages = pinnedPackages,
                        hiddenPackages = hiddenPackages,
                        onBack = { currentRoute = ScreenRoute.HOME },
                        onLaunchApp = { launchTvApp(context, it) },
                        onLongPressApp = { selectedAppForMenu = it }
                    )
                }
            }

            selectedAppForMenu?.let { targetApp ->
                val isPinned = pinnedPackages.contains(targetApp.packageName)
                val isHidden = hiddenPackages.contains(targetApp.packageName)
                AppContextMenuDialog(
                    app = targetApp,
                    isPinned = isPinned,
                    isHidden = isHidden,
                    onDismiss = { selectedAppForMenu = null },
                    onOpenApp = {
                        selectedAppForMenu = null
                        launchTvApp(context, targetApp)
                    },
                    onTogglePin = {
                        scope.launch {
                            context.dataStore.edit { prefs ->
                                val mutable = pinnedPackages.toMutableSet()
                                if (isPinned) mutable.remove(targetApp.packageName)
                                else mutable.add(targetApp.packageName)
                                prefs[PrefKeys.PINNED_APPS] = mutable
                            }
                        }
                        selectedAppForMenu = null
                    },
                    onToggleHide = {
                        scope.launch {
                            context.dataStore.edit { prefs ->
                                val mutableHidden = hiddenPackages.toMutableSet()
                                val mutablePinned = pinnedPackages.toMutableSet()
                                if (isHidden) {
                                    mutableHidden.remove(targetApp.packageName)
                                } else {
                                    mutableHidden.add(targetApp.packageName)
                                    mutablePinned.remove(targetApp.packageName)
                                }
                                prefs[PrefKeys.HIDDEN_APPS] = mutableHidden
                                prefs[PrefKeys.PINNED_APPS] = mutablePinned
                            }
                        }
                        selectedAppForMenu = null
                    },
                    onOpenInfo = {
                        selectedAppForMenu = null
                        openAppSystemDetails(context, targetApp.packageName)
                    }
                )
            }

            if (showLauncherGuideDialog) {
                LauncherSetupDialog(
                    onDismiss = { showLauncherGuideDialog = false },
                    onOpenHomeSettings = {
                        showLauncherGuideDialog = false
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            })
                        }.onFailure {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                })
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun WallpaperCanvas(wallpaperId: Int) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        when (wallpaperId) {
            0 -> {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF0E1D2F), BgObsidian),
                        center = Offset(size.width * 0.25f, size.height * 0.2f),
                        radius = size.width * 0.75f
                    )
                )
            }
            1 -> {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(Color(0xFF091B26), Color(0xFF0D1326), BgObsidian)
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(AccentEmerald.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.8f, size.height * 0.2f),
                        radius = size.width * 0.45f
                    ),
                    radius = size.width * 0.45f,
                    center = Offset(size.width * 0.8f, size.height * 0.2f)
                )
            }
            2 -> {
                drawRect(BgObsidian)
                val step = 64.dp.toPx()
                var x = 0f
                while (x < size.width) {
                    drawLine(
                        color = AccentCyan.copy(alpha = 0.05f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1f
                    )
                    x += step
                }
                var y = 0f
                while (y < size.height) {
                    drawLine(
                        color = AccentCyan.copy(alpha = 0.05f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                    y += step
                }
            }
            else -> {
                drawRect(Color(0xFF030406))
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TopSystemStatusBar(
    wallpaperId: Int,
    onCycleWallpaper: () -> Unit,
    onOpenLauncherGuide: () -> Unit
) {
    val context = LocalContext.current
    var timeText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }
    var ramInfoText by remember { mutableStateOf("RAM --") }
    var storageInfoText by remember { mutableStateOf("Storage --") }
    var isOnline by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEE, dd MMM", Locale("id", "ID"))
        while (true) {
            val now = Date()
            timeText = timeFmt.format(now)
            dateText = dateFmt.format(now)

            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am.getMemoryInfo(memInfo)
            val availMb = memInfo.availMem / (1024 * 1024)
            val totalMb = memInfo.totalMem / (1024 * 1024)
            ramInfoText = "RAM Bebas: ${availMb}MB / ${totalMb}MB"

            val stat = StatFs(Environment.getDataDirectory().path)
            val availGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
            storageInfoText = String.format(Locale.US, "Sisa Ruang: %.1f GB", availGb)

            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            isOnline = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

            delay(3000)
        }
    }

    val wallpaperNames = listOf("Obsidian", "Aurora", "Cyber Grid", "OLED Black")

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AccentCyan.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                CleanTvVectorIcon(type = "spark", tint = AccentCyan, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "CleanTV",
                    color = TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Ultra-Light TV OS",
                    color = AccentCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusBadgePill(text = ramInfoText, accentColor = AccentEmerald)
            StatusBadgePill(text = storageInfoText, accentColor = AccentCyan)
            StatusBadgePill(
                text = if (isOnline) "Online" else "Offline",
                accentColor = if (isOnline) AccentEmerald else AccentAmber
            )

            TvGlassButton(
                label = "Tema: ${wallpaperNames[wallpaperId % 4]}",
                onClick = onCycleWallpaper
            )

            TvGlassButton(
                label = "Set Default",
                onClick = onOpenLauncherGuide
            )

            Spacer(modifier = Modifier.width(6.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = timeText,
                    color = TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = dateText,
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun StatusBadgePill(text: String, accentColor: Color) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(CardGlass.copy(alpha = 0.85f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = text,
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvGlassButton(
    label: String,
    accent: Color = AccentCyan,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = CardGlass.copy(alpha = 0.85f),
            contentColor = TextPrimary,
            focusedContainerColor = accent.copy(alpha = 0.22f),
            focusedContentColor = TextPrimary
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))),
            focusedBorder = Border(BorderStroke(2.dp, accent))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        glow = ClickableSurfaceDefaults.glow(
            focusedGlow = Glow(elevationColor = accent.copy(alpha = 0.35f), elevation = 12.dp)
        )
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun HomeLauncherScreen(
    allApps: List<TvAppInfo>,
    pinnedPackages: Set<String>,
    hiddenPackages: Set<String>,
    isLoading: Boolean,
    onLaunchApp: (TvAppInfo) -> Unit,
    onLongPressApp: (TvAppInfo) -> Unit,
    onNavigateCleaner: 
