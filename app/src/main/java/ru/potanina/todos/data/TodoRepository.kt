package ru.potanina.todos.data

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import todo.model.TodoItem
import java.io.IOException
import java.util.UUID

internal enum class SyncFailure { FETCH, UPLOAD, DELETE }

internal interface TodoRepository {
    fun observeTodos(): Flow<List<TodoItem>>
    val events: Flow<SyncFailure>
    suspend fun loadFromCache(): List<TodoItem>
    suspend fun getTodo(uid: UUID): TodoItem?
    suspend fun save(item: TodoItem)
    suspend fun setDone(uid: UUID, done: Boolean)
    suspend fun delete(uid: UUID)
    suspend fun refreshFromBackend()
}

internal class CachedTodoRepository(
    private val cache: TodoCache,
    private val backend: TodoBackend,
    private val logSyncError: (IOException) -> Unit
) : TodoRepository {
    private val local = Mutex()
    private val snapshot = MutableStateFlow<List<TodoItem>?>(null)
    private val notices = Channel<SyncFailure>(Channel.BUFFERED)
    private var revision = 0L
    private var refreshId = 0L

    override fun observeTodos(): Flow<List<TodoItem>> = snapshot.filterNotNull()
    override val events = notices.receiveAsFlow()

    override suspend fun loadFromCache(): List<TodoItem> = local.withLock { publish(cache.readAll()) }

    override suspend fun getTodo(uid: UUID): TodoItem? = local.withLock { cache.get(uid) }

    override suspend fun save(item: TodoItem) {
        local.withLock { publish(cache.save(item)) }
        network(SyncFailure.UPLOAD) { backend.upload(listOf(item)) }
    }

    override suspend fun setDone(uid: UUID, done: Boolean) {
        val item = local.withLock {
            val old = cache.get(uid) ?: return@withLock null
            if (old.isDone == done) return@withLock null
            old.copy(isDone = done).also { publish(cache.save(it)) }
        } ?: return
        network(SyncFailure.UPLOAD) { backend.upload(listOf(item)) }
    }

    override suspend fun delete(uid: UUID) {
        local.withLock { publish(cache.delete(uid)) }
        network(SyncFailure.DELETE) { backend.delete(uid) }
    }

    override suspend fun refreshFromBackend() {
        val (id, baseRevision) = local.withLock { ++refreshId to revision }
        val incoming = try {
            backend.fetch()
        } catch (error: IOException) {
            val current = local.withLock { id == refreshId }
            if (current) report(SyncFailure.FETCH, error)
            return
        }
        if (incoming.isEmpty()) return

        local.withLock {
            // Поздний ответ не должен вернуть локально удалённое дело.
            if (id != refreshId || revision != baseRevision) return@withLock
            val current = snapshot.value ?: cache.readAll()
            val known = current.mapTo(mutableSetOf()) { it.uid }
            val added = incoming.filter { known.add(it.uid) }
            if (added.isNotEmpty()) publish(cache.replaceAll(current + added))
        }
    }

    private fun publish(items: List<TodoItem>): List<TodoItem> = items.toList().also {
        revision++
        snapshot.value = it
    }

    private suspend fun network(operation: SyncFailure, send: suspend () -> Unit) {
        try {
            send()
        } catch (error: IOException) {
            report(operation, error)
        }
    }

    private suspend fun report(operation: SyncFailure, error: IOException) {
        logSyncError(error)
        // Канал доставляет уведомление одному получателю и не повторяет полученное.
        notices.send(operation)
    }
}
