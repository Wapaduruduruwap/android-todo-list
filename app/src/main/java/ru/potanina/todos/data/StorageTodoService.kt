package ru.potanina.todos.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import ru.potanina.todos.architecture.TodoAction
import ru.potanina.todos.architecture.TodoChange
import ru.potanina.todos.architecture.TodoEffect
import ru.potanina.todos.architecture.TodoService
import todo.model.TodoItem
import todo.storage.FileStorage
import todo.storage.LoadResult
import java.io.File
import java.io.IOException

internal interface TodoStorage {
    fun read(): List<TodoItem>
    fun write(change: TodoChange): List<TodoItem>
}

internal class JsonTodoStorage(
    private val storage: FileStorage,
    private val file: File,
    private val seed: List<TodoItem>
) : TodoStorage {
    override fun read(): List<TodoItem> {
        val firstLaunch = !file.exists()
        loadExisting()
        if (firstLaunch) {
            seed.forEach(storage::add)
            storage.save(file)
        }
        return storage.items
    }

    override fun write(change: TodoChange): List<TodoItem> {
        loadExisting()
        when (change) {
            is TodoChange.SetDone -> {
                storage.items.firstOrNull { it.uid == change.id }?.let {
                    storage.add(it.copy(isDone = change.done))
                }
            }
            is TodoChange.Delete -> storage.remove(change.id)
            is TodoChange.Save -> storage.add(change.item)
        }
        storage.save(file)
        return storage.items
    }

    private fun loadExisting() {
        val result = storage.load(file)
        if (result is LoadResult.Failure) throw IOException(result.reason)
    }
}

internal class StorageTodoService(
    private val storage: TodoStorage,
    private val io: CoroutineDispatcher,
    private val logError: (Exception) -> Unit
) : TodoService {
    private val mutex = Mutex()

    override suspend fun execute(effect: TodoEffect): TodoAction = withContext(io) {
        mutex.withLock {
            try {
                when (effect) {
                    is TodoEffect.Read -> TodoAction.Loaded(effect.requestId, storage.read())
                    is TodoEffect.Write -> TodoAction.Written(effect.requestId, storage.write(effect.change))
                }
            } catch (error: IOException) {
                rollback(effect, error)
            } catch (error: SecurityException) {
                rollback(effect, error)
            }
        }
    }

    private fun rollback(effect: TodoEffect, error: Exception): TodoAction {
        logError(error)
        return when (effect) {
            is TodoEffect.Read -> TodoAction.LoadFailed(effect.requestId)
            is TodoEffect.Write -> TodoAction.WriteFailed(effect.requestId)
        }
    }
}
