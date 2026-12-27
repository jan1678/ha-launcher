package de.halauncher

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Farbnamen wie die CSS-Variablen des Home-Assistant-Frontends. */
data class HaColors(
    val primary: Color,
    val accent: Color,
    val background: Color,
    val card: Color,
    val secondaryBackground: Color,
    val text: Color,
    val secondaryText: Color,
    val divider: Color,
)

private val Light = HaColors(
    primary = Color(0xFF009AC7),
    accent = Color(0xFFFF9800),
    background = Color(0xFFFAFAFA),
    card = Color(0xFFFFFFFF),
    secondaryBackground = Color(0xFFE5E5E5),
    text = Color(0xFF212121),
    secondaryText = Color(0xFF727272),
    divider = Color(0x1F000000),
)

private val Dark = Light.copy(
    background = Color(0xFF111111),
    card = Color(0xFF1C1C1C),
    secondaryBackground = Color(0xFF282828),
    text = Color(0xFFE1E1E1),
    secondaryText = Color(0xFF9B9B9B),
    divider = Color(0x1FE1E1E1),
)

val LocalHaColors = staticCompositionLocalOf { Light }

@Composable
fun HaTheme(dark: Boolean, primary: String?, accent: String?, content: @Composable () -> Unit) {
    fun parse(hex: String?, fallback: Color) =
        hex?.let { Color(0xFF000000 or it.removePrefix("#").toLong(16)) } ?: fallback
    val base0 = if (dark) Dark else Light
    val ha = base0.copy(primary = parse(primary, base0.primary), accent = parse(accent, base0.accent))
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = ha.primary,
        onPrimary = Color.White,
        background = ha.background,
        onBackground = ha.text,
        surface = ha.card,
        onSurface = ha.text,
        onSurfaceVariant = ha.secondaryText,
        surfaceContainer = ha.card,
        surfaceContainerLow = ha.card,
        surfaceContainerHigh = ha.card,
        surfaceContainerHighest = ha.secondaryBackground,
        outlineVariant = ha.divider,
    )
    CompositionLocalProvider(LocalHaColors provides ha) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
