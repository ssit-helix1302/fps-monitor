package com.fpsmonitor.app.overlay

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.BatteryManager
import android.os.IBinder
import android.text.Layout
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.text.style.ReplacementSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import androidx.core.app.NotificationCompat
import android.content.pm.PackageManager
import com.fpsmonitor.app.MainActivity
import com.fpsmonitor.app.R
import com.fpsmonitor.app.model.FpsProvider
import com.fpsmonitor.app.model.RamUnit
import com.fpsmonitor.app.model.SurfaceFlingerMethod
import com.fpsmonitor.app.recording.FpsRecordingManager
import com.fpsmonitor.app.viewmodel.OverlaySettings
import kotlinx.coroutines.*
import rikka.shizuku.Shizuku
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Lightweight foreground service that draws an FPS counter overlay,
 * with Quick Settings Tile integration and notification controls.
 */
class FpsOverlayService : Service() {

    companion object {
        const val CHANNEL_ID = "fps_overlay_channel"
        private const val NOTIF_ID = 1
        const val EXTRA_SETTINGS = "overlay_settings"

        const val ACTION_STOP = "STOP"
        const val ACTION_TOGGLE_VISIBILITY = "TOGGLE_VISIBILITY"

        // Intent extras for settings
        const val EXTRA_COLOR = "color"
        const val EXTRA_SIZE = "size"
        const val EXTRA_ALPHA = "alpha"
        const val EXTRA_BACKGROUND_ALPHA = "background_alpha"
        const val EXTRA_POSITION_X = "pos_x"
        const val EXTRA_POSITION_Y = "pos_y"
        const val EXTRA_SHOW_FPS = "show_fps"
        const val EXTRA_SHOW_TEMP = "show_temp"
        const val EXTRA_SHOW_SOC_TEMP = "show_soc_temp"
        const val EXTRA_SHOW_CPU_TEMP = "show_cpu_temp"
        const val EXTRA_SHOW_GPU_TEMP = "show_gpu_temp"
        const val EXTRA_SHOW_CPU_LOAD = "show_cpu_load"
        const val EXTRA_SHOW_GPU_LOAD = "show_gpu_load"
        const val EXTRA_GRAVITY = "gravity"
        const val EXTRA_FPS_PROVIDER = "fps_provider"
        const val EXTRA_SURFACE_FLINGER_METHOD = "surface_flinger_method"
        const val EXTRA_SHOW_BATTERY_POWER = "show_battery_power"
        const val EXTRA_SHOW_BATTERY_CURRENT = "show_battery_current"
        const val EXTRA_SHOW_RAM = "show_ram"
        const val EXTRA_SHOW_AVAILABLE_RAM = "show_available_ram"
        const val EXTRA_SHOW_USED_RAM = "show_used_ram"
        const val EXTRA_SHOW_SWAP = "show_swap"
        const val EXTRA_RAM_UNIT = "ram_unit"
        const val EXTRA_CPU_NAME = "cpu_name"
        const val EXTRA_GPU_NAME = "gpu_name"
        const val EXTRA_SOC_NAME = "soc_name"

        @Volatile
        var instance: FpsOverlayService? = null
        var isRunning = false

        fun stop(context: Context) {
            isRunning = false
            val currentInstance = instance
            if (currentInstance != null) {
                currentInstance.stopSelf()
            } else {
                try {
                    context.stopService(Intent(context, FpsOverlayService::class.java))
                } catch (e: Exception) {
                    // Ignore
                }
            }
        }
    }

    private lateinit var windowManager: WindowManager
    private lateinit var overlayView: TextView
    private lateinit var layoutParams: WindowManager.LayoutParams
    private var lastDetectedPackage: String? = null
    private var lastUseNextLine: Boolean? = null

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var currentFps = -1
    private var isOverlayVisible = true

    // SurfaceFlinger privileged monitor via Shizuku
    private var surfaceFlingerFpsMonitor: SurfaceFlingerFpsMonitor? = null

    // Settings (with defaults)
    private var textColor = OverlaySettings.AUTO_COLOR
    private var textSizeSp = 14f
    private var overlayAlpha = 1.0f
    private var backgroundAlpha = 0.8f
    private var posX = 0
    private var posY = 100
    private var showFps = true
    private var showTemp = false
    private var showSocTemp = false
    private var showCpuTemp = false
    private var showGpuTemp = false
    private var showCpuLoad = false
    private var showGpuLoad = false
    private var overlayGravity = Gravity.TOP or Gravity.START
    private var fpsProvider = FpsProvider.SURFACE_FLINGER
    private var surfaceFlingerMethod = SurfaceFlingerMethod.LATENCY
    private var showBatteryPower = false
    private var showBatteryCurrent = true
    private var showRam = false
    private var showAvailableRam = true
    private var showUsedRam = true
    private var showSwap = false
    private var ramUnit = RamUnit.GB
    private var cpuName = ""
    private var gpuName = ""
    private var socName = ""

    data class RamSample(
        val availBytes: Long = 0L,
        val usedBytes: Long = 0L,
        val totalBytes: Long = 0L,
        val availPercent: Int = 0,
        val usedPercent: Int = 0
    )
    private var lastRamSample = RamSample()

