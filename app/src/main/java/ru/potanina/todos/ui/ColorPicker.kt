package ru.potanina.todos.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun ColorPickerScreen(
    initialColor: Int,
    onCancel: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var selectedColor by rememberSaveable(initialColor) { mutableIntStateOf(initialColor) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { ScreenTopBar(title = "Свой цвет", onBack = onCancel) }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 540.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                ColorPicker(initialColor, onColorChange = { selectedColor = it })
                Button(onClick = { onConfirm(selectedColor) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Готово")
                }
            }
        }
    }
}

private fun hsvArgb(hue: Float, saturation: Float, brightness: Float): Int =
    android.graphics.Color.HSVToColor(floatArrayOf(
        hue.coerceIn(0f, 359.999f), saturation.coerceIn(0f, 1f), brightness.coerceIn(0f, 1f)
    ))

/**
 * Универсальный выбор цвета: компонент ничего не знает о TodoItem.
 * Ось X — тон, ось Y — насыщенность, ползунок — яркость (HSV).
 */
@Composable
fun ColorPicker(initialColor: Int, onColorChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val initialHsv = remember(initialColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initialColor, it) }
    }
    var hue by rememberSaveable(initialColor) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by rememberSaveable(initialColor) { mutableFloatStateOf(initialHsv[1]) }
    var brightness by rememberSaveable(initialColor) { mutableFloatStateOf(initialHsv[2]) }
    val onChanged by rememberUpdatedState(onColorChange)
    val argb = hsvArgb(hue, saturation, brightness)
    val chosen = Color(argb)
    val previewShape = RoundedCornerShape(12.dp)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                Modifier.size(64.dp).clip(previewShape).background(chosen)
                    .border(1.dp, MaterialTheme.colorScheme.outline, previewShape)
                    .semantics { contentDescription = "Текущий цвет" }
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Выбранный цвет", style = MaterialTheme.typography.titleMedium)
                Text(
                    "#" + (argb and 0x00FFFFFF).toString(16).padStart(6, '0').uppercase(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Яркость", style = MaterialTheme.typography.titleMedium)
            Text("${(brightness * 100).roundToInt()}%", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = brightness,
            onValueChange = {
                brightness = it
                onChanged(hsvArgb(hue, saturation, brightness))
            },
            modifier = Modifier.semantics { contentDescription = "Яркость" }
        )

        val paletteShape = RoundedCornerShape(14.dp)
        Canvas(
            modifier = Modifier.fillMaxWidth().height(260.dp).clip(paletteShape)
                .border(1.dp, MaterialTheme.colorScheme.outline, paletteShape)
                .semantics { contentDescription = "Палитра цвета: перемещай палец для выбора" }
                .pointerInput(initialColor) {
                    fun select(position: Offset) {
                        if (size.width == 0 || size.height == 0) return
                        hue = (position.x / size.width * 360f).coerceIn(0f, 359.999f)
                        saturation = (position.y / size.height).coerceIn(0f, 1f)
                        onChanged(hsvArgb(hue, saturation, brightness))
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        select(down.position)
                        down.consume()
                        do {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.pressed) {
                                select(change.position)
                                change.consume()
                            }
                        } while (change.pressed)
                    }
                }
        ) {
            // Тон по горизонтали; сверху ненасыщенный цвет, снизу — насыщенный.
            val hues = listOf(0f, 60f, 120f, 180f, 240f, 300f, 359.999f)
                .map { Color(hsvArgb(it, 1f, brightness)) }
            drawRect(Brush.horizontalGradient(hues))
            val neutral = Color(brightness, brightness, brightness)
            drawRect(Brush.verticalGradient(listOf(neutral, neutral.copy(alpha = 0f))))
            val radius = 11.dp.toPx()
            val center = Offset(
                (hue / 360f * size.width).coerceIn(radius, size.width - radius),
                (saturation * size.height).coerceIn(radius, size.height - radius)
            )
            drawCircle(Color.Black, radius + 2.dp.toPx(), center)
            drawCircle(Color.White, radius, center)
            drawCircle(chosen, radius - 2.dp.toPx(), center)
            drawCircle(Color.White, radius - 2.dp.toPx(), center, style = Stroke(width = 1.dp.toPx()))
        }
        Text(
            "Проведи пальцем по палитре для выбора оттенка.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Preview(name = "ColorPicker", widthDp = 393, heightDp = 720, showBackground = true)
@Composable
private fun ColorPickerPreview() {
    ToDosTheme {
        ColorPicker(0xFFD8C6F5.toInt(), onColorChange = {}, modifier = Modifier.padding(20.dp))
    }
}
