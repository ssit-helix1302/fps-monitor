package com.fpsmonitor.app.ui.screen

import android.content.Context
import android.content.Intent
import android.graphics.Color as AColor
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fpsmonitor.app.R
import com.fpsmonitor.app.model.FpsProvider
import com.fpsmonitor.app.model.RamUnit
import com.fpsmonitor.app.model.SurfaceFlingerMethod
import com.fpsmonitor.app.overlay.FpsOverlayService
import com.fpsmonitor.app.ui.components.ColorPickerDialog
import com.fpsmonitor.app.viewmodel.FpsViewModel
import com.fpsmonitor.app.viewmodel.OverlaySettings

enum class MainNavTab(val label: String, val icon: ImageVector) {
    CONSOLE("Console", Icons.Default.Terminal),
    HUD("HUD", Icons.Default.Tune),
    APPS("Apps", Icons.Default.Apps),
    LOGS("Logs", Icons.AutoMirrored.Filled.ShowChart)
}

private fun buildOverlayServiceIntent(context: Context, settings: OverlaySettings): Intent {
    return Intent(context, FpsOverlayService::class.java).apply {
        putExtra(FpsOverlayService.EXTRA_COLOR, settings.color)
        putExtra(FpsOverlayService.EXTRA_SIZE, settings.textSizeSp)
        putExtra(FpsOverlayService.EXTRA_ALPHA, settings.alpha)
        putExtra(FpsOverlayService.EXTRA_BACKGROUND_ALPHA, settings.backgroundAlpha)
        putExtra(FpsOverlayService.EXTRA_POSITION_X, settings.posX)
        putExtra(FpsOverlayService.EXTRA_POSITION_Y, settings.posY)
        putExtra(FpsOverlayService.EXTRA_SHOW_FPS, settings.showFps)
        putExtra(FpsOverlayService.EXTRA_SHOW_TEMP, settings.showTemp)
        putExtra(FpsOverlayService.EXTRA_SHOW_SOC_TEMP, settings.showSocTemp)
        putExtra(FpsOverlayService.EXTRA_SHOW_CPU_TEMP, settings.showCpuTemp)
        putExtra(FpsOverlayService.EXTRA_SHOW_GPU_TEMP, settings.showGpuTemp)
        putExtra(FpsOverlayService.EXTRA_SHOW_CPU_LOAD, settings.showCpuLoad)
        putExtra(FpsOverlayService.EXTRA_SHOW_GPU_LOAD, settings.showGpuLoad)
        putExtra(FpsOverlayService.EXTRA_GRAVITY, settings.gravity)
        putExtra(FpsOverlayService.EXTRA_FPS_PROVIDER, settings.fpsProvider.name)
        putExtra(FpsOverlayService.EXTRA_SURFACE_FLINGER_METHOD, settings.surfaceFlingerMethod.name)
        putExtra(FpsOverlayService.EXTRA_SHOW_BATTERY_POWER, settings.showBatteryPower)
        putExtra(FpsOverlayService.EXTRA_SHOW_BATTERY_CURRENT, settings.showBatteryCurrent)
        putExtra(FpsOverlayService.EXTRA_SHOW_RAM, settings.showRam)
        putExtra(FpsOverlayService.EXTRA_SHOW_AVAILABLE_RAM, settings.showAvailableRam)
        putExtra(FpsOverlayService.EXTRA_SHOW_USED_RAM, settings.showUsedRam)
        putExtra(FpsOverlayService.EXTRA_SHOW_SWAP, settings.showSwap)
        putExtra(FpsOverlayService.EXTRA_RAM_UNIT, settings.ramUnit.name)
        putExtra(FpsOverlayService.EXTRA_CPU_NAME, settings.cpuName)
        putExtra(FpsOverlayService.EXTRA_GPU_NAME, settings.gpuName)
        putExtra(FpsOverlayService.EXTRA_SOC_NAME, settings.socName)
    }
}

