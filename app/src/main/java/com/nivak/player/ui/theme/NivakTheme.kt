package com.nivak.player.ui.theme

import android.app.Activity
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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

object NivakThemeTokens {
    val colors: NivakColors
        @Composable get() = LocalNivakColors.current
}

private fun lightFriendlyAccent(profile: ColorProfile): Color = when (profile) {
    ColorProfile.CHROME -> Color(0xFF1E222B)
    ColorProfile.PLATINUM -> Color(0xFF6B6257)
    ColorProfile.MIDNIGHT -> Color(0xFF4F46E5)
    ColorProfile.CRIMSON -> Color(0xFFE11D48)
    ColorProfile.EMERALD -> Color(0xFF059669)
    ColorProfile.AMBER -> Color(0xFFD97706)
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
    colorProfile: ColorProfile = ColorProfile.CHROME,
    dynamicColor: Boolean = false,
    hapticsEnabled: Boolean = true,
    reducedEffects: Boolean = false,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val context = LocalContext.current

    val profilePrimaryDark = Color(colorProfile.primaryHex)
    val profileAccentDark = Color(colorProfile.accentHex)
    val profileSurfaceDark = Color(colorProfile.surfaceHex)
    val profilePrimaryLight = lightFriendlyAccent(colorProfile)
    val isChrome = colorProfile == ColorProfile.CHROME

    // Subtle tinted dark background so every color palette creates an immediate, unmistakable mood
    val darkBg = if (isChrome) Color(0xFF000000) else lerp(Color(0xFF000000), profilePrimaryDark, 0.045f)
    val lightBg = if (isChrome) Color(0xFFF8F9FB) else lerp(Color(0xFFFFFFFF), profilePrimaryLight, 0.035f)

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context).copy(background = Color(0xFF000000))
            else dynamicLightColorScheme(context)
        }
        isDark -> darkColorScheme(
            primary = profilePrimaryDark,
            onPrimary = contrastingOnColor(profilePrimaryDark),
            primaryContainer = profilePrimaryDark.copy(alpha = if (isChrome) 0.16f else 0.22f),
            onPrimaryContainer = profileAccentDark,
            secondary = profileAccentDark,
            onSecondary = contrastingOnColor(profileAccentDark),
            secondaryContainer = lerp(Color(0xFF1A1B20), profilePrimaryDark, 0.10f),
            onSecondaryContainer = profileAccentDark,
            tertiary = Color(0xFFF5B841),
            background = darkBg,
            onBackground = Color(0xFFF7F8FA),
            surface = profileSurfaceDark,
            onSurface = Color(0xFFF7F8FA),
            surfaceVariant = lerp(Color(0xFF17181E), profilePrimaryDark, 0.08f),
            onSurfaceVariant = Color(0xFFAEB4C2),
            outline = lerp(Color(0xFF282A32), profilePrimaryDark, 0.14f),
            error = Color(0xFFFF5C5C)
        )
        else -> lightColorScheme(
            primary = profilePrimaryLight,
            onPrimary = contrastingOnColor(profilePrimaryLight),
            primaryContainer = profilePrimaryLight.copy(alpha = 0.15f),
            onPrimaryContainer = profilePrimaryLight,
            secondary = profilePrimaryLight,
            onSecondary = contrastingOnColor(profilePrimaryLight),
            secondaryContainer = lerp(Color(0xFFEEEEF3), profilePrimaryLight, 0.07f),
            onSecondaryContainer = Color(0xFF14151A),
            tertiary = Color(0xFFB45309),
            background = lightBg,
            onBackground = Color(0xFF111216),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF111216),
            surfaceVariant = lerp(Color(0xFFEEEEF3), profilePrimaryLight, 0.06f),
            onSurfaceVariant = Color(0xFF5A5F6E),
            outline = lerp(Color(0xFFDADCE6), profilePrimaryLight, 0.12f),
            error = Color(0xFFDC2626)
        )
    }

    val effectiveAccent = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        colorScheme.primary
    } else if (isDark) profilePrimaryDark else profilePrimaryLight

    val effectiveAccentSoft = if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        colorScheme.secondary
    } else if (isDark) profileAccentDark else lerp(profilePrimaryLight, Color.Black, 0.12f)

    val nivakColors = if (isDark) {
        NivakColors(
            isDark = true,
            background = darkBg,
            surface = profileSurfaceDark,
            surfaceElevated = lerp(Color(0xFF15161B), effectiveAccent, 0.07f),
            surfaceHighest = lerp(Color(0xFF22242C), effectiveAccent, 0.11f),
            glassSurface = lerp(profileSurfaceDark, effectiveAccent, 0.06f),
            glassBorder = lerp(Color.White, effectiveAccent, 0.35f).copy(alpha = 0.14f),
            glassHighlight = effectiveAccentSoft,
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFB6BCC9),
            textMuted = Color(0xFF777E8E),
            divider = lerp(Color.White, effectiveAccent, 0.25f).copy(alpha = 0.09f),
            iconCircleBg = lerp(Color(0xFF191A21), effectiveAccent, 0.10f),
            selectedRowBg = effectiveAccent.copy(alpha = if (isChrome) 0.18f else 0.22f),
            accent = effectiveAccent,
            accentSoft = effectiveAccentSoft,
            onAccent = contrastingOnColor(effectiveAccent),
            chipActiveBg = effectiveAccent,
            chipActiveFg = contrastingOnColor(effectiveAccent),
            chipInactiveBg = lerp(Color(0xFF16171D), effectiveAccent, 0.06f),
            chipInactiveFg = Color(0xFFC0C6D2),
            switchActiveTrack = effectiveAccent,
            switchActiveThumb = contrastingOnColor(effectiveAccent),
            switchInactiveTrack = Color(0xFF22242E),
            switchInactiveThumb = Color.White,
            switchBorder = lerp(Color(0xFF363946), effectiveAccent, 0.22f),
            navBarBg = lerp(Color(0xFF101116), effectiveAccent, 0.06f),
            navBarActivePill = effectiveAccent.copy(alpha = if (isChrome) 0.22f else 0.26f),
            navBarActiveFg = if (isChrome) Color.White else effectiveAccentSoft,
            navBarInactiveFg = Color(0xFF818796),
            miniPlayerTint = lerp(Color(0xFF16171D), effectiveAccent, 0.12f),
            dialogBg = lerp(Color(0xFF0C0D11), effectiveAccent, 0.05f),
            dialogBorder = lerp(Color.White, effectiveAccent, 0.30f).copy(alpha = 0.14f),
            controlButtonBg = Color.White.copy(alpha = 0.12f),
            controlButtonBorder = effectiveAccent.copy(alpha = 0.20f),
            controlButtonFg = Color.White,
            primaryButtonBg = effectiveAccent,
            primaryButtonFg = contrastingOnColor(effectiveAccent),
            lyricsBaseBg = Color(0xFF040406)
        )
    } else {
        NivakColors(
            isDark = false,
            background = lightBg,
            surface = Color(0xFFFFFFFF),
            surfaceElevated = lerp(Color(0xFFF2F3F7), effectiveAccent, 0.055f),
            surfaceHighest = lerp(Color(0xFFE7E8F0), effectiveAccent, 0.10f),
            glassSurface = Color(0xFFFFFFFF),
            glassBorder = lerp(Color.Black, effectiveAccent, 0.25f).copy(alpha = 0.09f),
            glassHighlight = Color.White,
            textPrimary = Color(0xFF111216),
            textSecondary = Color(0xFF4F5464),
            textMuted = Color(0xFF808696),
            divider = Color.Black.copy(alpha = 0.07f),
            iconCircleBg = lerp(Color(0xFFEEEEF3), effectiveAccent, 0.09f),
            selectedRowBg = effectiveAccent.copy(alpha = 0.13f),
            accent = effectiveAccent,
            accentSoft = effectiveAccentSoft,
            onAccent = contrastingOnColor(effectiveAccent),
            chipActiveBg = effectiveAccent,
            chipActiveFg = contrastingOnColor(effectiveAccent),
            chipInactiveBg = lerp(Color(0xFFEEEEF3), effectiveAccent, 0.05f),
            chipInactiveFg = Color(0xFF3A3E4C),
            switchActiveTrack = effectiveAccent,
            switchActiveThumb = contrastingOnColor(effectiveAccent),
            switchInactiveTrack = Color(0xFFDADCE6),
            switchInactiveThumb = Color.White,
            switchBorder = Color(0xFFC7CAD6),
            navBarBg = Color(0xFFFFFFFF),
            navBarActivePill = effectiveAccent.copy(alpha = 0.15f),
            navBarActiveFg = effectiveAccent,
            navBarInactiveFg = Color(0xFF727786),
            miniPlayerTint = Color(0xFFFFFFFF),
            dialogBg = lerp(Color(0xFFFFFFFF), effectiveAccent, 0.02f),
            dialogBorder = Color.Black.copy(alpha = 0.09f),
            controlButtonBg = Color.Black.copy(alpha = 0.06f),
            controlButtonBorder = effectiveAccent.copy(alpha = 0.16f),
            controlButtonFg = Color(0xFF111216),
            primaryButtonBg = effectiveAccent,
            primaryButtonFg = contrastingOnColor(effectiveAccent),
            lyricsBaseBg = lerp(Color(0xFFF3F4F8), effectiveAccent, 0.04f)
        )
    }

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
        LocalNivakColors provides nivakColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NivakTypography,
            content = content
        )
    }
}
