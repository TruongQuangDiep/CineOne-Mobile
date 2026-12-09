package com.example.cineone.ui.theme

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AppThemePreferences {
    const val PREFS_NAME = "cineone_settings"
    const val KEY_THEME_MODE = "theme_mode"
    const val MODE_SYSTEM = "SYSTEM"
    const val MODE_LIGHT = "LIGHT"
    const val MODE_DARK = "DARK"

    private val _themeMode = MutableStateFlow(MODE_DARK)
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _themeMode.value = prefs.getString(KEY_THEME_MODE, MODE_DARK) ?: MODE_DARK
    }

    fun setThemeMode(context: Context, mode: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_THEME_MODE, mode).apply()
        _themeMode.value = mode
    }
}

data class CineColorPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val inputBackground: Color,
    val border: Color,
    val borderMuted: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val onPrimary: Color,
    val error: Color,
    val errorContainer: Color,
    val success: Color,
    val warning: Color,
    val info: Color,
    val goldAccent: Color,
    val seatNormalBg: Color,
    val seatNormalBorder: Color,
    val seatNormalText: Color,
    val seatVipBg: Color,
    val seatVipBorder: Color,
    val seatVipText: Color,
    val seatSelectedBg: Color,
    val seatSelectedBorder: Color,
    val seatSelectedText: Color,
    val seatHeldBg: Color,
    val seatHeldBorder: Color,
    val seatHeldText: Color,
    val seatBookedBg: Color,
    val seatBookedBorder: Color,
    val seatBookedIcon: Color
)

val DarkCineColors = CineColorPalette(
    isDark = true,
    background = Color(0xFF0F1014),
    surface = Color(0xFF1A1C23),
    inputBackground = Color(0xFF262933),
    border = Color(0xFF2E3342),
    borderMuted = Color(0xFF374151),
    divider = Color(0xFF262933),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF9CA3AF),
    textMuted = Color(0xFF6B7280),
    onPrimary = Color.White,
    error = Color(0xFFFF5252),
    errorContainer = Color(0xFF331111),
    success = Color(0xFF4CAF50),
    warning = Color(0xFFF59E0B),
    info = Color(0xFF38BDF8),
    goldAccent = Color(0xFFFFD700),
    seatNormalBg = Color(0xFF262933),
    seatNormalBorder = Color(0xFF4B5563),
    seatNormalText = Color(0xFFFFFFFF),
    seatVipBg = Color(0xFF382E1E),
    seatVipBorder = Color(0xFFF59E0B),
    seatVipText = Color(0xFFF59E0B),
    seatSelectedBg = CineRedPrimary,
    seatSelectedBorder = CineRedPrimary,
    seatSelectedText = Color.White,
    seatHeldBg = Color(0xFF4C1D95),
    seatHeldBorder = Color(0xFF8B5CF6),
    seatHeldText = Color(0xFFF3E8FF),
    seatBookedBg = Color(0xFF3F434D),
    seatBookedBorder = Color(0xFF525866),
    seatBookedIcon = Color(0xFFD1D5DB)
)

val LightCineColors = CineColorPalette(
    isDark = false,
    background = Color(0xFFF6F7FA),
    surface = Color(0xFFFFFFFF),
    inputBackground = Color(0xFFF1F3F7),
    border = Color(0xFFD8DEE9),
    borderMuted = Color(0xFFE5E9F0),
    divider = Color(0xFFE8ECF2),
    textPrimary = Color(0xFF111827),
    textSecondary = Color(0xFF4B5563),
    textMuted = Color(0xFF6B7280),
    onPrimary = Color.White,
    error = Color(0xFFDC2626),
    errorContainer = Color(0xFFFEF2F2),
    success = Color(0xFF15803D),
    warning = Color(0xFFD97706),
    info = Color(0xFF0284C7),
    goldAccent = Color(0xFFC27803),
    seatNormalBg = Color(0xFFFFFFFF),
    seatNormalBorder = Color(0xFF94A3B8),
    seatNormalText = Color(0xFF1E293B),
    seatVipBg = Color(0xFFFEF3C7),
    seatVipBorder = Color(0xFFD97706),
    seatVipText = Color(0xFF92400E),
    seatSelectedBg = CineRedPrimary,
    seatSelectedBorder = CineRedGradientEnd,
    seatSelectedText = Color.White,
    seatHeldBg = Color(0xFFEDE9FE),
    seatHeldBorder = Color(0xFF8B5CF6),
    seatHeldText = Color(0xFF5B21B6),
    seatBookedBg = Color(0xFFE2E8F0),
    seatBookedBorder = Color(0xFFCBD5E1),
    seatBookedIcon = Color(0xFF64748B)
)

val LocalCineColors = staticCompositionLocalOf { DarkCineColors }

object CineTheme {
    val colors: CineColorPalette
        @Composable
        @ReadOnlyComposable
        get() = LocalCineColors.current
}

private val DarkColorScheme = darkColorScheme(
    primary = CineRedPrimary,
    onPrimary = Color.White,
    background = Color(0xFF0F1014),
    surface = Color(0xFF1A1C23),
    surfaceTint = Color.Transparent,
    surfaceVariant = Color(0xFF262933),
    onBackground = Color(0xFFFFFFFF),
    onSurface = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFF9CA3AF),
    outline = Color(0xFF2E3342),
    error = Color(0xFFFF5252),
    onError = Color.White
)

private val LightColorScheme = lightColorScheme(
    primary = CineRedPrimary,
    onPrimary = Color.White,
    background = Color(0xFFF6F7FA),
    surface = Color(0xFFFFFFFF),
    surfaceTint = Color.Transparent,
    surfaceVariant = Color(0xFFF1F3F7),
    onBackground = Color(0xFF111827),
    onSurface = Color(0xFF111827),
    onSurfaceVariant = Color(0xFF4B5563),
    outline = Color(0xFFD8DEE9),
    error = Color(0xFFDC2626),
    onError = Color.White
)

@Composable
fun CineOneTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val currentMode by AppThemePreferences.themeMode.collectAsState()
    val isDark = when (currentMode) {
        AppThemePreferences.MODE_LIGHT -> false
        AppThemePreferences.MODE_DARK -> true
        else -> darkTheme
    }

    val cineColors = if (isDark) DarkCineColors else LightCineColors
    val colorScheme = if (isDark) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = cineColors.background.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = cineColors.surface.toArgb()
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !isDark
                insetsController.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    CompositionLocalProvider(LocalCineColors provides cineColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
