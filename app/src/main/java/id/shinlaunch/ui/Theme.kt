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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    val dark: Boolean,
) {
    /** Durasi animasi mengikuti kecepatan pengaturan; 0 bila Reduce Motion aktif. */
    fun ms(base: Int): Int = if (reduceMotion) 0 else (base / settings.animationSpeed).roundToInt()

    fun iconShape(): Shape = when (settings.iconShape) {
        IconShape.CIRCLE -> CircleShape
        IconShape.SQUIRCLE -> RoundedCornerShape(30)
        IconShape.ROUNDED -> RoundedCornerShape(22)
        IconShape.SQUARE -> RoundedCornerShape(6.dp)
    }

    /** Latar permukaan melayang di atas wallpaper (dock, kolom pencarian): semi-transparan. */
    fun glass(alpha: Float = 0.72f): Color = (if (dark) Color(0xFF1B1B1F) else Color.White).copy(alpha = alpha)
}

val LocalShin = staticCompositionLocalOf<ShinStyle> { error("ShinStyle belum disediakan") }

private val ShinTypography = Typography(
    displaySmall = TextStyle(fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.Light, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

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
        // Palet netral bergaya Fluent: permukaan datar, aksen biru, kontras tinggi.
        dark -> darkColorScheme(
            primary = accent, onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.28f), onPrimaryContainer = Color.White,
            background = Color(0xFF1C1C1E), onBackground = Color(0xFFF5F5F7),
            surface = Color(0xFF2B2B2E), onSurface = Color(0xFFF5F5F7),
            surfaceVariant = Color(0xFF3A3A3F), onSurfaceVariant = Color(0xFFC7C7CC),
            outline = Color(0xFF5A5A60), outlineVariant = Color(0xFF3F3F44),
            error = Color(0xFFFF6B6B),
        )
        else -> lightColorScheme(
            primary = accent, onPrimary = onAccent,
            primaryContainer = accent.copy(alpha = 0.14f), onPrimaryContainer = Color(0xFF111111),
            background = Color(0xFFF3F4F8), onBackground = Color(0xFF161618),
            surface = Color(0xFFFFFFFF), onSurface = Color(0xFF161618),
            surfaceVariant = Color(0xFFEBEDF3), onSurfaceVariant = Color(0xFF4A4C55),
            outline = Color(0xFF8A8C96), outlineVariant = Color(0xFFD5D7DF),
            error = Color(0xFFB3261E),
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
        dark = dark,
    )
    MaterialTheme(colorScheme = scheme, typography = ShinTypography) {
        // Warna teks bawaan mengikuti tema (tanpa ini teks di atas kartu berlatar gelap menjadi hitam).
        CompositionLocalProvider(LocalShin provides style, LocalContentColor provides scheme.onBackground, content = content)
    }
}