    data class SwapSample(
        val totalBytes: Long = 0L,
        val freeBytes: Long = 0L,
        val usedBytes: Long = 0L,
        val usedPercent: Int = 0
    )
    private var lastSwapSample = SwapSample()
    private var ramMonitorJob: Job? = null
    private var noFpsTickerJob: Job? = null

    private var batteryMonitor: BatteryMonitor? = null
    private var socTemp: Float = 0f
    private var cpuTemp: Float = 0f
    private var gpuTemp: Float = 0f
    private var cpuLoad: Float = -1f
    private var gpuLoad: Float = -1f
    private var socThermalMonitor: SocThermalMonitor? = null
    private var cpuGpuLoadMonitor: CpuGpuLoadMonitor? = null

    private fun getAppNameForPackage(pkg: String): String {
        return try {
            val appInfo = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            pkg
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        isRunning = true
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        batteryMonitor = BatteryMonitor(this).apply { start() }

        // Load initial settings from SharedPreferences
        val saved = OverlaySettings.load(this)
        textColor = saved.color
        textSizeSp = saved.textSizeSp
        overlayAlpha = saved.alpha
        backgroundAlpha = saved.backgroundAlpha
        posX = saved.posX
        posY = saved.posY
        showFps = saved.showFps
        showTemp = saved.showTemp
        showSocTemp = saved.showSocTemp
        showCpuTemp = saved.showCpuTemp
        showGpuTemp = saved.showGpuTemp
        showCpuLoad = saved.showCpuLoad
        showGpuLoad = saved.showGpuLoad
        overlayGravity = saved.gravity
        fpsProvider = saved.fpsProvider
        surfaceFlingerMethod = saved.surfaceFlingerMethod
        showBatteryPower = saved.showBatteryPower
        showBatteryCurrent = saved.showBatteryCurrent
        showRam = saved.showRam
        showAvailableRam = saved.showAvailableRam
        showUsedRam = saved.showUsedRam
        showSwap = saved.showSwap
        ramUnit = saved.ramUnit
        cpuName = saved.cpuName
        gpuName = saved.gpuName
        socName = saved.socName

        if (showRam) {
            lastRamSample = sampleRamUsage()
            if (showSwap) {
                lastSwapSample = sampleSwapUsage()
            }
        }
        updateRamMonitoring()
        updateSocThermalMonitoring()
        updateDeviceLoadMonitoring()

        FpsTileService.updateTile(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stop(this)
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_VISIBILITY -> {
                toggleOverlayVisibility()
                return START_STICKY
            }
        }

        intent?.let { applySettings(it) }

        if (!::overlayView.isInitialized) {
            startForeground(NOTIF_ID, buildNotification())
            createOverlayView()
            startMeasuring()
        } else {
            if (showFps && surfaceFlingerFpsMonitor == null && isPrivilegedAvailable()) {
                switchMeasuringProvider()
            }
            updateOverlayAppearance()
        }

        FpsTileService.updateTile(this)

        return START_STICKY
    }

    private fun toggleOverlayVisibility() {
        isOverlayVisible = !isOverlayVisible
        if (::overlayView.isInitialized) {
            overlayView.visibility = if (isOverlayVisible) View.VISIBLE else View.GONE
        }

        val notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIF_ID, buildNotification())
    }

