/*
 * Copyright (C) 2026 twixxty
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

package app.vitune.android.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import app.vitune.core.ui.Appearance

val LocalIsExpressiveTheme = staticCompositionLocalOf { false }
val LocalIsExpressiveNavRail = staticCompositionLocalOf { false }
val LocalIsExpressiveCards = staticCompositionLocalOf { false }

@Composable
fun Material3ExpressiveTheme(
    appearance: Appearance,
    isExpressive: Boolean = true,
    expressiveNavRail: Boolean = true,
    expressiveColorPalette: Boolean = true,
    expressiveCardBackgrounds: Boolean = true,
    content: @Composable () -> Unit
) {
    if (!isExpressive) {
        CompositionLocalProvider(
            LocalIsExpressiveTheme provides false,
            LocalIsExpressiveNavRail provides false,
            LocalIsExpressiveCards provides false
        ) {
            content()
        }
        return
    }

    val colorPalette = appearance.colorPalette
    val isDark = colorPalette.background0.luminance() < 0.5f

    val colorScheme = androidx.compose.runtime.remember(
        isDark,
        colorPalette.accent,
        colorPalette.onAccent,
        colorPalette.background0,
        colorPalette.background1,
        colorPalette.background2,
        colorPalette.text,
        colorPalette.textSecondary
    ) {
        if (isDark) {
            darkColorScheme(
                primary = colorPalette.accent,
                onPrimary = colorPalette.onAccent,
                primaryContainer = colorPalette.background2,
                onPrimaryContainer = colorPalette.text,
                secondary = colorPalette.accent,
                onSecondary = colorPalette.onAccent,
                secondaryContainer = colorPalette.background2,
                onSecondaryContainer = colorPalette.text,
                background = colorPalette.background0,
                onBackground = colorPalette.text,
                surface = colorPalette.background1,
                onSurface = colorPalette.text,
                surfaceVariant = colorPalette.background2,
                onSurfaceVariant = colorPalette.textSecondary
            )
        } else {
            lightColorScheme(
                primary = colorPalette.accent,
                onPrimary = colorPalette.onAccent,
                primaryContainer = colorPalette.background2,
                onPrimaryContainer = colorPalette.text,
                secondary = colorPalette.accent,
                onSecondary = colorPalette.onAccent,
                secondaryContainer = colorPalette.background2,
                onSecondaryContainer = colorPalette.text,
                background = colorPalette.background0,
                onBackground = colorPalette.text,
                surface = colorPalette.background1,
                onSurface = colorPalette.text,
                surfaceVariant = colorPalette.background2,
                onSurfaceVariant = colorPalette.textSecondary
            )
        }
    }

    // Material 3 Expressive shapes emphasizing high curvature and rounded pill geometry
    val expressiveShapes = androidx.compose.runtime.remember {
        Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(20.dp),
            large = RoundedCornerShape(28.dp),
            extraLarge = RoundedCornerShape(36.dp)
        )
    }

    val fontFamily = appearance.typography.xs.fontFamily
    val m3Typography = androidx.compose.runtime.remember(fontFamily) {
        val base = androidx.compose.material3.Typography()
        if (fontFamily == null) {
            base
        } else {
            androidx.compose.material3.Typography(
                displayLarge = base.displayLarge.copy(fontFamily = fontFamily),
                displayMedium = base.displayMedium.copy(fontFamily = fontFamily),
                displaySmall = base.displaySmall.copy(fontFamily = fontFamily),
                headlineLarge = base.headlineLarge.copy(fontFamily = fontFamily),
                headlineMedium = base.headlineMedium.copy(fontFamily = fontFamily),
                headlineSmall = base.headlineSmall.copy(fontFamily = fontFamily),
                titleLarge = base.titleLarge.copy(fontFamily = fontFamily),
                titleMedium = base.titleMedium.copy(fontFamily = fontFamily),
                titleSmall = base.titleSmall.copy(fontFamily = fontFamily),
                bodyLarge = base.bodyLarge.copy(fontFamily = fontFamily),
                bodyMedium = base.bodyMedium.copy(fontFamily = fontFamily),
                bodySmall = base.bodySmall.copy(fontFamily = fontFamily),
                labelLarge = base.labelLarge.copy(fontFamily = fontFamily),
                labelMedium = base.labelMedium.copy(fontFamily = fontFamily),
                labelSmall = base.labelSmall.copy(fontFamily = fontFamily)
            )
        }
    }

    CompositionLocalProvider(
        LocalIsExpressiveTheme provides true,
        LocalIsExpressiveNavRail provides expressiveNavRail,
        LocalIsExpressiveCards provides expressiveCardBackgrounds
    ) {
        if (expressiveColorPalette) {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = m3Typography,
                shapes = expressiveShapes,
                content = content
            )
        } else {
            MaterialTheme(
                typography = m3Typography,
                shapes = expressiveShapes,
                content = content
            )
        }
    }
}
