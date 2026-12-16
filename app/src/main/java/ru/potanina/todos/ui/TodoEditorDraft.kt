package ru.potanina.todos.ui

import androidx.compose.runtime.saveable.mapSaver
import todo.model.Importance
import todo.model.TodoItem
import java.time.Instant
import java.util.UUID

// Черновик формы может быть пустым, а сохранённая задача — нет.
internal data class TodoEditorDraft(
    val uid: UUID,
    val isNew: Boolean,
    val text: String,
    val importance: Importance,
    val colorArgb: Int,
    val deadline: Instant?,
    val isDone: Boolean,
    val customColor: Int?,
    val customSelected: Boolean
) {
    fun toItem() = TodoItem(
        uid = uid,
        text = text.trim(),
        importance = importance,
        color = todo.model.Color(colorArgb.toUInt()),
        deadline = deadline,
        isDone = isDone
    )

    companion object {
        fun from(item: TodoItem?): TodoEditorDraft {
            val color = item?.color?.argb?.toInt() ?: 0xFFFFFFFF.toInt()
            val custom = color.takeUnless(::isPresetColor)
            return TodoEditorDraft(
                uid = item?.uid ?: UUID.randomUUID(),
                isNew = item == null,
                text = item?.text.orEmpty(),
                importance = item?.importance ?: Importance.NORMAL,
                colorArgb = color,
                deadline = item?.deadline,
                isDone = item?.isDone ?: false,
                customColor = custom,
                customSelected = custom != null
            )
        }

        // Bundle хранит простые значения, а в состоянии формы остаются строгие типы.
        val Saver = mapSaver(
            save = { draft: TodoEditorDraft ->
                mapOf(
                    "uid" to draft.uid.toString(),
                    "new" to draft.isNew,
                    "text" to draft.text,
                    "importance" to draft.importance.name,
                    "color" to draft.colorArgb,
                    "deadline" to draft.deadline?.toEpochMilli(),
                    "done" to draft.isDone,
                    "custom" to draft.customColor,
                    "customSelected" to draft.customSelected
                )
            },
            restore = {
                TodoEditorDraft(
                    uid = UUID.fromString(it["uid"] as String),
                    isNew = it["new"] as Boolean,
                    text = it["text"] as String,
                    importance = Importance.valueOf(it["importance"] as String),
                    colorArgb = it["color"] as Int,
                    deadline = (it["deadline"] as Long?)?.let(Instant::ofEpochMilli),
                    isDone = it["done"] as Boolean,
                    customColor = it["custom"] as Int?,
                    customSelected = it["customSelected"] as Boolean
                )
            }
        )
    }
}
