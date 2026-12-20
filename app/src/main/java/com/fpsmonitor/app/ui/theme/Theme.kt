package com.fpsmonitor.app.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fpsmonitor.app.R

enum class AppThemeMode(val titleRes: Int) {
    SYSTEM(R.string.theme_follow_system),
    DARK(R.string.theme_dark),
    LIGHT(R.string.theme_light)
}

data class AppThemeSettings(
    val themeMode: AppThemeMode = AppThemeMode.LIGHT
) {
    companion object {
        private const val PREFS_NAME = "app_theme_prefs_v5"
        private const val KEY_THEME_MODE = "theme_mode"

        fun load(context: Context): AppThemeSettings {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val modeName = prefs.getString(KEY_THEME_MODE, AppThemeMode.LIGHT.name) ?: AppThemeMode.LIGHT.name
            val mode = try { AppThemeMode.valueOf(modeName) } catch (_: Exception) { AppThemeMode.LIGHT }
            return AppThemeSettings(mode)
        }

        fun save(context: Context, settings: AppThemeSettings) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
                putString(KEY_THEME_MODE, settings.themeMode.name)
                apply()
            }
        }
    }
}

private val M3LightColors = lightColorScheme(
    primary = M3LightPrimary,
    onPrimary = M3LightOnPrimary,
    primaryContainer = M3LightPrimaryContainer,
    onPrimaryContainer = M3LightOnPrimaryContainer,
    secondary = M3LightSecondary,
    onSecondary = M3LightOnSecondary,
    secondaryContainer = M3LightSecondaryContainer,
    onSecondaryContainer = M3LightOnSecondaryContainer,
    tertiary = M3LightTertiary,
    onTertiary = M3LightOnTertiary,
    tertiaryContainer = M3LightTertiaryContainer,
    onTertiaryContainer = M3LightOnTertiaryContainer,
    background = M3LightBg,
    onBackground = M3LightTextPrimary,
    surface = M3LightSurface,
    onSurface = M3LightTextPrimary,
    surfaceVariant = M3LightSurfaceContainer,
    onSurfaceVariant = M3LightTextMuted,
    surfaceContainerLowest = M3LightSurface,
    surfaceContainerLow = M3LightSurfaceLow,
    surfaceContainer = M3LightSurfaceContainer,
    surfaceContainerHigh = M3LightSurfaceHigh,
    surfaceContainerHighest = M3LightSurfaceHighest,
    outline = M3LightOutline,
    outlineVariant = M3LightOutlineVariant,
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

private val M3DarkColors = darkColorScheme(
    primary = M3DarkPrimary,
    onPrimary = M3DarkOnPrimary,
    primaryContainer = M3DarkPrimaryContainer,
    onPrimaryContainer = M3DarkOnPrimaryContainer,
    secondary = M3DarkSecondary,
    onSecondary = M3DarkOnSecondary,
    secondaryContainer = M3DarkSecondaryContainer,
    onSecondaryContainer = M3DarkOnSecondaryContainer,
    tertiary = M3DarkTertiary,
    onTertiary = M3DarkOnTertiary,
    tertiaryContainer = M3DarkTertiaryContainer,
    onTertiaryContainer = M3DarkOnTertiaryContainer,
    background = M3DarkBg,
    onBackground = M3DarkTextPrimary,
    surface = M3DarkSurface,
    onSurface = M3DarkTextPrimary,
    surfaceVariant = M3DarkSurfaceContainer,
    onSurfaceVariant = M3DarkTextMuted,
    surfaceContainerLowest = M3DarkBg,
    surfaceContainerLow = M3DarkSurfaceLow,
    surfaceContainer = M3DarkSurfaceContainer,
    surfaceContainerHigh = M3DarkSurfaceHigh,
    surfaceContainerHighest = M3DarkSurfaceHighest,
    outline = M3DarkOutline,
    outlineVariant = M3DarkOutlineVariant,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val M3Shapes = Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(12.dp)
)

@Composable
fun FpsMeterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) M3DarkColors else M3LightColors

    MaterialTheme(
        colorScheme = colorScheme,
        shapes = M3Shapes,
        typography = Typography,
        content = content
    )
}
