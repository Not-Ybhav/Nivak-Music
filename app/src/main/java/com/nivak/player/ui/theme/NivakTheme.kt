package com.nivak.player.ui.theme

import android.app.Activity
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.nivak.player.R
import com.nivak.player.domain.model.AppThemeMode
import com.nivak.player.domain.model.ColorProfile

/**
 * Centralized semantic design tokens for NivakPlayer.
 * Ensures every screen, glass surface, nav bar, dialog, switch, button, progress bar,
 * and lyrics overlay responds instantly to Dark/Light mode and all 6 ColorProfiles.
 */
@Immutable
data class NivakColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceHighest: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val divider: Color,
    val iconCircleBg: Color,
    val selectedRowBg: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val chipActiveBg: Color,
    val chipActiveFg: Color,
    val chipInactiveBg: Color,
    val chipInactiveFg: Color,
    val switchActiveTrack: Color,
    val switchActiveThumb: Color,
    val switchInactiveTrack: Color,
    val switchInactiveThumb: Color,
    val switchBorder: Color,
    val navBarBg: Color,
    val navBarActivePill: Color,
    val navBarActiveFg: Color,
    val navBarInactiveFg: Color,
    val miniPlayerTint: Color,
    val dialogBg: Color,
    val dialogBorder: Color,
    val controlButtonBg: Color,
    val controlButtonBorder: Color,
    val controlButtonFg: Color,
    val primaryButtonBg: Color,
    val primaryButtonFg: Color,
    val lyricsBaseBg: Color
)

private val DefaultDarkNivakColors = NivakColors(
    isDark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF101114),
    surfaceElevated = Color(0xFF17181D),
    surfaceHighest = Color(0xFF23252C),
    glassSurface = Color(0xFF121318),
    glassBorder = Color.White.copy(alpha = 0.14f),
    glassHighlight = Color.White,
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFB6BCC9),
    textMuted = Color(0xFF757B8A),
    divider = Color.White.copy(alpha = 0.08f),
    iconCircleBg = Color(0xFF1A1B22),
    selectedRowBg = Color(0xFF262830),
    accent = Color(0xFFE8EAEE),
    accentSoft = Color(0xFFF5F6F8),
    onAccent = Color(0xFF0A0B0E),
    chipActiveBg = Color(0xFFE8EAEE),
    chipActiveFg = Color(0xFF0A0B0E),
    chipInactiveBg = Color(0xFF17181D),
    chipInactiveFg = Color(0xFFBAC0CC),
    switchActiveTrack = Color(0xFFE8EAEE),
    switchActiveThumb = Color(0xFF090A0D),
    switchInactiveTrack = Color(0xFF22242E),
    switchInactiveThumb = Color(0xFFFFFFFF),
    switchBorder = Color(0xFF363946),
    navBarBg = Color(0xFF111216),
    navBarActivePill = Color(0xFF2B2D35),
    navBarActiveFg = Color(0xFFFFFFFF),
    navBarInactiveFg = Color(0xFF818694),
    miniPlayerTint = Color(0xFF191A20),
    dialogBg = Color(0xFF0D0E12),
    dialogBorder = Color.White.copy(alpha = 0.13f),
    controlButtonBg = Color.White.copy(alpha = 0.12f),
    controlButtonBorder = Color.White.copy(alpha = 0.16f),
    controlButtonFg = Color.White,
    primaryButtonBg = Color(0xFFE8EAEE),
    primaryButtonFg = Color(0xFF090A0D),
    lyricsBaseBg = Color(0xFF040406)
)

val LocalNivakColors = staticCompositionLocalOf { DefaultDarkNivakColors }
val LocalDynamicSongPalette = staticCompositionLocalOf {
    listOf(Color(0xFF9AB4FF), Color(0xFF6E8AE6), Color(0xFF2B3554), Color(0xFF141824))
}
val LocalHasGlobalAmbientBg = staticCompositionLocalOf { false }

object NivakThemeTokens {
    val colors: NivakColors
        @Composable get() = LocalNivakColors.current
}

private fun adaptSongAccent(color: Color, isDark: Boolean): Color {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[1] = hsl[1].coerceIn(0.48f, 0.90f)
    hsl[2] = if (isDark) hsl[2].coerceIn(0.62f, 0.78f) else hsl[2].coerceIn(0.32f, 0.48f)
    return Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
}

private fun contrastingOnColor(bg: Color): Color =
    if (bg.luminance() > 0.52f) Color(0xFF0B0B0F) else Color(0xFFFFFFFF)

val SfProFamily = FontFamily(
    Font(R.font.sf_pro_regular, FontWeight.Normal),
    Font(R.font.sf_pro_medium, FontWeight.Medium),
    Font(R.font.sf_pro_semibold, FontWeight.SemiBold),
    Font(R.font.sf_pro_bold, FontWeight.Bold)
)

