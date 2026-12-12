package app.lingyun.astrbot.remote.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * App 当前是不是深色（跟随系统 / 手动选深色）。WebView 里的插件页、交互卡片都读它，
 * 而不是各自再调一次 `isSystemInDarkTheme()`：手动选深色时系统值可能是浅色。
 */
val LocalDarkTheme = staticCompositionLocalOf { false }

private val LightColors = lightColorScheme(
    primary = Ink,
    onPrimary = Paper,
    background = Paper,
    onBackground = Ink,
    surface = Surface,
    onSurface = Ink,
    onSurfaceVariant = Ink3,
    outline = LineStrong,
    tertiary = Accent,
)

private val DarkColors = darkColorScheme(
    primary = DarkInk,
    onPrimary = DarkPaper,
    background = DarkPaper,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    onSurfaceVariant = DarkInk3,
    outline = DarkLine,
    tertiary = Accent,
)

@Composable
fun AstrBotTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = AstrTypography,
            content = content,
        )
    }
}
