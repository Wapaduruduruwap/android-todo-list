package ru.potanina.todos.ui

import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ru.potanina.todos.architecture.TodoAction
import ru.potanina.todos.architecture.TodoState
import ru.potanina.todos.architecture.WriteState
import todo.model.Importance
import todo.model.TodoItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

internal fun Importance.label(): String = when (this) {
    Importance.LOW -> "Низкая"
    Importance.NORMAL -> "Обычная"
    Importance.HIGH -> "Высокая"
}

internal fun formatDeadline(instant: Instant?): String =
    instant?.atZone(ZoneId.systemDefault())?.format(
        DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ru-RU"))
    ) ?: "Не установлен"

@Composable
internal fun taskColor(argb: Int, completed: Boolean): Color =
    if (completed) Color(0xFFE9E7EB)
    else lerp(MaterialTheme.colorScheme.surface, Color(argb), 0.25f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TodoListScreen(
    state: TodoState,
    onAction: (TodoAction) -> Unit,
    onAdd: () -> Unit,
    onEdit: (UUID) -> Unit
) {
    val ready = state as? TodoState.Ready
    val pendingDelete = ready?.let { model -> model.items.firstOrNull { it.uid == model.deleteId } }
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { onAction(TodoAction.CancelDelete) },
            title = { Text("Удалить дело?") },
            text = { Text("Выбранное дело будет удалено из списка.") },
            dismissButton = {
                TextButton(onClick = { onAction(TodoAction.CancelDelete) }) { Text("Отмена") }
            },
            confirmButton = {
                TextButton(onClick = { onAction(TodoAction.ConfirmDelete) }) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text("Список дел", style = MaterialTheme.typography.headlineSmall)
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            if (ready != null) {
                ExtendedFloatingActionButton(
                    text = { Text("Новое дело") },
                    icon = { Text("+", style = MaterialTheme.typography.headlineSmall) },
                    onClick = onAdd,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    ) { padding ->
        val content = Modifier.fillMaxSize().padding(padding)
        when (state) {
            is TodoState.Loading -> Box(content, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is TodoState.LoadFailed -> Box(content, contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Не удалось загрузить задачи", color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { onAction(TodoAction.Load) }) { Text("Повторить") }
                }
            }
            is TodoState.Ready -> Box(content, contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 100.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text(
                            "Выполнено: ${state.items.count { it.isDone }} из ${state.items.size}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (state.write is WriteState.Failed) {
                        item { Text("Не удалось сохранить изменения", color = MaterialTheme.colorScheme.error) }
                    }
                    if (state.items.isEmpty()) {
                        item { Text("Пока нет дел. Добавь первое!", style = MaterialTheme.typography.bodyLarge) }
                    }
                    items(state.items, key = { it.uid.toString() }) { item ->
                        SwipeTodoRow(
                            item = item,
                            canModify = state.write !is WriteState.Pending,
                            onEdit = { onEdit(item.uid) },
                            onToggle = { onAction(TodoAction.Toggle(item.uid, it)) },
                            onDelete = { onAction(TodoAction.RequestDelete(item.uid)) }
                        )
                    }
                }
            }
        }
    }
}

private enum class RevealState { CLOSED, OPEN }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeTodoRow(
    item: TodoItem,
    canModify: Boolean,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val actionWidth = 96.dp
    val density = LocalDensity.current
    val revealPx = with(density) { actionWidth.toPx() }
    val velocityPx = with(density) { 125.dp.toPx() }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(20.dp)
    // Две позиции: строка закрыта или сдвинута ровно на ширину действия.
    // Свайп только раскрывает кнопку, сама задача при жесте не удаляется.
    val dragState = remember(item.uid, revealPx, velocityPx) {
        AnchoredDraggableState(
            initialValue = RevealState.CLOSED,
            anchors = DraggableAnchors {
                RevealState.CLOSED at 0f
                RevealState.OPEN at -revealPx
            },
            positionalThreshold = { distance -> distance * 0.45f },
            velocityThreshold = { velocityPx },
            snapAnimationSpec = tween(200),
            decayAnimationSpec = exponentialDecay<Float>()
        )
    }

    Box(Modifier.fillMaxWidth().clip(shape)) {
        Box(Modifier.matchParentSize().background(Color(0xFFB54D5C)), contentAlignment = Alignment.CenterEnd) {
            if (dragState.currentValue == RevealState.OPEN) {
                Box(
                    Modifier.width(actionWidth).fillMaxHeight()
                        .clickable(enabled = canModify, role = Role.Button, onClick = onDelete),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Удалить", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        TodoCard(
            item = item,
            canModify = canModify,
            modifier = Modifier.offset { IntOffset(dragState.requireOffset().roundToInt(), 0) }
                .anchoredDraggable(dragState, Orientation.Horizontal)
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Удалить дело") {
                            if (canModify) onDelete()
                            canModify
                        }
                    )
                },
            onToggle = onToggle,
            onClick = {
                if (dragState.currentValue == RevealState.OPEN) {
                    scope.launch { dragState.animateTo(RevealState.CLOSED) }
                } else {
                    onEdit()
                }
            }
        )
    }
}

@Composable
private fun TodoCard(
    item: TodoItem,
    canModify: Boolean,
    modifier: Modifier = Modifier,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        color = taskColor(item.color.argb.toInt(), item.isDone),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(20.dp)
    ) {
        // Высота определяется содержимым: весь текст виден, даже если строк много.
        Row(
            Modifier.padding(start = 6.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = item.isDone, onCheckedChange = onToggle, enabled = canModify)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    item.text,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
                )
                Text(
                    item.importance.label() + " важность",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.isDone) MaterialTheme.colorScheme.onSurfaceVariant
                        else item.importance.uiColors().foreground
                )
                val details = buildList {
                    item.deadline?.let { add(formatDeadline(it)) }
                    if (item.isDone) add("Выполнено")
                }
                if (details.isNotEmpty()) Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Preview(name = "Список дел, разная высота строк", widthDp = 393, heightDp = 852, showBackground = true)
@Composable
private fun TodoListPreview() {
    ToDosTheme {
        TodoListScreen(
            state = TodoState.Ready(
                requestId = 1,
                items = listOf(
                    TodoItem(text = "Учёба", importance = Importance.LOW),
                    TodoItem(text = "Подготовить домашнее задание по Android: настроить переходы между экранами, сохранить черновик при повороте телефона и сделать удаление дела свайпом.", importance = Importance.HIGH),
                    TodoItem(text = "Настроить приложение", importance = Importance.NORMAL, isDone = true)
                )
            ),
            onAction = {},
            onAdd = {},
            onEdit = {}
        )
    }
}