    private fun applySettings(intent: Intent) {
        if (intent.hasExtra(EXTRA_COLOR)) {
            textColor = intent.getIntExtra(EXTRA_COLOR, textColor)
        }
        if (intent.hasExtra(EXTRA_SIZE)) {
            textSizeSp = intent.getFloatExtra(EXTRA_SIZE, textSizeSp)
        }
        if (intent.hasExtra(EXTRA_ALPHA)) {
            overlayAlpha = intent.getFloatExtra(EXTRA_ALPHA, overlayAlpha)
        }
        if (intent.hasExtra(EXTRA_BACKGROUND_ALPHA)) {
            backgroundAlpha = intent.getFloatExtra(EXTRA_BACKGROUND_ALPHA, backgroundAlpha)
        }
        if (intent.hasExtra(EXTRA_POSITION_X)) {
            posX = intent.getIntExtra(EXTRA_POSITION_X, posX)
        }
        if (intent.hasExtra(EXTRA_POSITION_Y)) {
            posY = intent.getIntExtra(EXTRA_POSITION_Y, posY)
        }
        if (intent.hasExtra(EXTRA_SHOW_FPS)) {
            val newShowFps = intent.getBooleanExtra(EXTRA_SHOW_FPS, showFps)
            if (newShowFps != showFps) {
                showFps = newShowFps
                if (isRunning) {
                    switchMeasuringProvider()
                }
            }
        }
        if (intent.hasExtra(EXTRA_SHOW_TEMP)) {
            showTemp = intent.getBooleanExtra(EXTRA_SHOW_TEMP, showTemp)
        }
        if (intent.hasExtra(EXTRA_SHOW_SOC_TEMP)) {
            val newShowSoc = intent.getBooleanExtra(EXTRA_SHOW_SOC_TEMP, showSocTemp)
            if (newShowSoc != showSocTemp) {
                showSocTemp = newShowSoc
                updateSocThermalMonitoring()
            }
        }
        if (intent.hasExtra(EXTRA_SHOW_CPU_TEMP)) {
            val newShowCpu = intent.getBooleanExtra(EXTRA_SHOW_CPU_TEMP, showCpuTemp)
            if (newShowCpu != showCpuTemp) {
                showCpuTemp = newShowCpu
                updateSocThermalMonitoring()
            }
        }
        if (intent.hasExtra(EXTRA_SHOW_GPU_TEMP)) {
            val newShowGpu = intent.getBooleanExtra(EXTRA_SHOW_GPU_TEMP, showGpuTemp)
            if (newShowGpu != showGpuTemp) {
                showGpuTemp = newShowGpu
                updateSocThermalMonitoring()
            }
        }
        if (intent.hasExtra(EXTRA_SHOW_CPU_LOAD)) {
            val newShowCpuLoad = intent.getBooleanExtra(EXTRA_SHOW_CPU_LOAD, showCpuLoad)
            if (newShowCpuLoad != showCpuLoad) {
                showCpuLoad = newShowCpuLoad
                updateDeviceLoadMonitoring()
            }
        }
        if (intent.hasExtra(EXTRA_SHOW_GPU_LOAD)) {
            val newShowGpuLoad = intent.getBooleanExtra(EXTRA_SHOW_GPU_LOAD, showGpuLoad)
            if (newShowGpuLoad != showGpuLoad) {
                showGpuLoad = newShowGpuLoad
                updateDeviceLoadMonitoring()
            }
        }
        if (intent.hasExtra(EXTRA_GRAVITY)) {
            overlayGravity = intent.getIntExtra(EXTRA_GRAVITY, overlayGravity)
        }
        if (intent.hasExtra(EXTRA_FPS_PROVIDER)) {
            val providerName = intent.getStringExtra(EXTRA_FPS_PROVIDER)
            val newProvider = FpsProvider.fromString(providerName)
            if (newProvider != fpsProvider) {
                fpsProvider = newProvider
                if (isRunning) {
                    switchMeasuringProvider()
                }
            }
        }
        if (intent.hasExtra(EXTRA_SURFACE_FLINGER_METHOD)) {
            val methodName = intent.getStringExtra(EXTRA_SURFACE_FLINGER_METHOD)
            val newMethod = SurfaceFlingerMethod.fromString(methodName)
            if (newMethod != surfaceFlingerMethod) {
                surfaceFlingerMethod = newMethod
                surfaceFlingerFpsMonitor?.setMethod(newMethod)
            }
        }
        if (intent.hasExtra(EXTRA_SHOW_BATTERY_POWER)) {
            showBatteryPower = intent.getBooleanExtra(EXTRA_SHOW_BATTERY_POWER, showBatteryPower)
        }
        if (intent.hasExtra(EXTRA_SHOW_BATTERY_CURRENT)) {
            showBatteryCurrent = intent.getBooleanExtra(EXTRA_SHOW_BATTERY_CURRENT, showBatteryCurrent)
        }
        if (intent.hasExtra(EXTRA_SHOW_RAM)) {
            val newShowRam = intent.getBooleanExtra(EXTRA_SHOW_RAM, showRam)
            if (newShowRam != showRam) {
                showRam = newShowRam
                if (showRam && lastRamSample.totalBytes == 0L) {
                    lastRamSample = sampleRamUsage()
                }
                updateRamMonitoring()
            }
        }
        if (intent.hasExtra(EXTRA_SHOW_AVAILABLE_RAM)) {
            showAvailableRam = intent.getBooleanExtra(EXTRA_SHOW_AVAILABLE_RAM, showAvailableRam)
        }
        if (intent.hasExtra(EXTRA_SHOW_USED_RAM)) {
            showUsedRam = intent.getBooleanExtra(EXTRA_SHOW_USED_RAM, showUsedRam)
        }
        if (intent.hasExtra(EXTRA_SHOW_SWAP)) {
            val newShowSwap = intent.getBooleanExtra(EXTRA_SHOW_SWAP, showSwap)
            if (newShowSwap != showSwap) {
                showSwap = newShowSwap
                if (showSwap && lastSwapSample.totalBytes == 0L) {
                    lastSwapSample = sampleSwapUsage()
                }
                updateRamMonitoring()
            }
        }
        if (intent.hasExtra(EXTRA_RAM_UNIT)) {
            val unitStr = intent.getStringExtra(EXTRA_RAM_UNIT)
            ramUnit = RamUnit.fromString(unitStr)
        }
        if (intent.hasExtra(EXTRA_CPU_NAME)) {
            cpuName = intent.getStringExtra(EXTRA_CPU_NAME) ?: ""
        }
        if (intent.hasExtra(EXTRA_GPU_NAME)) {
            gpuName = intent.getStringExtra(EXTRA_GPU_NAME) ?: ""
        }
        if (intent.hasExtra(EXTRA_SOC_NAME)) {
            socName = intent.getStringExtra(EXTRA_SOC_NAME) ?: ""
        }
    }

