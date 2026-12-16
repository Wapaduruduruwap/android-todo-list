package ru.potanina.todos.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import todo.model.Importance
import todo.model.TodoItem
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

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
fun TodoListScreen(
    items: List<TodoItem>,
    error: String?,
    onAdd: () -> Unit,
    onEdit: (TodoItem) -> Unit
) {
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
            ExtendedFloatingActionButton(
                text = { Text("Новое дело") },
                icon = { Text("+", style = MaterialTheme.typography.headlineSmall) },
                onClick = onAdd,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        "Выполнено: ${items.count { it.isDone }} из ${items.size}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                if (error != null) {
                    item { Text(error, color = MaterialTheme.colorScheme.error) }
                }
                if (items.isEmpty()) {
                    item { Text("Пока нет дел. Добавь первое!", style = MaterialTheme.typography.bodyLarge) }
                }
                items(items, key = { it.uid.toString() }) { item ->
                    TodoCard(item, onClick = { onEdit(item) })
                }
            }
        }
    }
}

@Composable
private fun TodoCard(item: TodoItem, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        color = taskColor(item.color.argb.toInt(), item.isDone),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            Modifier.padding(18.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(12.dp).background(
                    if (item.isDone) Color(0xFF9E9BA4)
                    else if (item.color == todo.model.Color.WHITE) MaterialTheme.colorScheme.primary
                    else Color(item.color.argb.toInt()),
                    CircleShape
                )
            )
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

