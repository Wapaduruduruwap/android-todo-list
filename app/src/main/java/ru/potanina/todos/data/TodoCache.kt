package ru.potanina.todos.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import todo.model.TodoItem
import todo.storage.FileStorage
import todo.storage.LoadResult
import java.io.File
import java.io.IOException
import java.util.UUID

internal interface TodoCache {
    suspend fun readAll(): List<TodoItem>
    suspend fun replaceAll(items: List<TodoItem>): List<TodoItem>
    suspend fun get(uid: UUID): TodoItem?
    suspend fun save(item: TodoItem): List<TodoItem>
    suspend fun delete(uid: UUID): List<TodoItem>
}

internal class FileTodoCache(
    private val storage: FileStorage,
    private val file: File,
    private val io: CoroutineDispatcher,
    private val seed: List<TodoItem>
) : TodoCache {
    private val mutex = Mutex()

    override suspend fun readAll(): List<TodoItem> = access { items }

    override suspend fun replaceAll(items: List<TodoItem>): List<TodoItem> = access {
        this.items.map { it.uid }.forEach(::remove)
        items.forEach(::add)
        save(file)
        this.items
    }

    override suspend fun get(uid: UUID): TodoItem? = access { items.firstOrNull { it.uid == uid } }

    override suspend fun save(item: TodoItem): List<TodoItem> = access {
        add(item)
        save(file)
        items
    }

    override suspend fun delete(uid: UUID): List<TodoItem> = access {
        remove(uid)
        save(file)
        items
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
