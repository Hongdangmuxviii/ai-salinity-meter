package com.aisalt.meter.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aisalt.meter.data.Taste

/** Design tokens; colours re-skinned for the 창업국밥 brand. */
@Immutable
data class SaltColors(
    val ground: Color,
    val surface: Color,
    val surfaceMuted: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    val line: Color,
    val primary: Color,
    val primarySoft: Color,
    val onPrimary: Color,
    val low: Color,
    val lowSoft: Color,
    val ok: Color,
    val okSoft: Color,
    val high: Color,
    val highSoft: Color,
    val warn: Color,
    val warnSoft: Color,
    val disabled: Color,
)

private val Light = SaltColors(
    // 창업국밥 brand: 가마솥 적갈색 + 쌀 크림 + 금테
    ground = Color(0xFFFBF7F0),
    surface = Color(0xFFFFFFFF),
    surfaceMuted = Color(0xFFF3ECE1),
    ink = Color(0xFF2B1D16),
    ink2 = Color(0xFF5A4A40),
    ink3 = Color(0xFF7A685C),
    line = Color(0xFFE8DED0),
    primary = Color(0xFF8E2B1C),
    primarySoft = Color(0xFFF6E3DC),
    onPrimary = Color(0xFFFFFFFF),
    low = Color(0xFF2459B8),
    lowSoft = Color(0xFFE6EEFB),
    ok = Color(0xFF1E7A4F),
    okSoft = Color(0xFFE4F3EA),
    high = Color(0xFFC0261A),
    highSoft = Color(0xFFFCE6E3),
    warn = Color(0xFFA8650B),
    warnSoft = Color(0xFFFBF0DF),
    disabled = Color(0xFFEAE3D8),
)

private val Dark = SaltColors(
    ground = Color(0xFF17110E),
    surface = Color(0xFF231A16),
    surfaceMuted = Color(0xFF2E241F),
    ink = Color(0xFFF3ECE4),
    ink2 = Color(0xFFC9BCB1),
    ink3 = Color(0xFFA6978B),
    line = Color(0xFF3A2E28),
    primary = Color(0xFFEE9A84),
    primarySoft = Color(0xFF45231B),
    onPrimary = Color(0xFF3A0D05),
    low = Color(0xFF8AB0F2),
    lowSoft = Color(0xFF1A2742),
    ok = Color(0xFF6DCB9A),
    okSoft = Color(0xFF16301F),
    high = Color(0xFFFF8A7E),
    highSoft = Color(0xFF431B17),
    warn = Color(0xFFF0B36A),
    warnSoft = Color(0xFF3A2C16),
    disabled = Color(0xFF332924),
)

val LocalSaltColors = staticCompositionLocalOf { Light }

object Salt {
    val colors: SaltColors @Composable get() = LocalSaltColors.current
}

fun SaltColors.tasteColor(t: Taste): Color = when {
    t == Taste.JUST_RIGHT -> ok
    t.isLow -> low
    else -> high
}

fun SaltColors.tasteSoft(t: Taste): Color = when {
    t == Taste.JUST_RIGHT -> okSoft
    t.isLow -> lowSoft
    else -> highSoft
}

private val type = Typography(
    displayLarge = TextStyle(fontSize = 56.sp, lineHeight = 60.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
    displayMedium = TextStyle(fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.ExtraBold),
    headlineLarge = TextStyle(fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.ExtraBold),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 35.sp, fontWeight = FontWeight.ExtraBold),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
    titleSmall = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 23.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold),
    labelMedium = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
)

private val shapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SaltTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (dark) Dark else Light
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.primary, onPrimary = c.onPrimary, primaryContainer = c.primarySoft, onPrimaryContainer = c.ink,
            background = c.ground, onBackground = c.ink, surface = c.surface, onSurface = c.ink,
            surfaceVariant = c.surfaceMuted, onSurfaceVariant = c.ink2, outline = c.line, outlineVariant = c.line,
            error = c.high, onError = Color.White, secondaryContainer = c.primarySoft, onSecondaryContainer = c.primary,
            surfaceContainer = c.surface, surfaceContainerLow = c.surface, surfaceContainerHigh = c.surface,
        )
    } else {
        lightColorScheme(
            primary = c.primary, onPrimary = c.onPrimary, primaryContainer = c.primarySoft, onPrimaryContainer = c.ink,
            background = c.ground, onBackground = c.ink, surface = c.surface, onSurface = c.ink,
            surfaceVariant = c.surfaceMuted, onSurfaceVariant = c.ink2, outline = c.line, outlineVariant = c.line,
            error = c.high, onError = Color.White, secondaryContainer = c.primarySoft, onSecondaryContainer = c.primary,
            surfaceContainer = c.surface, surfaceContainerLow = c.surface, surfaceContainerHigh = c.surface,
        )
    }
    CompositionLocalProvider(LocalSaltColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = type, shapes = shapes, content = content)
    }
}
