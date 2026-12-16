package ru.potanina.todos.data

import todo.model.TodoItem
import java.util.UUID

internal interface TodoBackend {
    suspend fun fetch(): List<TodoItem>
    suspend fun save(item: TodoItem)
    suspend fun delete(uid: UUID)
}
