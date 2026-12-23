package ru.potanina.todos.data.room

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import todo.model.Color
import todo.model.Importance
import todo.model.TodoItem
import java.time.Instant
import java.util.UUID

@Entity(tableName = "todos")
internal data class TodoEntity(
    @PrimaryKey val uid: String,
    val text: String,
    val importance: Int,
    @ColumnInfo(name = "color_argb") val colorArgb: Int,
    @ColumnInfo(name = "deadline_millis") val deadlineMillis: Long?,
    @ColumnInfo(name = "is_done") val isDone: Boolean
)

internal fun TodoEntity.toTodoItem(): TodoItem = TodoItem(
    uid = UUID.fromString(uid),
    text = text,
    importance = when (importance) {
        0 -> Importance.LOW
        2 -> Importance.HIGH
        else -> Importance.NORMAL
    },
    color = Color(colorArgb.toUInt()),
    deadline = deadlineMillis?.let(Instant::ofEpochMilli),
    isDone = isDone
)

internal fun TodoItem.toEntity(): TodoEntity = TodoEntity(
    uid = uid.toString(),
    text = text,
    importance = when (importance) {
        Importance.LOW -> 0
        Importance.NORMAL -> 1
        Importance.HIGH -> 2
    },
    colorArgb = color.argb.toInt(),
    deadlineMillis = deadline?.toEpochMilli(),
    isDone = isDone
)
