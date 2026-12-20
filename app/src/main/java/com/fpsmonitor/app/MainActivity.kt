package com.fpsmonitor.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModelProvider
import com.fpsmonitor.app.overlay.FpsOverlayService
import com.fpsmonitor.app.ui.screen.MainScreen
import com.fpsmonitor.app.ui.theme.AppThemeMode
import com.fpsmonitor.app.ui.theme.FpsMeterTheme
import com.fpsmonitor.app.viewmodel.FpsViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: FpsViewModel

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled by viewmodel check */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        var keepSplash = true
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { keepSplash }

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        createNotificationChannel()

        viewModel = ViewModelProvider(
            this,
            FpsViewModel.Factory(packageManager, this)
        ).get(FpsViewModel::class.java)

        // Request POST_NOTIFICATIONS on Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            val themeSettings by viewModel.themeSettings.collectAsState()
            val isDark = when (themeSettings.themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
            }

            SideEffect {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
            }

            FpsMeterTheme(darkTheme = isDark) {
                var showSplash by remember { mutableStateOf(true) }

                LaunchedEffect(Unit) {
                    keepSplash = false
                    delay(300)
                    showSplash = false
                }

                MainScreen(
                    viewModel = viewModel,
                    showSplash = showSplash,
                    onStartOverlay = { startOverlayService() },
                    onStopOverlay = { stopOverlayService() }
                )
            }
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            FpsOverlayService.CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notif_channel_desc)
            setShowBadge(false)
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(channel)
    }

    private fun startOverlayService() {
        val intent = Intent(this, FpsOverlayService::class.java)
        startForegroundService(intent)
    }

    private fun stopOverlayService() {
        stopService(Intent(this, FpsOverlayService::class.java))
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshStatus()
        viewModel.checkOverlayPermission(this)
    }
}
