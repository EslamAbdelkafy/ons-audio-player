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
    primary = OledMintPrimaryDark,
    onPrimary = OledMintOnPrimaryDark,
    primaryContainer = OledMintContainerDark,
    onPrimaryContainer = OledMintOnContainerDark,
    secondary = OledMintSecondaryDark,
    onSecondary = OledMintOnSecondaryDark,
    secondaryContainer = OledMintSecondaryContainerDark,
    onSecondaryContainer = OledMintOnSecondaryContainerDark,
    background = OledBackground,
    onBackground = OledTextPrimary,
    surface = OledSurface,
    onSurface = OledTextPrimary,
    surfaceVariant = OledSurfaceElevated,
    onSurfaceVariant = OledTextSecondary,
    surfaceContainerLowest = OledBackground,
    surfaceContainerLow = OledSurface,
    surfaceContainer = OledSurface,
    surfaceContainerHigh = OledSurfaceElevated,
    surfaceContainerHighest = OledSurfaceHighest,
    outline = OledOutline,
)

private val OnsLightColors = lightColorScheme(
    primary = OledMintPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = OledMintContainerLight,
    onPrimaryContainer = OledMintOnContainerLight,
    secondary = OledMintSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = OledMintSecondaryContainerLight,
    onSecondaryContainer = OledMintOnSecondaryContainerLight,
    background = MintIvoryBackground,
    onBackground = MintIvoryTextPrimary,
    surface = MintIvorySurface,
    onSurface = MintIvoryTextPrimary,
    surfaceVariant = MintIvorySurfaceElevated,
    onSurfaceVariant = MintIvoryTextSecondary,
    surfaceContainerLowest = MintIvorySurface,
    surfaceContainerLow = MintIvoryBackground,
    surfaceContainer = MintIvorySurface,
    surfaceContainerHigh = MintIvorySurfaceElevated,
    surfaceContainerHighest = MintIvorySurfaceHighest,
    outline = MintIvoryOutline,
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