private val NivakTypography = Typography(
    displaySmall = TextStyle(fontFamily = SfProFamily, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.75).sp),
    headlineMedium = TextStyle(fontFamily = SfProFamily, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.55).sp),
    headlineSmall = TextStyle(fontFamily = SfProFamily, fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.35).sp),
    titleLarge = TextStyle(fontFamily = SfProFamily, fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = SfProFamily, fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontFamily = SfProFamily, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp),
    bodyLarge = TextStyle(fontFamily = SfProFamily, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontFamily = SfProFamily, fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontFamily = SfProFamily, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontFamily = SfProFamily, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal),
    labelMedium = TextStyle(fontFamily = SfProFamily, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontFamily = SfProFamily, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.25.sp)
)

@Composable
fun NivakTheme(
    themeMode: AppThemeMode = AppThemeMode.DARK,
    pureBlack: Boolean = false,
    @Suppress("UNUSED_PARAMETER") colorProfile: ColorProfile = ColorProfile.CHROME,
    dynamicColor: Boolean = true,
    songPalette: List<Color> = emptyList(),
    hapticsEnabled: Boolean = true,
    reducedEffects: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = themeMode != AppThemeMode.LIGHT
    val fallbackPrimaryDark = Color(0xFFDADEE8)
    val fallbackPrimaryLight = Color(0xFF232734)

    val hasSongAccent = dynamicColor && songPalette.isNotEmpty()
    val rawPrimary = if (hasSongAccent) {
        adaptSongAccent(songPalette[0], isDark)
    } else if (isDark) fallbackPrimaryDark else fallbackPrimaryLight

    val rawSecondary = if (hasSongAccent) {
        adaptSongAccent(songPalette.getOrElse(1) { songPalette[0] }, isDark)
    } else if (isDark) Color(0xFFB5C0D6) else Color(0xFF454E68)

    val effectiveAccent by animateColorAsState(
        targetValue = rawPrimary,
        animationSpec = tween(650),
        label = "nivak_dynamic_primary"
    )
    val effectiveAccentSoft by animateColorAsState(
        targetValue = rawSecondary,
        animationSpec = tween(650),
        label = "nivak_dynamic_secondary"
    )

    val isPureOled = isDark && pureBlack
    val darkBgTarget = if (isPureOled) {
        Color(0xFF000000)
    } else {
        lerp(Color(0xFF111318), effectiveAccent, if (hasSongAccent) 0.22f else 0.015f)
    }
    val darkSurfaceTarget = if (isPureOled) {
        Color(0xFF08090C)
    } else {
        lerp(Color(0xFF171A21), effectiveAccent, if (hasSongAccent) 0.26f else 0.02f)
    }
    val lightBgTarget = lerp(Color(0xFFF6F7FB), effectiveAccent, if (hasSongAccent) 0.16f else 0.015f)

    val darkBg by animateColorAsState(darkBgTarget, tween(550), label = "nivak_dark_bg")
    val darkSurface by animateColorAsState(darkSurfaceTarget, tween(550), label = "nivak_dark_surface")
    val lightBg by animateColorAsState(lightBgTarget, tween(550), label = "nivak_light_bg")

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = effectiveAccent,
            onPrimary = contrastingOnColor(effectiveAccent),
            primaryContainer = effectiveAccent.copy(alpha = if (hasSongAccent) 0.24f else 0.16f),
            onPrimaryContainer = effectiveAccentSoft,
            secondary = effectiveAccentSoft,
            onSecondary = contrastingOnColor(effectiveAccentSoft),
            secondaryContainer = lerp(if (isPureOled) Color(0xFF13151B) else Color(0xFF1F222C), effectiveAccent, 0.14f),
            onSecondaryContainer = if (hasSongAccent) effectiveAccentSoft else Color(0xFFE6E9F2),
            tertiary = Color(0xFFF5B841),
            background = darkBg,
            onBackground = Color(0xFFF7F8FA),
            surface = darkSurface,
            onSurface = Color(0xFFF7F8FA),
            surfaceVariant = lerp(if (isPureOled) Color(0xFF121419) else Color(0xFF1D2029), effectiveAccent, 0.10f),
            onSurfaceVariant = Color(0xFFB3B9C8),
            outline = lerp(Color(0xFF2C2F3A), effectiveAccent, 0.18f),
            error = Color(0xFFFF5C5C)
        )
    } else {
        lightColorScheme(
            primary = effectiveAccent,
            onPrimary = contrastingOnColor(effectiveAccent),
            primaryContainer = effectiveAccent.copy(alpha = if (hasSongAccent) 0.18f else 0.12f),
            onPrimaryContainer = effectiveAccent,
            secondary = effectiveAccentSoft,
            onSecondary = contrastingOnColor(effectiveAccentSoft),
            secondaryContainer = lerp(Color(0xFFECEDF4), effectiveAccent, 0.10f),
            onSecondaryContainer = Color(0xFF14161D),
            tertiary = Color(0xFFB45309),
            background = lightBg,
            onBackground = Color(0xFF111216),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF111216),
            surfaceVariant = lerp(Color(0xFFEDEFF5), effectiveAccent, 0.08f),
            onSurfaceVariant = Color(0xFF565B6B),
            outline = lerp(Color(0xFFD6D9E4), effectiveAccent, 0.14f),
            error = Color(0xFFDC2626)
        )
    }

    val nivakColors = if (isDark) {
        NivakColors(
            isDark = true,
            background = darkBg,
            surface = darkSurface,
            surfaceElevated = lerp(if (isPureOled) Color(0xFF0E1015) else Color(0xFF1B1E27), effectiveAccent, if (hasSongAccent) (if (isPureOled) 0.14f else 0.24f) else 0.03f),
            surfaceHighest = lerp(if (isPureOled) Color(0xFF181A22) else Color(0xFF252934), effectiveAccent, if (hasSongAccent) (if (isPureOled) 0.20f else 0.30f) else 0.05f),
            glassSurface = lerp(darkSurface, effectiveAccent, if (hasSongAccent) (if (isPureOled) 0.14f else 0.26f) else 0.03f),
            glassBorder = lerp(Color.White, effectiveAccent, if (hasSongAccent) 0.56f else 0.18f).copy(alpha = if (hasSongAccent) 0.22f else 0.15f),
            glassHighlight = effectiveAccentSoft,
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFB8BECC),
            textMuted = Color(0xFF7B8293),
            divider = lerp(Color.White, effectiveAccent, 0.35f).copy(alpha = 0.12f),
            iconCircleBg = lerp(Color(0xFF1D202A), effectiveAccent, if (hasSongAccent) 0.28f else 0.06f),
            selectedRowBg = effectiveAccent.copy(alpha = if (hasSongAccent) 0.30f else 0.16f),
            accent = effectiveAccent,
            accentSoft = effectiveAccentSoft,
            onAccent = contrastingOnColor(effectiveAccent),
            chipActiveBg = effectiveAccent,
            chipActiveFg = contrastingOnColor(effectiveAccent),
            chipInactiveBg = lerp(if (isPureOled) Color(0xFF121419) else Color(0xFF1B1E26), effectiveAccent, if (hasSongAccent) 0.18f else 0.08f),
            chipInactiveFg = Color(0xFFC3C9D6),
            switchActiveTrack = effectiveAccent,
            switchActiveThumb = contrastingOnColor(effectiveAccent),
            switchInactiveTrack = Color(0xFF262934),
            switchInactiveThumb = Color(0xFF9EA5B5),
            switchBorder = lerp(Color(0xFF3E4252), effectiveAccent, 0.35f),
            navBarBg = lerp(if (isPureOled) Color(0xFF0A0B0F) else Color(0xFF161820), effectiveAccent, if (hasSongAccent) 0.34f else 0.04f),
            navBarActivePill = effectiveAccent.copy(alpha = if (hasSongAccent) 0.34f else 0.20f),
            navBarActiveFg = if (hasSongAccent) effectiveAccentSoft else Color.White,
            navBarInactiveFg = Color(0xFF838A9B),
            miniPlayerTint = lerp(if (isPureOled) Color(0xFF111319) else Color(0xFF1B1E28), effectiveAccent, if (hasSongAccent) 0.38f else 0.06f),
            dialogBg = lerp(if (isPureOled) Color(0xFF0B0C10) else Color(0xFF151820), effectiveAccent, if (hasSongAccent) 0.18f else 0.07f),
            dialogBorder = lerp(Color.White, effectiveAccent, 0.42f).copy(alpha = 0.18f),
            controlButtonBg = lerp(Color.White.copy(alpha = 0.12f), effectiveAccent.copy(alpha = 0.28f), if (hasSongAccent) 0.55f else 0f),
            controlButtonBorder = effectiveAccent.copy(alpha = 0.28f),
            controlButtonFg = Color.White,
            primaryButtonBg = effectiveAccent,
            primaryButtonFg = contrastingOnColor(effectiveAccent),
            lyricsBaseBg = if (isPureOled) Color(0xFF000000) else lerp(Color(0xFF08090D), effectiveAccent, if (hasSongAccent) 0.12f else 0f)
        )
    } else {
        NivakColors(
            isDark = false,
            background = lightBg,
            surface = lerp(Color(0xFFFFFFFF), effectiveAccent, if (hasSongAccent) 0.08f else 0f),
            surfaceElevated = lerp(Color(0xFFF0F2F7), effectiveAccent, if (hasSongAccent) 0.18f else 0.03f),
            surfaceHighest = lerp(Color(0xFFE5E8F2), effectiveAccent, if (hasSongAccent) 0.24f else 0.06f),
            glassSurface = lerp(Color(0xFFFFFFFF), effectiveAccent, if (hasSongAccent) 0.16f else 0f),
            glassBorder = lerp(Color.Black, effectiveAccent, 0.42f).copy(alpha = 0.13f),
            glassHighlight = Color.White,
            textPrimary = Color(0xFF111216),
            textSecondary = Color(0xFF4F5464),
            textMuted = Color(0xFF7D8394),
            divider = Color.Black.copy(alpha = 0.07f),
            iconCircleBg = lerp(Color(0xFFECEEF5), effectiveAccent, if (hasSongAccent) 0.22f else 0.05f),
            selectedRowBg = effectiveAccent.copy(alpha = if (hasSongAccent) 0.22f else 0.14f),
            accent = effectiveAccent,
            accentSoft = effectiveAccentSoft,
            onAccent = contrastingOnColor(effectiveAccent),
            chipActiveBg = effectiveAccent,
            chipActiveFg = contrastingOnColor(effectiveAccent),
            chipInactiveBg = lerp(Color(0xFFECEEF5), effectiveAccent, if (hasSongAccent) 0.14f else 0.06f),
            chipInactiveFg = Color(0xFF3A3E4C),
            switchActiveTrack = effectiveAccent,
            switchActiveThumb = contrastingOnColor(effectiveAccent),
            switchInactiveTrack = Color(0xFFD9DCE7),
            switchInactiveThumb = Color(0xFF6B7280),
            switchBorder = Color(0xFFC3C7D6),
            navBarBg = lerp(Color(0xFFFFFFFF), effectiveAccent, if (hasSongAccent) 0.22f else 0.02f),
            navBarActivePill = effectiveAccent.copy(alpha = if (hasSongAccent) 0.26f else 0.14f),
            navBarActiveFg = effectiveAccent,
            navBarInactiveFg = Color(0xFF707585),
            miniPlayerTint = lerp(Color(0xFFFFFFFF), effectiveAccent, if (hasSongAccent) 0.24f else 0.03f),
            dialogBg = lerp(Color(0xFFFFFFFF), effectiveAccent, if (hasSongAccent) 0.12f else 0.04f),
            dialogBorder = Color.Black.copy(alpha = 0.11f),
            controlButtonBg = effectiveAccent.copy(alpha = if (hasSongAccent) 0.18f else 0.06f),
            controlButtonBorder = effectiveAccent.copy(alpha = 0.24f),
            controlButtonFg = Color(0xFF111216),
            primaryButtonBg = effectiveAccent,
            primaryButtonFg = contrastingOnColor(effectiveAccent),
            lyricsBaseBg = lerp(Color(0xFFF3F4F8), effectiveAccent, if (hasSongAccent) 0.12f else 0.05f)
        )
    }

    val resolvedSongPalette = if (songPalette.isNotEmpty()) songPalette else listOf(
        effectiveAccent,
        effectiveAccentSoft,
        darkSurfaceTarget,
        darkBgTarget
    )

    val view = LocalView.current
    if (!view.isInEditMode) {
        DisposableEffect(view, isDark) {
            val activity = (view.context as? Activity) ?: generateSequence(view.context) {
                (it as? ContextWrapper)?.baseContext
            }.firstNotNullOfOrNull { it as? Activity }
            activity?.window?.let { window ->
                window.statusBarColor = Color.Transparent.toArgb()
                window.navigationBarColor = Color.Transparent.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
            onDispose {}
        }
    }

    val prefersReducedMotion = rememberPrefersReducedMotion(reducedEffects)
    val baseDensity = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    // Adapt ONLY non-default system font scales or narrow screens so UI elements never overflow or break
    val adaptedFontScale = when {
        baseDensity.fontScale > 1.0f ->
            (1.0f + (baseDensity.fontScale - 1.0f) * 0.25f).coerceAtMost(1.14f)
        baseDensity.fontScale < 1.0f ->
            baseDensity.fontScale.coerceAtLeast(0.90f)
        else -> 1.0f
    }
    val adaptedDensity = when {
        screenWidthDp in 280..374 ->
            (baseDensity.density * (screenWidthDp / 380f)).coerceAtLeast(baseDensity.density * 0.86f)
        else -> baseDensity.density
    }
    val adaptiveDensity = Density(density = adaptedDensity, fontScale = adaptedFontScale)

    CompositionLocalProvider(
        LocalDensity provides adaptiveDensity,
        LocalHapticsEnabled provides hapticsEnabled,
        LocalPrefersReducedMotion provides prefersReducedMotion,
        LocalNivakColors provides nivakColors,
        LocalDynamicSongPalette provides resolvedSongPalette
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NivakTypography,
            content = content
        )
    }
}
