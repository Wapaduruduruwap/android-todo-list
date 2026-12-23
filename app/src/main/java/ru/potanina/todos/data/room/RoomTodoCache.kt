package ru.potanina.todos.data.room

import android.database.sqlite.SQLiteException
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import ru.potanina.todos.data.TodoCache
import todo.model.TodoItem
import java.io.IOException
import java.time.Clock
import java.util.UUID

internal class RoomTodoCache(
    private val database: TodoDatabase,
    private val clock: Clock
) : TodoCache {
    private val dao = database.todoDao()

    override fun observeAll(): Flow<List<TodoItem>> = dao.observeAll()
        .map { rows ->
            val now = clock.millis()
            rows.filter { it.deadlineMillis == null || it.deadlineMillis > now }
                .map(TodoEntity::toTodoItem)
        }
        .catch { error ->
            if (error is SQLiteException) throw IOException("Ошибка чтения базы дел", error)
            throw error
        }

    override suspend fun readAll(): List<TodoItem> = access {
        dao.deleteExpired(clock.millis())
        dao.readAll().map(TodoEntity::toTodoItem)
    }

    override suspend fun replaceAll(items: List<TodoItem>) = access {
        dao.deleteAll()
        dao.saveAll(items.map(TodoItem::toEntity))
        dao.deleteExpired(clock.millis())
    }

    override suspend fun get(uid: UUID): TodoItem? = access {
        dao.deleteExpired(clock.millis())
        dao.find(uid.toString())?.toTodoItem()
    }

    override suspend fun save(item: TodoItem) = access {
        dao.save(item.toEntity())
        dao.deleteExpired(clock.millis())
    }

    override suspend fun delete(uid: UUID) = access {
        dao.delete(uid.toString())
        dao.deleteExpired(clock.millis())
    }

    private suspend fun <T> access(block: suspend () -> T): T = try {
        database.withTransaction(block)
    } catch (error: SQLiteException) {
        throw IOException("Ошибка базы дел", error)
    }
}
