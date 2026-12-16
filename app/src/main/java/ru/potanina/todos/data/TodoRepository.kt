package ru.potanina.todos.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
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
    private val backend: TodoBackend?,
    remoteScope: CoroutineScope,
    initialDirty: Set<UUID> = emptySet(),
    private val saveDirtyIds: (Set<UUID>) -> Unit = {},
    private val logSyncError: (IOException) -> Unit
) : TodoRepository {
    private val local = Mutex()
    private val snapshot = MutableStateFlow<List<TodoItem>?>(null)
    private val notices = Channel<SyncFailure>(Channel.BUFFERED)
    private val writes = Channel<RemoteWrite>(Channel.UNLIMITED)
    private val dirty = initialDirty.associateWithTo(mutableMapOf()) { 0L }
    private var localRevision = 0L
    private var refreshId = 0L

    private data class RemoteWrite(val id: UUID, val item: TodoItem?, val change: Long)

    init {
        if (backend != null) {
            remoteScope.launch {
                for (write in writes) {
                    try {
                        if (write.item != null) backend.save(write.item) else backend.delete(write.id)
                        local.withLock {
                            if (dirty[write.id] == write.change) {
                                dirty.remove(write.id)
                                saveDirtyIds(dirty.keys.toSet())
                            }
                        }
                    } catch (error: IOException) {
                        report(if (write.item == null) SyncFailure.DELETE else SyncFailure.UPLOAD, error)
                    }
                }
            }
        }
    }

    override fun observeTodos(): Flow<List<TodoItem>> = snapshot.filterNotNull()
    override val events = notices.receiveAsFlow()

    override suspend fun loadFromCache(): List<TodoItem> = local.withLock { publish(cache.readAll()) }

    override suspend fun getTodo(uid: UUID): TodoItem? = local.withLock { cache.get(uid) }

    override suspend fun save(item: TodoItem) {
        local.withLock {
            publish(cache.save(item))
            enqueue(item.uid, item)
        }
    }

    override suspend fun setDone(uid: UUID, done: Boolean) {
        local.withLock {
            val old = cache.get(uid) ?: return@withLock
            if (old.isDone != done) {
                val item = old.copy(isDone = done)
                publish(cache.save(item))
                enqueue(uid, item)
            }
        }
    }

    override suspend fun delete(uid: UUID) {
        local.withLock {
            publish(cache.delete(uid))
            enqueue(uid, null)
        }
    }

    override suspend fun refreshFromBackend() {
        val remote = backend ?: return
        val (id, startedAt) = local.withLock { ++refreshId to localRevision }
        val incoming = try {
            remote.fetch()
        } catch (error: IOException) {
            if (local.withLock { id == refreshId }) report(SyncFailure.FETCH, error)
            return
        }
        local.withLock {
            // Поздний GET не перезаписывает правки, сделанные во время его выполнения.
            if (id != refreshId || localRevision != startedAt) return@withLock
            val current = snapshot.value ?: cache.readAll()
            val merged = current.associateByTo(linkedMapOf()) { it.uid }
            incoming.filterNot { it.uid in dirty }.forEach { merged[it.uid] = it }
            val next = merged.values.toList()
            if (next != current) publish(cache.replaceAll(next))
        }
    }

    private fun enqueue(id: UUID, item: TodoItem?) {
        dirty[id] = localRevision
        saveDirtyIds(dirty.keys.toSet())
        if (backend != null) writes.trySend(RemoteWrite(id, item, localRevision))
    }

    private fun publish(items: List<TodoItem>): List<TodoItem> = items.toList().also {
        localRevision++
        snapshot.value = it
    }

    private fun report(operation: SyncFailure, error: IOException) {
        logSyncError(error)
        notices.trySend(operation)
    }
}
