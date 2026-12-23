package ru.potanina.todos.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import todo.model.Importance
import todo.model.TodoItem
import todo.storage.FileStorage
import java.io.File
import java.io.IOException
import java.time.Clock
import java.util.UUID

class TodoRepositoryTest {
    @get:Rule val temp = TemporaryFolder()
    private val worker = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After fun stopWorker() = worker.cancel()
    private fun cache(file: File) = FileTodoCache(FileStorage(Clock.systemUTC()), file, Dispatchers.IO, emptyList())
    private fun task(text: String) = TodoItem(text = text, importance = Importance.NORMAL)
    private fun file() = File(temp.root, "tasks.json")

    @Test fun fileCacheCanReplaceReadAndDeleteByUid() = runBlocking {
        val store = cache(file())
        val first = task("Прочитать лекцию")
        val second = task("Сделать домашнюю работу")
        assertEquals(emptyList<TodoItem>(), store.readAll())
        store.replaceAll(listOf(first, second))
        assertEquals(first, cache(file()).get(first.uid))
        store.save(first.copy(isDone = true))
        store.delete(second.uid)
        assertEquals(listOf(first.copy(isDone = true)), cache(file()).readAll())
    }

    @Test fun publishesDiskFirstAndContinuesAfterNetworkFailure() = runBlocking {
        withTimeout(5_000) {
            val started = CompletableDeferred<Unit>()
            val allowFailure = CompletableDeferred<Unit>()
            val secondSent = CompletableDeferred<TodoItem>()
            val first = task("Первое сохранение")
            val revised = first.copy(text = "Второе сохранение")
            val backend = object : FakeBackend() {
                override suspend fun save(item: TodoItem) {
                    if (item == first) {
                        started.complete(Unit)
                        allowFailure.await()
                        throw IOException("offline")
                    }
                    secondSent.complete(item)
                }
            }
            val repo = CachedTodoRepository(cache(file()), backend, worker) {}
            repo.save(first)
            started.await()
            repo.save(revised)
            assertFalse(secondSent.isCompleted)
            assertEquals(listOf(revised), cache(file()).readAll())
            allowFailure.complete(Unit)
            assertEquals(SyncFailure.UPLOAD, repo.events.first())
            assertEquals(revised, secondSent.await())
            assertNull(withTimeoutOrNull(100) { repo.events.first() })
            assertEquals(listOf(revised), repo.observeTodos().first())
        }
    }

    @Test fun simultaneousWritesKeepAllUidsOnDisk() = runBlocking {
        withTimeout(5_000) {
            val repo = CachedTodoRepository(cache(file()), null, worker) {}
            val items = (1..12).map { task("Дело $it") }
            items.map { async(Dispatchers.Default) { repo.save(it) } }.awaitAll()
            assertEquals(items.toSet(), repo.observeTodos().first().toSet())
            assertEquals(items.toSet(), cache(file()).readAll().toSet())
        }
    }

    @Test fun lateFetchCannotResurrectDeletedTask() = runBlocking {
        withTimeout(5_000) {
            val started = CompletableDeferred<Unit>()
            val reply = CompletableDeferred<List<TodoItem>>()
            val item = task("Удалённое дело")
            val backend = object : FakeBackend() {
                override suspend fun fetch(): List<TodoItem> {
                    started.complete(Unit)
                    return reply.await()
                }
            }
            val repo = CachedTodoRepository(cache(file()), backend, worker) {}
            repo.save(item)
            val fetch = launch { repo.refreshFromBackend() }
            started.await()
            repo.delete(item.uid)
            reply.complete(listOf(item))
            fetch.join()
            assertEquals(emptyList<TodoItem>(), repo.observeTodos().first())
        }
    }

    @Test fun remoteLoadRefreshesCleanDataButKeepsOfflineChanges() = runBlocking {
        val clean = task("Копия с сервера")
        val edited = task("Изменено офлайн")
        val deleted = task("Удалено офлайн")
        val newRemote = task("Новое с сервера")
        val backend = object : FakeBackend() {
            override suspend fun fetch() = listOf(
                clean.copy(isDone = true), edited.copy(text = "Старая версия"), deleted, newRemote
            )
        }
        cache(file()).replaceAll(listOf(clean, edited))
        val repo = CachedTodoRepository(cache(file()), backend, worker, setOf(edited.uid, deleted.uid)) {}
        repo.loadFromCache()
        repo.refreshFromBackend()
        assertEquals(listOf(clean.copy(isDone = true), edited, newRemote), cache(file()).readAll())
    }

    @Test fun successfulFullFetchRemovesCleanTaskAfterRestart() = runBlocking {
        val missing = task("Removed on server")
        val pending = task("Offline edit")
        cache(file()).replaceAll(listOf(missing, pending))
        val repository = CachedTodoRepository(
            cache(file()), FakeBackend(), worker, initialDirty = setOf(pending.uid)
        ) {}

        repository.refreshFromBackend()

        assertEquals(listOf(pending), repository.observeTodos().first())
        assertNull(repository.getTodo(missing.uid))
    }

    @Test fun acknowledgementInvalidatesGetThatStartedBeforeIt() = runBlocking {
        withTimeout(5_000) {
            val allowSave = CompletableDeferred<Unit>()
            val fetchStarted = CompletableDeferred<Unit>()
            val response = CompletableDeferred<List<TodoItem>>()
            val acknowledged = CompletableDeferred<Unit>()
            val original = task("A")
            val revised = original.copy(text = "B")
            val backend = object : FakeBackend() {
                override suspend fun save(item: TodoItem) = allowSave.await()
                override suspend fun fetch(): List<TodoItem> {
                    fetchStarted.complete(Unit)
                    return response.await()
                }
            }
            val repository = CachedTodoRepository(
                cache(file()), backend, worker,
                saveDirtyIds = { if (it.isEmpty()) acknowledged.complete(Unit) }
            ) {}
            repository.save(revised)
            val refresh = launch { repository.refreshFromBackend() }
            fetchStarted.await()
            allowSave.complete(Unit)
            acknowledged.await()
            response.complete(listOf(original))
            refresh.join()

            assertEquals(revised, repository.getTodo(revised.uid))
        }
    }

    private open class FakeBackend : TodoBackend {
        override suspend fun fetch(): List<TodoItem> = emptyList()
        override suspend fun save(item: TodoItem) = Unit
        override suspend fun delete(uid: UUID) = Unit
    }
}
