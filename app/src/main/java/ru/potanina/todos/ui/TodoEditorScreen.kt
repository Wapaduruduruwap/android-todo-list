package ru.potanina.todos.ui

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import todo.model.Importance
import todo.model.TodoItem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private data class Swatch(val name: String, val argb: Int)

private val swatches = listOf(
    Swatch("Белый", 0xFFFFFFFF.toInt()),
    Swatch("Лавандовый", 0xFFD8C6F5.toInt()),
    Swatch("Розовый", 0xFFF5C8DB.toInt()),
    Swatch("Персиковый", 0xFFFAD3B5.toInt()),
    Swatch("Голубой", 0xFFBDD8F5.toInt()),
    Swatch("Шалфейный", 0xFFC7E3C9.toInt())
)

@Composable
fun TodoEditorScreen(
    initialItem: TodoItem?,
    onBack: () -> Unit,
    onSave: (TodoItem) -> Unit,
    error: String? = null
) {
    val uid by rememberSaveable { mutableStateOf(initialItem?.uid?.toString() ?: UUID.randomUUID().toString()) }
    var text by rememberSaveable { mutableStateOf(initialItem?.text ?: "") }
    var importance by rememberSaveable { mutableStateOf(initialItem?.importance?.name ?: Importance.NORMAL.name) }
    var deadlineMillis by rememberSaveable { mutableStateOf(initialItem?.deadline?.toEpochMilli()) }
    var isDone by rememberSaveable { mutableStateOf(initialItem?.isDone ?: false) }
    var color by rememberSaveable { mutableStateOf(initialItem?.color?.argb?.toInt() ?: 0xFFFFFFFF.toInt()) }
    var customColor by rememberSaveable {
        mutableStateOf(initialItem?.color?.argb?.toInt()?.takeIf { value ->
            swatches.none { it.argb == value }
        })
    }
    var customSelected by rememberSaveable { mutableStateOf(customColor != null) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }

    if (!LocalInspectionMode.current) {
        BackHandler { if (pickerOpen) pickerOpen = false else onBack() }
    }
    if (pickerOpen) {
        ColorPickerScreen(
            initialColor = customColor ?: color,
            onCancel = { pickerOpen = false },
            onConfirm = {
                customColor = it
                color = it
                customSelected = true
                pickerOpen = false
            }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ScreenTopBar(
                title = if (initialItem == null) "Новое дело" else "Редактирование",
                onBack = onBack,
                action = {
                    TextButton(
                        enabled = text.isNotBlank(),
                        onClick = {
                            onSave(
                                TodoItem(
                                    uid = UUID.fromString(uid),
                                    text = text.trim(),
                                    importance = Importance.valueOf(importance),
                                    color = todo.model.Color(color.toUInt()),
                                    deadline = deadlineMillis?.let { Instant.ofEpochMilli(it) },
                                    isDone = isDone
                                )
                            )
                        }
                    ) {
                        Text("Сохранить")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding)
                .consumeWindowInsets(padding).imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (error != null) Text(error, color = MaterialTheme.colorScheme.error)

                TaskTextSection(text, onTextChange = { text = it }, color = color, isDone = isDone)

                EditorSection {
                    DeadlineSection(
                        deadline = deadlineMillis?.let { Instant.ofEpochMilli(it) },
                        onChange = { deadlineMillis = it?.toEpochMilli() }
                    )
                    CompletionSection(isDone) { isDone = it }
                }

                EditorSection {
                    ColorSection(
                        chosenColor = color,
                        customColor = customColor,
                        customSelected = customSelected,
                        onColorSelected = { color = it; customSelected = false },
                        onCustomSelected = { color = it; customSelected = true },
                        onCustom = { pickerOpen = true }
                    )
                }

                EditorSection {
                    ImportanceSection(Importance.valueOf(importance)) { importance = it.name }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScreenTopBar(
    title: String,
    onBack: () -> Unit,
    action: @Composable () -> Unit = {}
) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Назад" }) {
                val strokeColor = MaterialTheme.colorScheme.onSurface
                Canvas(Modifier.size(24.dp)) {
                    val w = size.width
                    val h = size.height
                    drawLine(strokeColor, Offset(w * .76f, h * .5f), Offset(w * .22f, h * .5f), 2.dp.toPx(), StrokeCap.Round)
                    drawLine(strokeColor, Offset(w * .22f, h * .5f), Offset(w * .49f, h * .23f), 2.dp.toPx(), StrokeCap.Round)
                    drawLine(strokeColor, Offset(w * .22f, h * .5f), Offset(w * .49f, h * .77f), 2.dp.toPx(), StrokeCap.Round)
                }
            }
        },
        actions = { action() },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
        )
    )
}

@Composable
private fun EditorSection(
    color: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = color,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            content()
        }
    }
}

