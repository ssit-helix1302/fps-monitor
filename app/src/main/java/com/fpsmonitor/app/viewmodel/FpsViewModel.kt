package com.fpsmonitor.app.viewmodel

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.fpsmonitor.app.R
import com.fpsmonitor.app.model.FpsProvider
import com.fpsmonitor.app.model.FpsSessionRecord
import com.fpsmonitor.app.model.RamUnit
import com.fpsmonitor.app.model.SurfaceFlingerMethod
import com.fpsmonitor.app.overlay.FpsOverlayService
import com.fpsmonitor.app.recording.FpsRecordingManager
import com.fpsmonitor.app.shizuku.ShizukuHelper
import com.fpsmonitor.app.ui.theme.AppThemeSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

data class OverlaySettings(
    val color: Int = AUTO_COLOR,
    val textSizeSp: Float = 14f,
    val alpha: Float = 1.0f,
    val backgroundAlpha: Float = 0.8f,
    val posX: Int = 0,
    val posY: Int = 100,
    val showFps: Boolean = true,
    val showTemp: Boolean = false,
    val showSocTemp: Boolean = false,
    val showCpuTemp: Boolean = false,
    val showGpuTemp: Boolean = false,
    val showCpuLoad: Boolean = false,
    val showGpuLoad: Boolean = false,
    val gravity: Int = Gravity.TOP or Gravity.START,
    val recordingPackages: Set<String> = emptySet(),
    val fpsProvider: FpsProvider = FpsProvider.SURFACE_FLINGER,
    val surfaceFlingerMethod: SurfaceFlingerMethod = SurfaceFlingerMethod.LATENCY,
    val showBatteryPower: Boolean = false,
    val showBatteryCurrent: Boolean = true,
    val showRam: Boolean = false,
    val showAvailableRam: Boolean = true,
    val showUsedRam: Boolean = true,
    val showSwap: Boolean = false,
    val ramUnit: RamUnit = RamUnit.GB,
    val cpuName: String = "",
    val gpuName: String = "",
    val socName: String = ""
) {
    companion object {
        const val AUTO_COLOR = 0 // Sentinel value for automatic coloring

        private const val PREFS_NAME = "overlay_settings_prefs"
        private const val KEY_COLOR = "color"
        private const val KEY_TEXT_SIZE = "text_size"
        private const val KEY_ALPHA = "alpha"
        private const val KEY_BACKGROUND_ALPHA = "background_alpha"
        private const val KEY_POS_X = "pos_x"
        private const val KEY_POS_Y = "pos_y"
        private const val KEY_SHOW_FPS = "show_fps"
        private const val KEY_SHOW_TEMP = "show_temp"
        private const val KEY_SHOW_SOC_TEMP = "show_soc_temp"
        private const val KEY_SHOW_CPU_TEMP = "show_cpu_temp"
        private const val KEY_SHOW_GPU_TEMP = "show_gpu_temp"
        private const val KEY_SHOW_CPU_LOAD = "show_cpu_load"
        private const val KEY_SHOW_GPU_LOAD = "show_gpu_load"
        private const val KEY_GRAVITY = "gravity"
        private const val KEY_RECORDING_PACKAGES = "recording_packages"
        private const val KEY_FPS_PROVIDER = "fps_provider"
        private const val KEY_SURFACE_FLINGER_METHOD = "surface_flinger_method"
        private const val KEY_SHOW_BATTERY_POWER = "show_battery_power"
        private const val KEY_SHOW_BATTERY_CURRENT = "show_battery_current"
        private const val KEY_SHOW_RAM = "show_ram"
        private const val KEY_SHOW_AVAILABLE_RAM = "show_available_ram"
        private const val KEY_SHOW_USED_RAM = "show_used_ram"
        private const val KEY_SHOW_SWAP = "show_swap"
        private const val KEY_RAM_UNIT = "ram_unit"
        private const val KEY_CPU_NAME = "cpu_name"
        private const val KEY_GPU_NAME = "gpu_name"
        private const val KEY_SOC_NAME = "soc_name"

        fun load(context: Context): OverlaySettings {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val defaultSettings = OverlaySettings()
            return OverlaySettings(
                color = prefs.getInt(KEY_COLOR, defaultSettings.color),
                textSizeSp = prefs.getFloat(KEY_TEXT_SIZE, defaultSettings.textSizeSp),
                alpha = prefs.getFloat(KEY_ALPHA, defaultSettings.alpha),
                backgroundAlpha = prefs.getFloat(KEY_BACKGROUND_ALPHA, defaultSettings.backgroundAlpha),
                posX = prefs.getInt(KEY_POS_X, defaultSettings.posX),
                posY = prefs.getInt(KEY_POS_Y, defaultSettings.posY),
                showFps = prefs.getBoolean(KEY_SHOW_FPS, defaultSettings.showFps),
                showTemp = prefs.getBoolean(KEY_SHOW_TEMP, defaultSettings.showTemp),
                showSocTemp = prefs.getBoolean(KEY_SHOW_SOC_TEMP, defaultSettings.showSocTemp),
                showCpuTemp = prefs.getBoolean(KEY_SHOW_CPU_TEMP, defaultSettings.showCpuTemp),
                showGpuTemp = prefs.getBoolean(KEY_SHOW_GPU_TEMP, defaultSettings.showGpuTemp),
                showCpuLoad = prefs.getBoolean(KEY_SHOW_CPU_LOAD, defaultSettings.showCpuLoad),
                showGpuLoad = prefs.getBoolean(KEY_SHOW_GPU_LOAD, defaultSettings.showGpuLoad),
                gravity = prefs.getInt(KEY_GRAVITY, defaultSettings.gravity),
                recordingPackages = prefs.getStringSet(KEY_RECORDING_PACKAGES, defaultSettings.recordingPackages) ?: emptySet(),
                fpsProvider = FpsProvider.fromString(prefs.getString(KEY_FPS_PROVIDER, defaultSettings.fpsProvider.name)),
                surfaceFlingerMethod = SurfaceFlingerMethod.fromString(prefs.getString(KEY_SURFACE_FLINGER_METHOD, defaultSettings.surfaceFlingerMethod.name)),
                showBatteryPower = prefs.getBoolean(KEY_SHOW_BATTERY_POWER, defaultSettings.showBatteryPower),
                showBatteryCurrent = prefs.getBoolean(KEY_SHOW_BATTERY_CURRENT, defaultSettings.showBatteryCurrent),
                showRam = prefs.getBoolean(KEY_SHOW_RAM, defaultSettings.showRam),
                showAvailableRam = prefs.getBoolean(KEY_SHOW_AVAILABLE_RAM, defaultSettings.showAvailableRam),
                showUsedRam = prefs.getBoolean(KEY_SHOW_USED_RAM, defaultSettings.showUsedRam),
                showSwap = prefs.getBoolean(KEY_SHOW_SWAP, defaultSettings.showSwap),
                ramUnit = RamUnit.fromString(prefs.getString(KEY_RAM_UNIT, defaultSettings.ramUnit.name)),
                cpuName = prefs.getString(KEY_CPU_NAME, defaultSettings.cpuName) ?: "",
                gpuName = prefs.getString(KEY_GPU_NAME, defaultSettings.gpuName) ?: "",
                socName = prefs.getString(KEY_SOC_NAME, defaultSettings.socName) ?: ""
            )
        }

        fun save(context: Context, settings: OverlaySettings) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
                putInt(KEY_COLOR, settings.color)
                putFloat(KEY_TEXT_SIZE, settings.textSizeSp)
                putFloat(KEY_ALPHA, settings.alpha)
                putFloat(KEY_BACKGROUND_ALPHA, settings.backgroundAlpha)
                putInt(KEY_POS_X, settings.posX)
                putInt(KEY_POS_Y, settings.posY)
                putBoolean(KEY_SHOW_FPS, settings.showFps)
                putBoolean(KEY_SHOW_TEMP, settings.showTemp)
                putBoolean(KEY_SHOW_SOC_TEMP, settings.showSocTemp)
                putBoolean(KEY_SHOW_CPU_TEMP, settings.showCpuTemp)
                putBoolean(KEY_SHOW_GPU_TEMP, settings.showGpuTemp)
                putBoolean(KEY_SHOW_CPU_LOAD, settings.showCpuLoad)
                putBoolean(KEY_SHOW_GPU_LOAD, settings.showGpuLoad)
                putInt(KEY_GRAVITY, settings.gravity)
                putStringSet(KEY_RECORDING_PACKAGES, settings.recordingPackages)
                putString(KEY_FPS_PROVIDER, settings.fpsProvider.name)
                putString(KEY_SURFACE_FLINGER_METHOD, settings.surfaceFlingerMethod.name)
                putBoolean(KEY_SHOW_BATTERY_POWER, settings.showBatteryPower)
                putBoolean(KEY_SHOW_BATTERY_CURRENT, settings.showBatteryCurrent)
                putBoolean(KEY_SHOW_RAM, settings.showRam)
                putBoolean(KEY_SHOW_AVAILABLE_RAM, settings.showAvailableRam)
                putBoolean(KEY_SHOW_USED_RAM, settings.showUsedRam)
                putBoolean(KEY_SHOW_SWAP, settings.showSwap)
                putString(KEY_RAM_UNIT, settings.ramUnit.name)
                putString(KEY_CPU_NAME, settings.cpuName)
                putString(KEY_GPU_NAME, settings.gpuName)
                putString(KEY_SOC_NAME, settings.socName)
                apply()
            }
        }
    }
}

