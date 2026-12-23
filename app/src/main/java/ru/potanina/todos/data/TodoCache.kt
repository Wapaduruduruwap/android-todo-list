package ru.potanina.todos.data

import kotlinx.coroutines.flow.Flow
import todo.model.TodoItem
import java.util.UUID

internal interface TodoCache {
    fun observeAll(): Flow<List<TodoItem>>
    suspend fun readAll(): List<TodoItem>
    suspend fun replaceAll(items: List<TodoItem>)
    suspend fun get(uid: UUID): TodoItem?
    suspend fun save(item: TodoItem)
    suspend fun delete(uid: UUID)
}