@Composable
private fun TaskTextSection(
    text: String,
    onTextChange: (String) -> Unit,
    color: Int,
    isDone: Boolean
) {
    EditorSection(color = taskColor(color, isDone)) {
        Text("Текст дела", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Что нужно сделать?") },
            minLines = 3,
            shape = RoundedCornerShape(12.dp)
        )
    }
}

@Composable
private fun DeadlineSection(deadline: Instant?, onChange: (Instant?) -> Unit) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    Text("Дедлайн", style = MaterialTheme.typography.titleMedium)
    Text(formatDeadline(deadline), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = {
            val current = deadline?.atZone(zone)?.toLocalDate() ?: LocalDate.now(zone)
            DatePickerDialog(
                context,
                { _, year, month, day ->
                    // Последняя миллисекунда выбранного дня, чтобы срок не истекал утром.
                    val end = LocalDate.of(year, month + 1, day)
                        .plusDays(1).atStartOfDay(zone).toInstant().minusMillis(1)
                    onChange(end)
                },
                current.year, current.monthValue - 1, current.dayOfMonth
            ).apply {
                datePicker.minDate = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
            }.show()
        }) { Text("Выбрать дату") }
        if (deadline != null) TextButton(onClick = { onChange(null) }) { Text("Убрать") }
    }
}

@Composable
private fun CompletionSection(isDone: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = isDone, onCheckedChange = onChange)
        Column {
            Text("Дело сделано", style = MaterialTheme.typography.bodyLarge)
            if (isDone) Text("Выполнено", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSection(
    chosenColor: Int,
    customColor: Int?,
    customSelected: Boolean,
    onColorSelected: (Int) -> Unit,
    onCustomSelected: (Int) -> Unit,
    onCustom: () -> Unit
) {
    Text("Цвет дела", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        swatches.forEach { swatch ->
            ColorSquare(
                color = swatch.argb,
                label = swatch.name,
                selected = !customSelected && chosenColor == swatch.argb,
                onClick = { onColorSelected(swatch.argb) }
            )
        }
        ColorSquare(
            color = customColor,
            label = "Свой цвет",
            selected = customSelected && customColor != null && customColor == chosenColor,
            onClick = { if (customColor == null) onCustom() else onCustomSelected(customColor) },
            onLongClick = onCustom
        )
    }
    Text("Удерживай палитру, чтобы выбрать свой цвет.", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ColorSquare(
    color: Int?,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(5.dp)
    Box(
        modifier = Modifier.size(44.dp)
            .semantics { contentDescription = label; this.selected = selected }
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.size(34.dp).clip(shape)
                .then(
                    if (color != null) Modifier.background(Color(color))
                    else Modifier.background(
                        Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green,
                            Color.Cyan, Color.Blue, Color.Magenta, Color.Red))
                    )
                )
                .border(
                    width = 0.8.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.Black.copy(alpha = if (selected) 0.55f else 0.35f),
                            Color.Black.copy(alpha = if (selected) 0.23f else 0.13f)
                        )
                    ),
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                val checkColor = if (color != null && Color(color).luminance() < .35f) Color.White else Color.Black
                Text("✓", color = checkColor, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportanceSection(importance: Importance, onChange: (Importance) -> Unit) {
    Text("Важность", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Importance.entries.forEach { option ->
            val palette = option.uiColors()
            val selected = importance == option
            FilterChip(
                selected = selected,
                onClick = { onChange(option) },
                label = { Text(option.label()) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = palette.background,
                    labelColor = palette.foreground,
                    selectedContainerColor = palette.selectedBackground,
                    selectedLabelColor = palette.foreground
                ),
                border = BorderStroke(
                    if (selected) 1.5.dp else 0.7.dp,
                    if (selected) palette.foreground else palette.outline
                ),
                leadingIcon = if (selected) {
                    { Text("✓", color = palette.foreground) }
                } else null
            )
        }
    }
}

@Preview(name = "Телефон", widthDp = 393, heightDp = 852, showBackground = true)
@Preview(name = "Горизонтально", widthDp = 852, heightDp = 393, showBackground = true)
@Preview(name = "Планшет", widthDp = 800, heightDp = 1000, showBackground = true)
@Composable
private fun TodoEditorPreview() {
    ToDosTheme {
        TodoEditorScreen(
            initialItem = TodoItem(text = "Подготовить домашнее задание по Android", importance = Importance.HIGH),
            onBack = {}, onSave = {}
        )
    }
}

@Preview(name = "Пустое дело", widthDp = 360, heightDp = 720, showBackground = true)
@Composable
private fun EmptyEditorPreview() {
    ToDosTheme { TodoEditorScreen(initialItem = null, onBack = {}, onSave = {}) }
}

@Preview(name = "Выполненное дело", widthDp = 393, heightDp = 852, showBackground = true)
@Composable
private fun DoneEditorPreview() {
    ToDosTheme {
        TodoEditorScreen(
            initialItem = TodoItem(text = "Изучить Jetpack Compose", importance = Importance.NORMAL, isDone = true),
            onBack = {}, onSave = {}
        )
    }
}