class FpsViewModel(
    private val packageManager: PackageManager,
    private val context: Context
) : ViewModel() {

    private val shizukuHelper = ShizukuHelper()

    val shizukuAvailable: StateFlow<Boolean> = shizukuHelper.shizukuAvailable
    val shizukuPermissionGranted: StateFlow<Boolean> = shizukuHelper.shizukuPermissionGranted

    private val _overlayPermissionGranted = MutableStateFlow(false)
    val overlayPermissionGranted: StateFlow<Boolean> = _overlayPermissionGranted.asStateFlow()

    private val _isOverlayRunning = MutableStateFlow(FpsOverlayService.isRunning)
    val isOverlayRunning: StateFlow<Boolean> = _isOverlayRunning.asStateFlow()

    private val _settings = MutableStateFlow(OverlaySettings.load(context))
    val settings: StateFlow<OverlaySettings> = _settings.asStateFlow()

    private val _themeSettings = MutableStateFlow(AppThemeSettings.load(context))
    val themeSettings: StateFlow<AppThemeSettings> = _themeSettings.asStateFlow()

    private val _statusMessage = MutableStateFlow("")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _sessions = MutableStateFlow<List<FpsSessionRecord>>(emptyList())
    val sessions: StateFlow<List<FpsSessionRecord>> = _sessions.asStateFlow()

    data class AppInfo(
        val packageName: String,
        val appName: String,
        val isSystemApp: Boolean = false
    )

    private val _installedApps = MutableStateFlow<List<AppInfo>>(emptyList())
    val installedApps: StateFlow<List<AppInfo>> = _installedApps.asStateFlow()

    private val _isLoadingApps = MutableStateFlow(false)
    val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

    init {
        shizukuHelper.updateAvailability(packageManager)
        refreshSessions()
    }

    fun refreshStatus() {
        _isOverlayRunning.value = FpsOverlayService.isRunning
        shizukuHelper.updateAvailability(packageManager)
        _settings.value = OverlaySettings.load(context)
        _themeSettings.value = AppThemeSettings.load(context)
        checkOverlayPermission(context)
        refreshSessions()
    }

    fun refreshSessions() {
        _sessions.value = FpsRecordingManager.getSessions(context)
    }

    fun checkOverlayPermission(context: Context): Boolean {
        val granted = Settings.canDrawOverlays(context)
        _overlayPermissionGranted.value = granted
        return granted
    }

    /**
     * Grant SYSTEM_ALERT_WINDOW via Shizuku (appops set <pkg> SYSTEM_ALERT_WINDOW allow)
     */
    @Suppress("DEPRECATION")
    fun grantOverlayViaShizuku(context: Context) {
        if (!shizukuHelper.shizukuAvailable.value || !shizukuHelper.shizukuPermissionGranted.value) {
            _statusMessage.value = context.getString(R.string.shizuku_not_ready)
            return
        }
        viewModelScope.launch {
            try {
                val pkg = context.packageName
                val process = Shizuku.newProcess(
                    arrayOf("appops", "set", pkg, "SYSTEM_ALERT_WINDOW", "allow"),
                    null, null
                )
                val exit = process.waitFor()
                if (exit == 0) {
                    _overlayPermissionGranted.value = Settings.canDrawOverlays(context)
                    _statusMessage.value = if (_overlayPermissionGranted.value)
                        context.getString(R.string.overlay_permission_granted)
                    else
                        context.getString(R.string.overlay_granted_recheck_failed)
                } else {
                    _statusMessage.value = context.getString(R.string.shell_command_failed, exit)
                }
            } catch (e: Exception) {
                _statusMessage.value = context.getString(R.string.shizuku_error, e.message)
            }
        }
    }

    fun loadInstalledApps() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _isLoadingApps.value = true
            try {
                kotlinx.coroutines.delay(450)
                val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    packageManager.queryIntentActivities(
                        mainIntent,
                        PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                    )
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL)
                }

                val apps = resolveInfos
                    .filter { it.activityInfo.packageName != context.packageName }
                    .map {
                        val isSys = (it.activityInfo.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                        AppInfo(
                            packageName = it.activityInfo.packageName,
                            appName = it.loadLabel(packageManager).toString(),
                            isSystemApp = isSys
                        )
                    }
                    .distinctBy { it.packageName }
                    .sortedWith(compareBy({ it.isSystemApp }, { it.appName.lowercase() }))
                _installedApps.value = apps
            } catch (_: Exception) {
                // Ignore failure querying launcher activities
            } finally {
                _isLoadingApps.value = false
            }
        }
    }

    fun setRecordingPackage(pkg: String, enable: Boolean) {
        val current = _settings.value
        val updatedSet = current.recordingPackages.toMutableSet()
        if (enable) {
            updatedSet.add(pkg)
        } else {
            updatedSet.remove(pkg)
        }
        updateSettings(current.copy(recordingPackages = updatedSet))
    }

    fun deleteSession(sessionId: String) {
        FpsRecordingManager.deleteSession(context, sessionId)
        refreshSessions()
    }

    fun clearAllSessions() {
        FpsRecordingManager.clearAllSessions(context)
        refreshSessions()
    }

    fun requestShizukuPermission() = shizukuHelper.requestPermission()
    fun checkShizukuStatus() = shizukuHelper.updateAvailability(packageManager)

    fun updateSettings(new: OverlaySettings) {
        _settings.value = new
        OverlaySettings.save(context, new)
    }

    fun updateThemeSettings(newSettings: AppThemeSettings) {
        _themeSettings.value = newSettings
        AppThemeSettings.save(context, newSettings)
    }

    fun setOverlayRunning(running: Boolean) {
        _isOverlayRunning.value = running
    }

    fun clearStatus() { _statusMessage.value = "" }

    override fun onCleared() {
        super.onCleared()
        shizukuHelper.onDestroy()
    }

    class Factory(
        private val pm: PackageManager,
        private val context: Context
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            FpsViewModel(pm, context.applicationContext) as T
    }
}