    private fun createOverlayBackgroundDrawable(isMultiLine: Boolean): GradientDrawable {
        val bgAlphaInt = (backgroundAlpha.coerceIn(0f, 1f) * 255).toInt()
        val strokeAlphaInt = (backgroundAlpha.coerceIn(0.2f, 1f) * 128).roundToInt()
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = if (isMultiLine) 12f else 10f
            setColor(Color.argb(bgAlphaInt, 30, 36, 46))
            setStroke(2, Color.argb(strokeAlphaInt, 142, 197, 236))
        }
    }

    private fun updateOverlayAppearance() {
        if (::overlayView.isInitialized) {
            overlayView.post {
                overlayView.textSize = textSizeSp
                overlayView.typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
                overlayView.gravity = Gravity.CENTER
                overlayView.setSingleLine(false)
                overlayView.maxLines = Int.MAX_VALUE
                val isMulti = lastUseNextLine == true
                overlayView.background = createOverlayBackgroundDrawable(isMulti)
                if (isMulti) {
                    overlayView.setPadding(24, 12, 24, 12)
                } else {
                    overlayView.setPadding(20, 8, 20, 8)
                }
                overlayView.alpha = 1.0f
                val shadowAlpha = (255 * overlayAlpha.coerceIn(0.1f, 1.0f)).roundToInt()
                overlayView.setShadowLayer(2f, 0f, 0f, Color.argb(shadowAlpha, 0, 0, 0))
                
                layoutParams.gravity = overlayGravity
                layoutParams.x = posX
                layoutParams.y = posY
                windowManager.updateViewLayout(overlayView, layoutParams)
                
                updateOverlayText()
            }
        }
    }

    private fun createOverlayView() {
        layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = overlayGravity
            x = posX
            y = posY
        }

        overlayView = OverlayTextView(this).apply {
            background = createOverlayBackgroundDrawable(false)
            textSize = textSizeSp
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            alpha = 1.0f
            gravity = Gravity.CENTER
            setLineSpacing(4f, 1f)
            setSingleLine(false)
            maxLines = Int.MAX_VALUE
            setPadding(20, 8, 20, 8)
            val shadowAlpha = (255 * overlayAlpha.coerceIn(0.1f, 1.0f)).roundToInt()
            setShadowLayer(2f, 0f, 0f, Color.argb(shadowAlpha, 0, 0, 0))
            setOnTouchListener(DragTouchListener())
        }

        windowManager.addView(overlayView, layoutParams)
        updateOverlayText()
    }

    private fun updateOverlayText() {
        if (!::overlayView.isInitialized) return
        val fps = currentFps
        val fpsValueColor = if (textColor == OverlaySettings.AUTO_COLOR) {
            when {
                fps >= 60 -> Color.rgb(142, 216, 184)
                fps >= 45 -> Color.rgb(142, 197, 236)
                fps >= 30 -> Color.rgb(232, 192, 125)
                fps > 0 -> Color.rgb(230, 161, 170)
                fps == 0 -> Color.rgb(142, 216, 184)
                else -> Color.rgb(230, 161, 170)
            }
        } else {
            textColor
        }

        val labelColor = Color.parseColor("#8EC5EC")
        val valueColor = Color.parseColor("#EDF1F7")

        val batteryTemp = batteryMonitor?.getTemperature() ?: 0f

        val hasCpu = showCpuTemp
        val hasGpu = showGpuTemp
        val hasCpuLoad = showCpuLoad
        val hasGpuLoad = showGpuLoad
        val hasSoc = showSocTemp
        val hasBatt = showTemp
        val hasBattPower = showBatteryPower
        val hasRam = showRam && (showAvailableRam || showUsedRam)
        val hasSwap = showRam && showSwap

        val cpuLabel = cpuName.trim().ifEmpty { "CPU" }
        val gpuLabel = gpuName.trim().ifEmpty { "GPU" }
        val socLabel = socName.trim().ifEmpty { "SOC" }

        val enabledMetricCount = (if (showFps) 1 else 0) +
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
        // Stack each sensor group vertically one after the other when multiple sensors are enabled
        val stackVertically = (enabledMetricCount > 3) ||
                (thermalGroupCount > 1 && (showFps || thermalGroupCount > 2)) ||
                hasRam || hasSwap
        val isMultiLine = stackVertically

        val ssb = SpannableStringBuilder()

        if (showFps) {
            val fpsText = if (fps >= 0 && isPrivilegedAvailable()) "$fps" else "--"
            ssb.append("FPS ", labelColor, StyleSpan(Typeface.BOLD))
            ssb.append(fpsText, fpsValueColor, StyleSpan(Typeface.BOLD))
        }

        // Silicon and battery thermals
        if (hasThermals) {
            var isFirstThermalOnLine = if (showFps) {
                if (stackVertically) {
                    ssb.append("\n")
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
                        ssb.append("\n")
                    } else {
                        ssb.append("  |  ", Color.GRAY)
                    }
                }
                ssb.append("$tag ", labelColor, StyleSpan(Typeface.BOLD))
                ssb.append(value, valueColor, StyleSpan(Typeface.BOLD))
                isFirstThermalOnLine = false
            }

            if (hasCpu || hasCpuLoad) {
                val cpuDisplay = when {
                    hasCpu && hasCpuLoad -> {
                        val tempStr = if (cpuTemp > 0f) "${cpuTemp}°C" else "--°C"
                        val loadStr = if (cpuLoad >= 0f) "${cpuLoad.roundToInt()}%" else "--%"
                        "$tempStr $loadStr"
                    }
                    hasCpuLoad -> if (cpuLoad >= 0f) "${cpuLoad.roundToInt()}%" else "--%"
                    else -> if (cpuTemp > 0f) "${cpuTemp}°C" else "--°C"
                }
                appendThermal(cpuLabel, cpuDisplay)
            }
            if (hasGpu || hasGpuLoad) {
                val gpuDisplay = when {
                    hasGpu && hasGpuLoad -> {
                        val tempStr = if (gpuTemp > 0f) "${gpuTemp}°C" else "--°C"
                        val loadStr = if (gpuLoad >= 0f) "${gpuLoad.roundToInt()}%" else "--%"
                        "$tempStr $loadStr"
                    }
                    hasGpuLoad -> if (gpuLoad >= 0f) "${gpuLoad.roundToInt()}%" else "--%"
                    else -> if (gpuTemp > 0f) "${gpuTemp}°C" else "--°C"
                }
                appendThermal(gpuLabel, gpuDisplay)
            }
            if (hasSoc) {
                val socDisplay = if (socTemp > 0f) "${socTemp}°C" else "--°C"
                appendThermal(socLabel, socDisplay)
            }
            val powerSuffix = if (hasBattPower) {
                val p = batteryMonitor?.getPowerText(showCurrent = showBatteryCurrent)
                if (p != null) " $p" else ""
            } else ""

            if (hasBatt) {
                val tempDisplay = if (batteryTemp > 0f) "${batteryTemp}°C" else "--°C"
                appendThermal("BATT", "$tempDisplay$powerSuffix")
            } else if (hasBattPower) {
                val p = batteryMonitor?.getPowerText(showCurrent = showBatteryCurrent) ?: "--W"
                appendThermal("BAT", p)
            }
        }

        // Memory usage
        if (hasRam) {
            if (ssb.isNotEmpty()) {
                ssb.append("\n")
            }

            val availStr = if (lastRamSample.totalBytes > 0L) {
                "${formatRamValue(lastRamSample.availBytes, ramUnit)} (${lastRamSample.availPercent}%)"
            } else {
                if (ramUnit == RamUnit.MB) "-- MB (--%)" else "-- GB (--%)"
            }

            val usedStr = if (lastRamSample.totalBytes > 0L) {
                "${formatRamValue(lastRamSample.usedBytes, ramUnit)} (${lastRamSample.usedPercent}%)"
            } else {
                if (ramUnit == RamUnit.MB) "-- MB (--%)" else "-- GB (--%)"
            }

            if (showAvailableRam && showUsedRam) {
                ssb.append("RAM: ", labelColor, StyleSpan(Typeface.BOLD))
                ssb.append(availStr, valueColor, StyleSpan(Typeface.BOLD))
                ssb.append("\n")
                val indentStart = ssb.length
                ssb.append(" ")
                val prefixWidth = overlayView.paint.measureText("RAM: ").toInt()
                ssb.setSpan(SpaceSpan(prefixWidth), indentStart, ssb.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                ssb.append(usedStr, valueColor, StyleSpan(Typeface.BOLD))
            } else if (showAvailableRam) {
                ssb.append("RAM: ", labelColor, StyleSpan(Typeface.BOLD))
                ssb.append(availStr, valueColor, StyleSpan(Typeface.BOLD))
            } else if (showUsedRam) {
                ssb.append("RAM: ", labelColor, StyleSpan(Typeface.BOLD))
                ssb.append(usedStr, valueColor, StyleSpan(Typeface.BOLD))
            }
        }

        // Swap usage
        if (hasSwap) {
            if (ssb.isNotEmpty()) {
                ssb.append("\n")
            }

            val swapStr = if (lastSwapSample.totalBytes > 0L) {
                "${formatRamValue(lastSwapSample.usedBytes, ramUnit)} (${lastSwapSample.usedPercent}%)"
            } else {
                if (ramUnit == RamUnit.MB) "0 MB (0%)" else "0.0 GB (0%)"
            }

            ssb.append("SWP: ", labelColor, StyleSpan(Typeface.BOLD))
            ssb.append(swapStr, valueColor, StyleSpan(Typeface.BOLD))
        }

        if (ssb.isEmpty()) {
            ssb.append("--", valueColor, StyleSpan(Typeface.BOLD))
        }

        overlayView.post {
            if (lastUseNextLine != isMultiLine) {
                lastUseNextLine = isMultiLine
                overlayView.background = createOverlayBackgroundDrawable(isMultiLine)
                if (isMultiLine) {
                    overlayView.setPadding(28, 12, 28, 12)
                } else {
                    overlayView.setPadding(24, 8, 24, 8)
                }
            }
            overlayView.text = ssb
        }
    }

    private fun applyTextAlpha(color: Int): Int {
        val factor = overlayAlpha.coerceIn(0.1f, 1.0f)
        val origAlpha = Color.alpha(color)
        val newAlpha = (origAlpha * factor).roundToInt().coerceIn(0, 255)
        return Color.argb(newAlpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun SpannableStringBuilder.append(text: String, color: Int, style: Any? = null): SpannableStringBuilder {
        val start = length
        append(text)
        setSpan(ForegroundColorSpan(applyTextAlpha(color)), start, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        style?.let { setSpan(it, start, length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE) }
        return this
    }

    private fun startMeasuring() {
        switchMeasuringProvider()
    }

    private fun startNoFpsTicker() {
        stopNoFpsTicker()
        noFpsTickerJob = serviceScope.launch(Dispatchers.Main) {
            while (isActive) {
                if (isOverlayVisible) {
                    updateOverlayText()
                }
                delay(1000L)
            }
        }
    }

    private fun stopNoFpsTicker() {
        noFpsTickerJob?.cancel()
        noFpsTickerJob = null
    }

    private fun switchMeasuringProvider() {
        if (!showFps) {
            stopSurfaceFlingerMeasuring()
            currentFps = -1
            startNoFpsTicker()
            if (isOverlayVisible) {
                updateOverlayText()
            }
            return
        }

        if (isPrivilegedAvailable()) {
            stopNoFpsTicker()
            startSurfaceFlingerMeasuring()
        } else {
            android.util.Log.w("FpsOverlayService", "Shizuku not ready for SurfaceFlinger FPS monitoring")
            stopSurfaceFlingerMeasuring()
            currentFps = -1
            startNoFpsTicker()
            if (isOverlayVisible) {
                updateOverlayText()
            }
        }
    }

    private fun isPrivilegedAvailable(): Boolean {
        return try {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
    }

    private fun startSurfaceFlingerMeasuring() {
        if (surfaceFlingerFpsMonitor == null) {
            surfaceFlingerFpsMonitor = SurfaceFlingerFpsMonitor(
                method = surfaceFlingerMethod,
                useRoot = false,
                onFpsUpdate = { fps, _, _, _, fgPkg ->
                    currentFps = fps
                    if (isOverlayVisible) {
                        updateOverlayText()
                    }

                    // Feed sample into session recorder
                    val activePkg = fgPkg
                    if (activePkg != null && activePkg != packageName) {
                        lastDetectedPackage = activePkg
                    }
                    val samplePkg = activePkg ?: lastDetectedPackage ?: FpsRecordingManager.getActivePackage()
                    val appName = samplePkg?.let { getAppNameForPackage(it) }
                    val batTemp = batteryMonitor?.getTemperature() ?: 0f
                    val batWatts = batteryMonitor?.getPowerWatts() ?: 0f
                    FpsRecordingManager.onFpsSample(
                        this@FpsOverlayService,
                        samplePkg,
                        currentFps,
                        appName,
                        batTemp,
                        batWatts,
                        cpuTemp = cpuTemp,
                        gpuTemp = gpuTemp
                    )
                },
                onFallbackNeeded = {
                    android.util.Log.w("FpsOverlayService", "Shizuku unavailable; stopping SurfaceFlinger FPS collector")
                    stopSurfaceFlingerMeasuring()
                    currentFps = -1
                    startNoFpsTicker()
                    if (isOverlayVisible) {
                        updateOverlayText()
                    }
                }
            )
        } else {
            surfaceFlingerFpsMonitor?.setMethod(surfaceFlingerMethod)
        }
        surfaceFlingerFpsMonitor?.start()
    }

    private fun stopSurfaceFlingerMeasuring() {
        surfaceFlingerFpsMonitor?.stop()
        surfaceFlingerFpsMonitor = null
    }

    private fun updateSocThermalMonitoring() {
        val anyShizukuTempNeeded = showSocTemp || showCpuTemp || showGpuTemp || FpsRecordingManager.isRecordingActive()
        if (anyShizukuTempNeeded) {
            if (socThermalMonitor == null) {
                socThermalMonitor = SocThermalMonitor(
                    useRoot = false,
                    onSnapshotUpdate = { snapshot ->
                        socTemp = snapshot.soc ?: 0f
                        cpuTemp = snapshot.cpu ?: 0f
                        gpuTemp = snapshot.gpu ?: 0f
                        if (isOverlayVisible) {
                            updateOverlayText()
                        }
                    },
                    onUnavailable = {
                        var changed = false
                        if (socTemp != 0f) { socTemp = 0f; changed = true }
                        if (cpuTemp != 0f) { cpuTemp = 0f; changed = true }
                        if (gpuTemp != 0f) { gpuTemp = 0f; changed = true }
                        if (changed && isOverlayVisible) {
                            updateOverlayText()
                        }
                    }
                )
            }
            socThermalMonitor?.start()
        } else {
            socThermalMonitor?.stop()
            socThermalMonitor = null
            socTemp = 0f
            cpuTemp = 0f
            gpuTemp = 0f
            if (isOverlayVisible) {
                updateOverlayText()
            }
        }
    }

    private fun updateDeviceLoadMonitoring() {
        val needed = showCpuLoad || showGpuLoad
        if (needed) {
            if (cpuGpuLoadMonitor == null) {
                cpuGpuLoadMonitor = CpuGpuLoadMonitor(
                    useRoot = false,
                    needCpu = { showCpuLoad },
                    needGpu = { showGpuLoad },
                    onSnapshotUpdate = { snapshot ->
                        cpuLoad = snapshot.cpuLoad ?: -1f
                        gpuLoad = snapshot.gpuLoad ?: -1f
                        if (isOverlayVisible) {
                            updateOverlayText()
                        }
                    },
                    onUnavailable = {
                        var changed = false
                        if (cpuLoad != -1f) { cpuLoad = -1f; changed = true }
                        if (gpuLoad != -1f) { gpuLoad = -1f; changed = true }
                        if (changed && isOverlayVisible) {
                            updateOverlayText()
                        }
                    }
                )
            }
            cpuGpuLoadMonitor?.start()
        } else {
            cpuGpuLoadMonitor?.stop()
            cpuGpuLoadMonitor = null
            cpuLoad = -1f
            gpuLoad = -1f
            if (isOverlayVisible) {
                updateOverlayText()
            }
        }
    }

    private fun formatRamValue(bytes: Long, unit: RamUnit): String {
        return when (unit) {
            RamUnit.GB -> {
                val gb = bytes.toFloat() / (1024f * 1024f * 1024f)
                val formatted = String.format(Locale.US, "%.1f", gb)
                if (formatted.endsWith(".0")) {
                    "${formatted.substringBefore(".0")} GB"
                } else {
                    "$formatted GB"
                }
            }
            RamUnit.MB -> {
                val mb = bytes / (1024L * 1024L)
                "$mb MB"
            }
        }
    }

    private fun sampleRamUsage(): RamSample {
        var totalBytes = 0L
        var availBytes = 0L

        // Read /proc/meminfo directly so numbers match across custom ROMs
        try {
            val file = java.io.File("/proc/meminfo")
            if (file.exists() && file.canRead()) {
                var memTotalKb = 0L
                var memAvailKb = 0L
                var memFreeKb = 0L
                var buffersKb = 0L
                var cachedKb = 0L

                file.useLines { lines ->
                    for (line in lines) {
                        if (line.startsWith("MemTotal:")) {
                            memTotalKb = parseMeminfoKb(line)
                        } else if (line.startsWith("MemAvailable:")) {
                            memAvailKb = parseMeminfoKb(line)
                        } else if (line.startsWith("MemFree:")) {
                            memFreeKb = parseMeminfoKb(line)
                        } else if (line.startsWith("Buffers:")) {
                            buffersKb = parseMeminfoKb(line)
                        } else if (line.startsWith("Cached:")) {
                            cachedKb = parseMeminfoKb(line)
                        }
                    }
                }

                if (memTotalKb > 0L) {
                    totalBytes = memTotalKb * 1024L
                    availBytes = if (memAvailKb > 0L) {
                        memAvailKb * 1024L
                    } else {
                        (memFreeKb + buffersKb + cachedKb) * 1024L
                    }
                }
            }
        } catch (_: Exception) {
        }

        // Fallback to ActivityManager.MemoryInfo if /proc/meminfo was unreadable
        if (totalBytes <= 0L) {
            try {
                val actManager = getSystemService(ACTIVITY_SERVICE) as? ActivityManager
                val memInfo = ActivityManager.MemoryInfo()
                actManager?.getMemoryInfo(memInfo)
                totalBytes = memInfo.totalMem
                availBytes = memInfo.availMem
            } catch (_: Exception) {
            }
        }

        if (totalBytes <= 0L) return RamSample()

        // Clamp available bytes in case a kernel reports bogus values
        availBytes = availBytes.coerceIn(0L, totalBytes)
        val usedBytes = (totalBytes - availBytes).coerceAtLeast(0L)

        val availPercent = ((availBytes.toDouble() / totalBytes.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        val usedPercent = ((usedBytes.toDouble() / totalBytes.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)

        return RamSample(availBytes, usedBytes, totalBytes, availPercent, usedPercent)
    }

    private fun sampleSwapUsage(): SwapSample {
        var totalKb = 0L
        var freeKb = 0L
        try {
            val file = java.io.File("/proc/meminfo")
            if (file.exists() && file.canRead()) {
                file.useLines { lines ->
                    for (line in lines) {
                        if (line.startsWith("SwapTotal:")) {
                            totalKb = parseMeminfoKb(line)
                        } else if (line.startsWith("SwapFree:")) {
                            freeKb = parseMeminfoKb(line)
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        val totalBytes = totalKb * 1024L
        val freeBytes = freeKb * 1024L
        val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
        val usedPercent = if (totalBytes > 0L) {
            ((usedBytes.toDouble() / totalBytes.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        } else 0

        return SwapSample(totalBytes, freeBytes, usedBytes, usedPercent)
    }

    private fun parseMeminfoKb(line: String): Long {
        val colonIdx = line.indexOf(':')
        if (colonIdx == -1) return 0L
        val kbStr = line.substring(colonIdx + 1).trimStart().substringBefore(' ').trim()
        return kbStr.toLongOrNull() ?: 0L
    }

    private fun updateRamMonitoring() {
        val needsMonitoring = showRam && (showAvailableRam || showUsedRam || showSwap)
        if (needsMonitoring) {
            if (ramMonitorJob == null || ramMonitorJob?.isActive != true) {
                ramMonitorJob = serviceScope.launch(Dispatchers.IO) {
                    while (isActive) {
                        val ramSample = if (showAvailableRam || showUsedRam) sampleRamUsage() else RamSample()
                        val swapSample = if (showSwap) sampleSwapUsage() else SwapSample()
                        withContext(Dispatchers.Main) {
                            lastRamSample = ramSample
                            lastSwapSample = swapSample
                            if (isOverlayVisible) {
                                updateOverlayText()
                            }
                        }
                        delay(2000L)
                    }
                }
            }
        } else {
            ramMonitorJob?.cancel()
            ramMonitorJob = null
            lastRamSample = RamSample()
            lastSwapSample = SwapSample()
            if (isOverlayVisible) {
                updateOverlayText()
            }
        }
    }

    private fun buildNotification(): Notification {
        val tapIntent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stopIntent = PendingIntent.getService(this, 1, Intent(this, FpsOverlayService::class.java).apply { action = ACTION_STOP }, PendingIntent.FLAG_IMMUTABLE)
        val toggleIntent = PendingIntent.getService(this, 2, Intent(this, FpsOverlayService::class.java).apply { action = ACTION_TOGGLE_VISIBILITY }, PendingIntent.FLAG_IMMUTABLE)

        val toggleLabel = if (isOverlayVisible) getString(R.string.notif_action_hide) else getString(R.string.notif_action_show)
        val statusText = if (isOverlayVisible) getString(R.string.notif_status_visible) else getString(R.string.notif_status_hidden)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusText)
            .setSmallIcon(R.mipmap.ic_launcher_foreground)
            .setContentIntent(tapIntent)
            .addAction(0, toggleLabel, toggleIntent)
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    private class SpaceSpan(private val widthPx: Int) : ReplacementSpan() {
        override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
            return widthPx
        }

        override fun draw(canvas: Canvas, text: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
            // Transparent spacer
        }
    }

    private inner class OverlayTextView(context: Context) : TextView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            val currentText = text
            if (!currentText.isNullOrEmpty()) {
                val desiredTextWidth = ceil(Layout.getDesiredWidth(currentText, paint)).toInt() +
                        compoundPaddingLeft + compoundPaddingRight
                if (desiredTextWidth > measuredWidth) {
                    val specSize = MeasureSpec.getSize(widthMeasureSpec)
                    val state = if (specSize in 1 until desiredTextWidth) {
                        MEASURED_STATE_TOO_SMALL
                    } else {
                        0
                    }
                    setMeasuredDimension(
                        resolveSizeAndState(desiredTextWidth, widthMeasureSpec, state),
                        measuredHeightAndState
                    )
                }
            }
        }
    }

    private inner class DragTouchListener : View.OnTouchListener {
        private var initX = 0
        private var initY = 0
        private var touchX = 0f
        private var touchY = 0f
        private var isDragging = false

        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = layoutParams.x
                    initY = layoutParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    isDragging = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        isDragging = true
                    }
                    if (isDragging) {
                        // Update internal position so manual drag is remembered
                        layoutParams.x = initX + dx
                        layoutParams.y = initY + dy
                        posX = layoutParams.x
                        posY = layoutParams.y
                        windowManager.updateViewLayout(overlayView, layoutParams)
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (isDragging) {
                        // Save the updated position to SharedPreferences
                        val saved = OverlaySettings.load(this@FpsOverlayService)
                        val updated = saved.copy(posX = posX, posY = posY)
                        OverlaySettings.save(this@FpsOverlayService, updated)
                    }
                    return true
                }
            }
            return false
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
        isRunning = false
        serviceScope.cancel()
        stopNoFpsTicker()
        stopSurfaceFlingerMeasuring()
        socThermalMonitor?.stop()
        socThermalMonitor = null
        cpuGpuLoadMonitor?.stop()
        cpuGpuLoadMonitor = null
        ramMonitorJob?.cancel()
        ramMonitorJob = null
        FpsRecordingManager.endCurrentSession(this)
        batteryMonitor?.stop()
        batteryMonitor = null
        if (::overlayView.isInitialized) {
            try {
                windowManager.removeView(overlayView)
            } catch (e: Exception) {
                // Ignore
            }
        }
        FpsTileService.updateTile(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
