package ru.potanina.todos.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import todo.model.TodoItem
import todo.storage.FileStorage
import todo.storage.LoadResult
import java.io.File
import java.io.IOException
import java.util.UUID

internal class FileTodoCache(
    private val storage: FileStorage,
    private val file: File,
    private val io: CoroutineDispatcher,
    private val seed: List<TodoItem>
) : TodoCache {
    private val mutex = Mutex()
    private val changes = MutableStateFlow<List<TodoItem>?>(null)

    override fun observeAll(): Flow<List<TodoItem>> =
        changes.filterNotNull().onStart { emit(readAll()) }

    override suspend fun readAll(): List<TodoItem> = access { items }

    override suspend fun replaceAll(items: List<TodoItem>) = access {
        this.items.map { it.uid }.forEach(::remove)
        items.forEach(::add)
        save(file)
        changes.value = this.items
    }

    override suspend fun get(uid: UUID): TodoItem? = access { items.firstOrNull { it.uid == uid } }

    override suspend fun save(item: TodoItem) = access {
        add(item)
        save(file)
        changes.value = this.items
    }

    override suspend fun delete(uid: UUID) = access {
        remove(uid)
        save(file)
        changes.value = this.items
    }

    private suspend fun <T> access(block: FileStorage.() -> T): T = withContext(io) {
        mutex.withLock {
            val firstLaunch = !file.exists()
            val loaded = storage.load(file)
            if (loaded is LoadResult.Failure) throw IOException(loaded.reason)
            if (firstLaunch) {
                seed.forEach(storage::add)
                storage.save(file)
            }
            storage.block()
        }
    }
}
