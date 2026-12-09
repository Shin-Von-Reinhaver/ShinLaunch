package id.shinlaunch.ui

import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.shinlaunch.domain.IconShape
import id.shinlaunch.domain.LauncherSettings
import id.shinlaunch.domain.ThemeMode
import kotlin.math.roundToInt

/** Gaya turunan dari pengaturan yang dipakai di seluruh UI. */
class ShinStyle(
    val settings: LauncherSettings,
    val cardColor: Color,
    val cardShape: Shape,
    val textOnWallpaper: Color,
    val reduceMotion: Boolean,
) {
    /** Durasi animasi mengikuti kecepatan pengaturan; 0 bila Reduce Motion aktif. */
    fun ms(base: Int): Int = if (reduceMotion) 0 else (base / settings.animationSpeed).roundToInt()

    fun iconShape(): Shape = when (settings.iconShape) {
        IconShape.CIRCLE -> CircleShape
        IconShape.SQUIRCLE -> RoundedCornerShape(36)
        IconShape.ROUNDED -> RoundedCornerShape(22)
        IconShape.SQUARE -> RoundedCornerShape(4.dp)
    }
}

val LocalShin = staticCompositionLocalOf<ShinStyle> { error("ShinStyle belum disediakan") }

@Composable
fun ShinTheme(settings: LauncherSettings, content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val ctx = LocalContext.current
    val accent = Color(settings.accentColor)
    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White
    val scheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme(
            primary = accent, onPrimary = onAccent,
            background = Color(0xFF101319), surface = Color(0xFF1A1E26), onSurface = Color(0xFFE6E8EE),
            surfaceVariant = Color(0xFF2A303B), onSurfaceVariant = Color(0xFFC3C8D2),
        )
        else -> lightColorScheme(
            primary = accent, onPrimary = onAccent,
            background = Color(0xFFF6F7FB), surface = Color(0xFFFFFFFF), onSurface = Color(0xFF14171F),
            surfaceVariant = Color(0xFFE6E9F2), onSurfaceVariant = Color(0xFF454B58),
        )
    }
    val systemScaleZero = runCatching {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
    val radius = settings.cornerRadiusDp.dp
    val style = ShinStyle(
        settings = settings,
        cardColor = scheme.surface.copy(alpha = settings.cardOpacity),
        cardShape = RoundedCornerShape(radius),
        textOnWallpaper = if (settings.customTextColor != 0L) Color(settings.customTextColor) else Color.White,
        reduceMotion = settings.reduceMotion || systemScaleZero,
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalShin provides style, content = content)
    }
}
