package com.ons.audioplayer.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import com.ons.audioplayer.model.AppLanguage
import com.ons.audioplayer.model.ThemeMode
import com.ons.audioplayer.ui.i18n.LocalOnsStrings
import com.ons.audioplayer.ui.i18n.stringsFor

private val OnsDarkColors = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = Color(0xFF042622),
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = Color(0xFFA7F3E7),
    secondary = GoldAccentDark,
    onSecondary = Color(0xFF2B2108),
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = Color(0xFFFCE6AF),
    background = NightBackground,
    onBackground = NightTextPrimary,
    surface = NightSurface,
    onSurface = NightTextPrimary,
    surfaceVariant = NightSurfaceElevated,
    onSurfaceVariant = NightTextSecondary,
    outline = NightOutline,
)

private val OnsLightColors = lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = Color(0xFF073B36),
    secondary = GoldAccentLight,
    onSecondary = Color.White,
    secondaryContainer = GoldContainerLight,
    onSecondaryContainer = Color(0xFF4B360A),
    background = IvoryBackground,
    onBackground = IvoryTextPrimary,
    surface = IvorySurface,
    onSurface = IvoryTextPrimary,
    surfaceVariant = IvorySurfaceElevated,
    onSurfaceVariant = IvoryTextSecondary,
    outline = IvoryOutline,
)

@Composable
fun OnsTheme(
    language: AppLanguage = AppLanguage.ARABIC,
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicAccentColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val baseScheme = if (isDark) OnsDarkColors else OnsLightColors
    val colorScheme = if (dynamicAccentColor != null) {
        val blendedPrimary = lerp(baseScheme.primary, dynamicAccentColor, 0.35f)
        baseScheme.copy(primary = blendedPrimary)
    } else {
        baseScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !isDark
                    isAppearanceLightNavigationBars = !isDark
                }
            }
        }
    }

    val layoutDir = if (language == AppLanguage.ARABIC) LayoutDirection.Rtl else LayoutDirection.Ltr
    val strings = stringsFor(language)

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDir,
        LocalOnsStrings provides strings,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = OnsTypography,
            content = content,
        )
    }
}
