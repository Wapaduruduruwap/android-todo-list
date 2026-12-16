package ru.potanina.todos.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import todo.model.Importance

private val LavenderColors = lightColorScheme(
    primary = Color(0xFF7052AC),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9DFFF),
    onPrimaryContainer = Color(0xFF392369),
    secondary = Color(0xFF6E6084),
    secondaryContainer = Color(0xFFEDE5F8),
    onSecondaryContainer = Color(0xFF342844),
    background = Color(0xFFF8F5FC),
    onBackground = Color(0xFF242031),
    surface = Color(0xFFFFFCFF),
    onSurface = Color(0xFF242031),
    surfaceVariant = Color(0xFFF1EBF7),
    onSurfaceVariant = Color(0xFF62596E),
    outline = Color(0xFF9C91AA),
    outlineVariant = Color(0xFFDED5E8)
)

@Composable
fun ToDosTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LavenderColors, content = content)
}

internal data class ImportanceColors(
    val background: Color,
    val selectedBackground: Color,
    val foreground: Color,
    val outline: Color
)

internal fun Importance.uiColors(): ImportanceColors = when (this) {
    Importance.LOW -> ImportanceColors(
        Color(0xFFEEF4EF), Color(0xFFCDE6D4), Color(0xFF326442), Color(0xFF75A085)
    )
    Importance.NORMAL -> ImportanceColors(
        Color(0xFFFFF6DE), Color(0xFFFFE1A0), Color(0xFF795619), Color(0xFFC59A49)
    )
    Importance.HIGH -> ImportanceColors(
        Color(0xFFFCEDF0), Color(0xFFF5C5CD), Color(0xFF9A3546), Color(0xFFC57482)
    )
}