@Composable
fun MainScreen(
    viewModel: FpsViewModel,
    showSplash: Boolean,
    onStartOverlay: () -> Unit,
    onStopOverlay: () -> Unit
) {
    val context = LocalContext.current
    val (versionName, buildNumber) = remember(context) {
        try {
            val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val vName = packageInfo.versionName ?: "Unknown"
            val vCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                packageInfo.longVersionCode.toString()
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toString()
            }
            Pair(vName, vCode)
        } catch (_: Exception) {
            Pair("Unknown", "0")
        }
    }

    val shizukuAvailable by viewModel.shizukuAvailable.collectAsState()
    val shizukuGranted by viewModel.shizukuPermissionGranted.collectAsState()
    val overlayGranted by viewModel.overlayPermissionGranted.collectAsState()
    val overlayRunning by viewModel.isOverlayRunning.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val statusMsg by viewModel.statusMessage.collectAsState()

    val installedApps by viewModel.installedApps.collectAsState()
    val isLoadingApps by viewModel.isLoadingApps.collectAsState()
    val sessions by viewModel.sessions.collectAsState()

    var currentTab by rememberSaveable { mutableStateOf(MainNavTab.CONSOLE) }
    var selectedAnalyticsGamePackage by rememberSaveable { mutableStateOf<String?>(null) }
    val isViewingAnalytics = currentTab == MainNavTab.LOGS && selectedAnalyticsGamePackage != null

    LaunchedEffect(Unit) {
        viewModel.checkOverlayPermission(context)
    }

    LaunchedEffect(currentTab) {
        if (currentTab == MainNavTab.APPS && installedApps.isEmpty()) {
            viewModel.loadInstalledApps()
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.refreshStatus()
                viewModel.checkOverlayPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMsg) {
        if (statusMsg.isNotEmpty()) {
            snackbarHostState.showSnackbar(statusMsg)
            viewModel.clearStatus()
        }
    }

    val themeSettings by viewModel.themeSettings.collectAsState()
    var isSettingsOpen by rememberSaveable { mutableStateOf(false) }

    val applyOverlaySettings: (OverlaySettings) -> Unit = { newSettings ->
        viewModel.updateSettings(newSettings)
        if (overlayRunning) {
            context.startForegroundService(buildOverlayServiceIntent(context, newSettings))
        }
    }

    val toggleOverlay: () -> Unit = {
        if (overlayRunning) {
            onStopOverlay()
            viewModel.setOverlayRunning(false)
        } else if (overlayGranted) {
            context.startForegroundService(buildOverlayServiceIntent(context, settings))
            viewModel.setOverlayRunning(true)
        } else {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                )
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (isSettingsOpen) {
            SettingsScreen(
                themeSettings = themeSettings,
                overlaySettings = settings,
                snackbarHostState = snackbarHostState,
                onThemeChange = { viewModel.updateThemeSettings(it) },
                onOverlaySettingsChange = applyOverlaySettings,
                onBack = { isSettingsOpen = false }
            )
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    if (!isViewingAnalytics) {
                        CommandTopBar(
                            overlayRunning = overlayRunning,
                            shizukuReady = shizukuAvailable && shizukuGranted,
                            onOpenSettings = { isSettingsOpen = true }
                        )
                    }
                }
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                ) {
                    val contentBottomPadding = if (!isViewingAnalytics) 78.dp else 0.dp
                    val shizukuReady = shizukuAvailable && shizukuGranted

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = contentBottomPadding)
                    ) {
                        when (currentTab) {
                            MainNavTab.CONSOLE -> {
                                ConsoleScreen(
                                    settings = settings,
                                    overlayRunning = overlayRunning,
                                    overlayGranted = overlayGranted,
                                    shizukuAvailable = shizukuAvailable,
                                    shizukuGranted = shizukuGranted,
                                    shizukuReady = shizukuReady,
                                    onToggleOverlay = toggleOverlay,
                                    onOpenHudBuilder = { currentTab = MainNavTab.HUD },
                                    onRequestShizukuPermission = { viewModel.requestShizukuPermission() },
                                    onRefreshShizuku = { viewModel.checkShizukuStatus() },
                                    onGrantOverlayViaShizuku = { viewModel.grantOverlayViaShizuku(context) },
                                    onOpenOverlaySettings = {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:${context.packageName}")
                                            )
                                        )
                                    },
                                    onSettingsChange = applyOverlaySettings
                                )
                            }
                            MainNavTab.HUD -> {
                                HudBuilderScreen(
                                    settings = settings,
                                    shizukuReady = shizukuReady,
                                    onSettingsChange = applyOverlaySettings
                                )
                            }
                            MainNavTab.APPS -> {
                                GamesScreen(
                                    settings = settings,
                                    installedApps = installedApps,
                                    isLoading = isLoadingApps,
                                    onSetRecordingPackage = { pkg, enabled ->
                                        viewModel.setRecordingPackage(pkg, enabled)
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            MainNavTab.LOGS -> {
                                HistoryScreen(
                                    sessions = sessions,
                                    selectedGamePackage = selectedAnalyticsGamePackage,
                                    onSelectGamePackage = { selectedAnalyticsGamePackage = it },
                                    onDeleteSession = { sessionId ->
                                        viewModel.deleteSession(sessionId)
                                    },
                                    onClearAllSessions = {
                                        viewModel.clearAllSessions()
                                    },
                                    onNavigateToGames = {
                                        currentTab = MainNavTab.APPS
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    if (!isViewingAnalytics) {
                        FloatingCommandDock(
                            currentTab = currentTab,
                            onSelectTab = { currentTab = it },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut(animationSpec = tween(350))
        ) {
            SplashOverlay(versionName = versionName, buildNumber = buildNumber)
        }
    }
}

@Composable
private fun CommandTopBar(
    overlayRunning: Boolean,
    shizukuReady: Boolean,
    onOpenSettings: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "FPS MONITOR",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (overlayRunning) "HUD ACTIVE" else "TELEMETRY CONSOLE",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (shizukuReady) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (shizukuReady) MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Text(
                            text = if (shizukuReady) "SHIZUKU" else "NO SHIZUKU",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (shizukuReady) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenSettings)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = stringResource(R.string.common_settings),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
        }
    }
}

@Composable
private fun FloatingCommandDock(
    currentTab: MainNavTab,
    onSelectTab: (MainNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MainNavTab.entries.forEach { tab ->
                val selected = currentTab == tab
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectTab(tab) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = tab.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            fontSize = 10.5.sp,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleScreen(
    settings: OverlaySettings,
    overlayRunning: Boolean,
    overlayGranted: Boolean,
    shizukuAvailable: Boolean,
    shizukuGranted: Boolean,
    shizukuReady: Boolean,
    onToggleOverlay: () -> Unit,
    onOpenHudBuilder: () -> Unit,
    onRequestShizukuPermission: () -> Unit,
    onRefreshShizuku: () -> Unit,
    onGrantOverlayViaShizuku: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onSettingsChange: (OverlaySettings) -> Unit
) {
    val activeChannelCount = countEnabledSensors(settings, shizukuReady)
    val engineLabel = when {
        !settings.showFps -> "SENSORS ONLY"
        !shizukuReady -> "SHIZUKU REQUIRED"
        settings.surfaceFlingerMethod == SurfaceFlingerMethod.TIMESTATS -> "SF TIMESTATS"
        else -> "SF LATENCY"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Telemetry dial and live HUD monitor stage
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    TelemetryArcGauge(
                        isActive = overlayRunning,
                        accentColor = if (overlayRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (overlayRunning) "STATUS RUNNING" else "STATUS READY",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (overlayRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = engineLabel,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF242A36))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            LiveHudPreview(settings = settings, shizukuReady = shizukuReady)
                        }
                    }
                }

                // Full width tactile trigger button
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleOverlay),
                    shape = RoundedCornerShape(8.dp),
                    color = when {
                        overlayRunning -> MaterialTheme.colorScheme.tertiary
                        !overlayGranted -> MaterialTheme.colorScheme.secondary
                        else -> MaterialTheme.colorScheme.primary
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        val contentCol = when {
                            overlayRunning -> MaterialTheme.colorScheme.onTertiary
                            !overlayGranted -> MaterialTheme.colorScheme.onSecondary
                            else -> MaterialTheme.colorScheme.onPrimary
                        }
                        Icon(
                            imageVector = when {
                                overlayRunning -> Icons.Default.Stop
                                !overlayGranted -> Icons.Default.Layers
                                else -> Icons.Default.PlayArrow
                            },
                            contentDescription = null,
                            tint = contentCol,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                overlayRunning -> stringResource(R.string.stop_overlay)
                                !overlayGranted -> "GRANT OVERLAY ACCESS"
                                else -> stringResource(R.string.start_overlay)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp,
                            color = contentCol
                        )
                    }
                }
            }
        }

        // Asymmetric Bento row: Bridge Access + Quick Stats
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier
                    .weight(1.35f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PERMISSIONS",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.common_refresh),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable(onClick = onRefreshShizuku)
                        )
                    }

                    BridgeStatusRow(
                        label = "Overlay",
                        ok = overlayGranted,
                        actionText = if (overlayGranted) "OK" else if (shizukuReady) "Auto" else "Grant",
                        onAction = {
                            if (!overlayGranted) {
                                if (shizukuReady) onGrantOverlayViaShizuku() else onOpenOverlaySettings()
                            }
                        }
                    )

                    BridgeStatusRow(
                        label = "Shizuku",
                        ok = shizukuReady,
                        actionText = when {
                            shizukuReady -> "OK"
                            shizukuAvailable -> "Auth"
                            else -> "Idle"
                        },
                        onAction = {
                            if (shizukuAvailable && !shizukuGranted) {
                                onRequestShizukuPermission()
                            } else {
                                onRefreshShizuku()
                            }
                        }
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenHudBuilder),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "CHANNELS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$activeChannelCount",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "CONFIGURE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        // Quick metric switches on Console
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "QUICK CHANNELS",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickToggleChip(
                        label = "FPS",
                        checked = settings.showFps && shizukuReady,
                        enabled = shizukuReady,
                        onClick = { onSettingsChange(settings.copy(showFps = !settings.showFps)) }
                    )
                    QuickToggleChip(
                        label = "CPU°",
                        checked = settings.showCpuTemp && shizukuReady,
                        enabled = shizukuReady,
                        onClick = { onSettingsChange(settings.copy(showCpuTemp = !settings.showCpuTemp)) }
                    )
                    QuickToggleChip(
                        label = "GPU°",
                        checked = settings.showGpuTemp && shizukuReady,
                        enabled = shizukuReady,
                        onClick = { onSettingsChange(settings.copy(showGpuTemp = !settings.showGpuTemp)) }
                    )
                    QuickToggleChip(
                        label = "BAT°",
                        checked = settings.showTemp,
                        onClick = { onSettingsChange(settings.copy(showTemp = !settings.showTemp)) }
                    )
                    QuickToggleChip(
                        label = "WATT",
                        checked = settings.showBatteryPower,
                        onClick = { onSettingsChange(settings.copy(showBatteryPower = !settings.showBatteryPower)) }
                    )
                    QuickToggleChip(
                        label = "RAM",
                        checked = settings.showRam,
                        onClick = { onSettingsChange(settings.copy(showRam = !settings.showRam)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryArcGauge(
    isActive: Boolean,
    accentColor: Color,
    trackColor: Color
) {
    Box(
        modifier = Modifier.size(96.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 8.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            drawArc(
                color = trackColor,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                color = accentColor,
                startAngle = 140f,
                sweepAngle = if (isActive) 220f else 155f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "60",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "FPS",
                style = MaterialTheme.typography.labelSmall,
                fontSize = 9.sp,
                color = accentColor
            )
        }
    }
}

@Composable
private fun BridgeStatusRow(
    label: String,
    ok: Boolean,
    actionText: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(enabled = !ok, onClick = onAction)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = actionText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (ok) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun QuickToggleChip(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(6.dp),
        color = when {
            checked && enabled -> MaterialTheme.colorScheme.primaryContainer
            !enabled -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.5f)
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            1.dp,
            if (checked && enabled) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = when {
                checked && enabled -> MaterialTheme.colorScheme.primary
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun HudBuilderScreen(
    settings: OverlaySettings,
    shizukuReady: Boolean,
    onSettingsChange: (OverlaySettings) -> Unit
) {
    var showResetConfirm by remember { mutableStateOf(false) }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.reset_settings_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.reset_settings_msg)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSettingsChange(OverlaySettings())
                        showResetConfirm = false
                    }
                ) {
                    Text(stringResource(R.string.common_reset), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned live HUD preview strip stays visible while scrolling options
        Surface(
            color = Color(0xFF242A36),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "LIVE HUD OUTPUT",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFB6C2D2)
                    )
                    Text(
                        text = stringResource(R.string.common_reset).uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { showResetConfirm = true }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LiveHudPreview(settings = settings, shizukuReady = shizukuReady)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            BuilderSectionHeading("MEASUREMENT ENGINE")
            EngineBuilderSection(settings, shizukuReady, onSettingsChange)

            BuilderSectionHeading("SCREEN ANCHOR")
            PositionBuilderSection(settings, onSettingsChange)

            BuilderSectionHeading("VISUAL STYLING")
            VisualBuilderSection(settings, onSettingsChange)

            BuilderSectionHeading("TELEMETRY CHANNELS")
            ChannelsBuilderSection(settings, shizukuReady, onSettingsChange)

            BuilderSectionHeading("HARDWARE NAMES")
            HardwareNamesSection(settings, onSettingsChange)

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun BuilderSectionHeading(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun EngineBuilderSection(
    settings: OverlaySettings,
    shizukuReady: Boolean,
    onChange: (OverlaySettings) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            if (settings.showFps) {
                EngineRadioRow(
                    title = stringResource(R.string.provider_surfaceflinger),
                    subtitle = if (shizukuReady) stringResource(R.string.provider_surfaceflinger_real) else stringResource(R.string.common_requires_shizuku),
                    selected = true,
                    enabled = shizukuReady,
                    onClick = { onChange(settings.copy(fpsProvider = FpsProvider.SURFACE_FLINGER)) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                val isTimeStats = settings.surfaceFlingerMethod == SurfaceFlingerMethod.TIMESTATS
                ChannelSwitchRow(
                    title = if (isTimeStats) stringResource(R.string.sf_method_timestats_label) else stringResource(R.string.sf_method_latency_label),
                    subtitle = if (isTimeStats) stringResource(R.string.sf_timestats_enabled_desc) else stringResource(R.string.sf_timestats_disabled_desc),
                    checked = isTimeStats,
                    enabled = shizukuReady,
                    onCheckedChange = { checked ->
                        onChange(settings.copy(surfaceFlingerMethod = if (checked) SurfaceFlingerMethod.TIMESTATS else SurfaceFlingerMethod.LATENCY))
                    }
                )
            } else {
                Text(
                    text = "Enable Show FPS below to configure SurfaceFlinger.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }
}

@Composable
private fun EngineRadioRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            enabled = enabled
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
private fun PositionBuilderSection(
    settings: OverlaySettings,
    onChange: (OverlaySettings) -> Unit
) {
    val presets = listOf(
        "TL" to (Gravity.TOP or Gravity.START),
        "TC" to (Gravity.TOP or Gravity.CENTER_HORIZONTAL),
        "TR" to (Gravity.TOP or Gravity.END),
        "BL" to (Gravity.BOTTOM or Gravity.START),
        "BC" to (Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL),
        "BR" to (Gravity.BOTTOM or Gravity.END)
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            presets.chunked(3).forEachIndexed { rowIdx, rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowPresets.forEach { (tag, gravity) ->
                        val selected = settings.gravity == gravity
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    onChange(settings.copy(gravity = gravity, posX = 0, posY = 100))
                                },
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (rowIdx == 0) {
                    Text(
                        text = "DRAG OVERLAY ANYTIME IN GAME",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VisualBuilderSection(
    settings: OverlaySettings,
    onChange: (OverlaySettings) -> Unit
) {
    var showColorPicker by remember { mutableStateOf(false) }

    val presetColors = remember {
        listOf(
            AColor.rgb(142, 216, 184),
            AColor.rgb(142, 197, 236),
            AColor.rgb(237, 241, 247),
            AColor.rgb(232, 192, 125),
            AColor.rgb(230, 161, 170)
        )
    }
    val isCustomColor = settings.color != OverlaySettings.AUTO_COLOR && settings.color !in presetColors

    if (showColorPicker) {
        ColorPickerDialog(
            initialColor = settings.color,
            onDismiss = { showColorPicker = false },
            onColorSelected = { pickedColor ->
                onChange(settings.copy(color = pickedColor))
                showColorPicker = false
            }
        )
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SliderRow(
                label = stringResource(R.string.text_size),
                value = settings.textSizeSp,
                valueRange = 10f..28f,
                steps = 5,
                onValueChange = { onChange(settings.copy(textSizeSp = it)) }
            )

            SliderRow(
                label = stringResource(R.string.opacity),
                value = settings.alpha,
                valueRange = 0.2f..1.0f,
                onValueChange = { onChange(settings.copy(alpha = it)) }
            )

            SliderRow(
                label = stringResource(R.string.bg_opacity),
                value = settings.backgroundAlpha,
                valueRange = 0.0f..1.0f,
                onValueChange = { onChange(settings.copy(backgroundAlpha = it)) }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Text(
                text = stringResource(R.string.color_label),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val isAuto = settings.color == OverlaySettings.AUTO_COLOR
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isAuto) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .border(
                            width = if (isAuto) 2.dp else 1.dp,
                            color = if (isAuto) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { onChange(settings.copy(color = OverlaySettings.AUTO_COLOR)) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "AUTO",
                        color = if (isAuto) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                presetColors.forEach { color ->
                    val selected = settings.color == color
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(color))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { onChange(settings.copy(color = color)) }
                    )
                }

                val rainbowBrush = remember {
                    Brush.sweepGradient(
                        listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(rainbowBrush)
                        .border(
                            width = if (isCustomColor) 2.dp else 1.dp,
                            color = if (isCustomColor) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { showColorPicker = true },
                    contentAlignment = Alignment.Center
                ) {
                    if (isCustomColor) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(settings.color))
                                .border(1.5.dp, Color.White, RoundedCornerShape(4.dp))
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Colorize,
                            contentDescription = stringResource(R.string.color_picker_open),
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps
        )
    }
}

@Composable
private fun ChannelsBuilderSection(
    settings: OverlaySettings,
    shizukuReady: Boolean,
    onChange: (OverlaySettings) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            ChannelSwitchRow(
                title = stringResource(R.string.show_fps),
                subtitle = if (!shizukuReady) stringResource(R.string.common_requires_shizuku) else null,
                checked = settings.showFps,
                enabled = shizukuReady,
                onCheckedChange = { onChange(settings.copy(showFps = it)) }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ChannelSwitchRow(
                title = stringResource(R.string.cpu_temp),
                subtitle = if (!shizukuReady) stringResource(R.string.common_requires_shizuku) else null,
                checked = settings.showCpuTemp,
                enabled = shizukuReady,
                onCheckedChange = { onChange(settings.copy(showCpuTemp = it)) }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ChannelSwitchRow(
                title = stringResource(R.string.gpu_temp),
                subtitle = if (!shizukuReady) stringResource(R.string.common_requires_shizuku) else null,
                checked = settings.showGpuTemp,
                enabled = shizukuReady,
                onCheckedChange = { onChange(settings.copy(showGpuTemp = it)) }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ChannelSwitchRow(
                title = stringResource(R.string.cpu_load),
                subtitle = if (!shizukuReady) stringResource(R.string.common_requires_shizuku) else null,
                checked = settings.showCpuLoad,
                enabled = shizukuReady,
                onCheckedChange = { onChange(settings.copy(showCpuLoad = it)) }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ChannelSwitchRow(
                title = stringResource(R.string.gpu_load),
                subtitle = if (!shizukuReady) stringResource(R.string.common_requires_shizuku) else null,
                checked = settings.showGpuLoad,
                enabled = shizukuReady,
                onCheckedChange = { onChange(settings.copy(showGpuLoad = it)) }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ChannelSwitchRow(
                title = stringResource(R.string.soc_temp),
                subtitle = if (!shizukuReady) stringResource(R.string.common_requires_shizuku) else null,
                checked = settings.showSocTemp,
                enabled = shizukuReady,
                onCheckedChange = { onChange(settings.copy(showSocTemp = it)) }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ChannelSwitchRow(
                title = stringResource(R.string.battery_temp),
                checked = settings.showTemp,
                onCheckedChange = { onChange(settings.copy(showTemp = it)) }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ChannelSwitchRow(
                title = stringResource(R.string.battery_power),
                checked = settings.showBatteryPower,
                onCheckedChange = { onChange(settings.copy(showBatteryPower = it)) }
            )
            if (settings.showBatteryPower) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ChannelSwitchRow(
                    title = stringResource(R.string.battery_current),
                    checked = settings.showBatteryCurrent,
                    onCheckedChange = { onChange(settings.copy(showBatteryCurrent = it)) }
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            ChannelSwitchRow(
                title = stringResource(R.string.ram_overlays),
                checked = settings.showRam,
                onCheckedChange = { onChange(settings.copy(showRam = it)) }
            )
            if (settings.showRam) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ChannelSwitchRow(
                    title = stringResource(R.string.available_ram),
                    checked = settings.showAvailableRam,
                    onCheckedChange = { onChange(settings.copy(showAvailableRam = it)) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ChannelSwitchRow(
                    title = stringResource(R.string.used_ram),
                    checked = settings.showUsedRam,
                    onCheckedChange = { onChange(settings.copy(showUsedRam = it)) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                ChannelSwitchRow(
                    title = stringResource(R.string.show_swap),
                    checked = settings.showSwap,
                    onCheckedChange = { onChange(settings.copy(showSwap = it)) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RamUnit.entries.forEach { unit ->
                        val selected = settings.ramUnit == unit
                        val label = when (unit) {
                            RamUnit.GB -> stringResource(R.string.ram_unit_gb)
                            RamUnit.MB -> stringResource(R.string.ram_unit_mb)
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onChange(settings.copy(ramUnit = unit)) },
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f)
                )
            }
        }
        Switch(
            checked = checked && enabled,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
fun HardwareNamesSection(
    settings: OverlaySettings,
    onChange: (OverlaySettings) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HardwareNameField(
                label = stringResource(R.string.hardware_cpu_label),
                placeholder = stringResource(R.string.hardware_cpu_hint),
                value = settings.cpuName,
                onValueChange = { onChange(settings.copy(cpuName = it)) }
            )
            HardwareNameField(
                label = stringResource(R.string.hardware_gpu_label),
                placeholder = stringResource(R.string.hardware_gpu_hint),
                value = settings.gpuName,
                onValueChange = { onChange(settings.copy(gpuName = it)) }
            )
            HardwareNameField(
                label = stringResource(R.string.hardware_soc_label),
                placeholder = stringResource(R.string.hardware_soc_hint),
                value = settings.socName,
                onValueChange = { onChange(settings.copy(socName = it)) }
            )
        }
    }
}

@Composable
private fun HardwareNameField(
    label: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = stringResource(R.string.common_close)
                    )
                }
            }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
        ),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    )
}

private fun countEnabledSensors(settings: OverlaySettings, shizukuReady: Boolean): Int {
    return (if (settings.showFps && shizukuReady) 1 else 0) +
            (if (settings.showCpuTemp && shizukuReady) 1 else 0) +
            (if (settings.showGpuTemp && shizukuReady) 1 else 0) +
            (if (settings.showCpuLoad && shizukuReady) 1 else 0) +
            (if (settings.showGpuLoad && shizukuReady) 1 else 0) +
            (if (settings.showSocTemp && shizukuReady) 1 else 0) +
            (if (settings.showTemp) 1 else 0) +
            (if (settings.showBatteryPower) 1 else 0) +
            (if (settings.showRam) 1 else 0) +
            (if (settings.showRam && settings.showSwap) 1 else 0)
}

@Composable
private fun LiveHudPreview(settings: OverlaySettings, shizukuReady: Boolean) {
    val hasCpu = settings.showCpuTemp
    val hasGpu = settings.showGpuTemp
    val hasCpuLoad = settings.showCpuLoad
    val hasGpuLoad = settings.showGpuLoad
    val hasSoc = settings.showSocTemp
    val hasBatt = settings.showTemp
    val hasBattPower = settings.showBatteryPower
    val hasRam = settings.showRam && (settings.showAvailableRam || settings.showUsedRam)
    val hasSwap = settings.showRam && settings.showSwap

    val cpuLabel = settings.cpuName.trim().ifEmpty { "CPU" }
    val gpuLabel = settings.gpuName.trim().ifEmpty { "GPU" }
    val socLabel = settings.socName.trim().ifEmpty { "SOC" }

    val enabledMetricCount = (if (settings.showFps) 1 else 0) +
            (if (hasCpu) 1 else 0) +
            (if (hasCpuLoad) 1 else 0) +
            (if (hasGpu) 1 else 0) +
            (if (hasGpuLoad) 1 else 0) +
            (if (hasSoc) 1 else 0) +
            (if (hasBatt) 1 else 0) +
            (if (hasBattPower) 1 else 0) +
            (if (hasRam) 1 else 0) +
            (if (hasSwap) 1 else 0)

    val thermalGroupCount = (if (hasCpu || hasCpuLoad) 1 else 0) +
            (if (hasGpu || hasGpuLoad) 1 else 0) +
            (if (hasSoc) 1 else 0) +
            (if (hasBatt || hasBattPower) 1 else 0)

    val hasThermals = thermalGroupCount > 0
    val stackVertically = (enabledMetricCount > 3) ||
            (thermalGroupCount > 1 && (settings.showFps || thermalGroupCount > 2)) ||
            hasRam || hasSwap

    Surface(
        color = Color(0xFF1E242E).copy(alpha = settings.backgroundAlpha),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, Color(0xFF8EC5EC).copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = 12.dp,
                vertical = if (stackVertically) 7.dp else 5.dp
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                buildAnnotatedString {
                    val fpsValueColor = if (settings.color == OverlaySettings.AUTO_COLOR) {
                        if (shizukuReady) Color(0xFF8ED8B8) else Color(0xFFE6A1AA)
                    } else {
                        Color(settings.color)
                    }
                    val labelColor = Color(0xFF8EC5EC)
                    val valueColor = Color(0xFFEDF1F7)

                    if (settings.showFps) {
                        withStyle(SpanStyle(color = labelColor, fontWeight = FontWeight.Bold)) { append("FPS ") }
                        withStyle(SpanStyle(color = fpsValueColor, fontWeight = FontWeight.Bold)) {
                            append(if (shizukuReady) "60" else "--")
                        }
                    }

                    if (hasThermals) {
                        var isFirstThermalOnLine = if (settings.showFps) {
                            if (stackVertically) {
                                append("\n")
                                true
                            } else {
                                false
                            }
                        } else {
                            true
                        }
                        fun appendThermal(tag: String, value: String) {
                            if (!isFirstThermalOnLine) {
                                if (stackVertically) {
                                    append("\n")
                                } else {
                                    withStyle(SpanStyle(color = Color.Gray)) { append("  |  ") }
                                }
                            }
                            withStyle(SpanStyle(color = labelColor, fontWeight = FontWeight.Bold)) { append("$tag ") }
                            withStyle(SpanStyle(color = valueColor, fontWeight = FontWeight.Bold)) { append(value) }
                            isFirstThermalOnLine = false
                        }

                        if (hasCpu || hasCpuLoad) {
                            val cpuDisplay = when {
                                hasCpu && hasCpuLoad -> "42.1°C 52%"
                                hasCpuLoad -> "52%"
                                else -> "42.1°C"
                            }
                            appendThermal(cpuLabel, cpuDisplay)
                        }
                        if (hasGpu || hasGpuLoad) {
                            val gpuDisplay = when {
                                hasGpu && hasGpuLoad -> "38.5°C 45%"
                                hasGpuLoad -> "45%"
                                else -> "38.5°C"
                            }
                            appendThermal(gpuLabel, gpuDisplay)
                        }
                        if (hasSoc) appendThermal(socLabel, "45.2°C")
                        val powerPreview = if (settings.showBatteryCurrent) "-2.4W (-600mA)" else "-2.4W"
                        val powerSuffix = if (hasBattPower) " $powerPreview" else ""
                        when {
                            hasBatt -> appendThermal("BATT", "38.5°C$powerSuffix")
                            hasBattPower -> appendThermal("BAT", powerPreview)
                        }
                    }

                    if (hasRam) {
                        if (length > 0) {
                            append("\n")
                        }
                        val availPreview = if (settings.ramUnit == RamUnit.MB) "1843 MB (45%)" else "1.8 GB (45%)"
                        val usedPreview = if (settings.ramUnit == RamUnit.MB) "2252 MB (55%)" else "2.2 GB (55%)"
                        if (settings.showAvailableRam && settings.showUsedRam) {
                            withStyle(SpanStyle(color = labelColor, fontWeight = FontWeight.Bold)) { append("RAM: ") }
                            withStyle(SpanStyle(color = valueColor, fontWeight = FontWeight.Bold)) { append(availPreview) }
                            append("\n           ")
                            withStyle(SpanStyle(color = valueColor, fontWeight = FontWeight.Bold)) { append(usedPreview) }
                        } else if (settings.showAvailableRam) {
                            withStyle(SpanStyle(color = labelColor, fontWeight = FontWeight.Bold)) { append("RAM: ") }
                            withStyle(SpanStyle(color = valueColor, fontWeight = FontWeight.Bold)) { append(availPreview) }
                        } else if (settings.showUsedRam) {
                            withStyle(SpanStyle(color = labelColor, fontWeight = FontWeight.Bold)) { append("RAM: ") }
                            withStyle(SpanStyle(color = valueColor, fontWeight = FontWeight.Bold)) { append(usedPreview) }
                        }
                    }

                    if (hasSwap) {
                        if (length > 0) {
                            append("\n")
                        }
                        val swapPreview = if (settings.ramUnit == RamUnit.MB) "1024 MB (25%)" else "1.0 GB (25%)"
                        withStyle(SpanStyle(color = labelColor, fontWeight = FontWeight.Bold)) { append("SWP: ") }
                        withStyle(SpanStyle(color = valueColor, fontWeight = FontWeight.Bold)) { append(swapPreview) }
                    }

                    if (length == 0) {
                        withStyle(SpanStyle(color = valueColor, fontWeight = FontWeight.Bold)) { append("...") }
                    }
                },
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = settings.textSizeSp.sp * 0.65f,
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier.scale(1f)
            )
        }
    }
}

@Composable
fun SplashOverlay(
    versionName: String = "",
    buildNumber: String = ""
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                    modifier = Modifier.size(88.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_background),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize()
                        )
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier
                                .fillMaxSize()
                                .scale(1.35f)
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    "FPS MONITOR",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.5.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    stringResource(R.string.app_tagline),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val versionDisplay = remember(versionName, buildNumber) {
                when {
                    versionName.isNotBlank() && buildNumber.isNotBlank() -> "v$versionName ($buildNumber)"
                    versionName.isNotBlank() -> "v$versionName"
                    else -> ""
                }
            }

            if (versionDisplay.isNotBlank()) {
                Text(
                    text = versionDisplay,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 28.dp)
                )
            }
        }
    }
}
