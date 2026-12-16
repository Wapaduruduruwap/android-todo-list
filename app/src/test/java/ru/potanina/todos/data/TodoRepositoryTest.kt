package ru.potanina.todos.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    private fun cache(file: File) = FileTodoCache(FileStorage(Clock.systemUTC()), file, Dispatchers.IO, emptyList())
    private fun task(text: String) = TodoItem(text = text, importance = Importance.NORMAL)

    @Test
    fun fileCacheCanReplaceReadAndDeleteByUid() {
        runBlocking {
            val file = File(temp.root, "tasks.json")
            val cache = cache(file)
            val first = task("Прочитать лекцию")
            val second = task("Сделать домашнюю работу")
            assertEquals(emptyList<TodoItem>(), cache.readAll())
            cache.replaceAll(listOf(first, second))
            assertEquals(first, cache(file).get(first.uid))
            cache.save(first.copy(isDone = true))
            cache.delete(second.uid)
            assertEquals(listOf(first.copy(isDone = true)), cache(file).readAll())
        }
    }

    @Test
    fun publishesCacheBeforeRemoteCompletesAndDeliversFailureOnlyOnce() {
        runBlocking {
            withTimeout(5_000) {
                val started = CompletableDeferred<Unit>()
                val reply = CompletableDeferred<Unit>()
                val backend = object : FakeBackend() {
                    override suspend fun upload(items: List<TodoItem>) {
                        started.complete(Unit)
                        reply.await()
                    }
                }
                val first = task("Дело доступно без сети")
                val file = File(temp.root, "tasks.json")
                val repo = CachedTodoRepository(cache(file), backend) {}
                repo.loadFromCache()
                val write = launch { repo.save(first) }
                started.await()
                assertEquals(listOf(first), repo.observeTodos().first())
                assertEquals(listOf(first), cache(file).readAll())
                assertFalse(write.isCompleted)

                reply.completeExceptionally(IOException("offline"))
                write.join()
                assertEquals(SyncFailure.UPLOAD, repo.events.first())
                // Новая подписка (как у нового экземпляра Activity) не повторяет сообщение.
                assertNull(withTimeoutOrNull(80) { repo.events.first() })
                assertEquals(listOf(first), repo.observeTodos().first())
            }
        }
    }

    @Test
    fun cancellingNetworkWaitIsNotReportedAsAnIoFailure() {
        runBlocking {
            withTimeout(5_000) {
                val started = CompletableDeferred<Unit>()
                val reply = CompletableDeferred<Unit>()
                var finished = false
                val backend = object : FakeBackend() {
                    override suspend fun upload(items: List<TodoItem>) {
                        started.complete(Unit)
                        reply.await()
                    }
                }
                val file = File(temp.root, "tasks.json")
                val repo = CachedTodoRepository(cache(file), backend) {}
                val item = task("Не теряется при отмене")
                val saving = launch { repo.save(item); finished = true }
                started.await()
                saving.cancelAndJoin()
                assertTrue(saving.isCancelled)
                assertFalse(finished)
                assertNull(withTimeoutOrNull(80) { repo.events.first() })
                assertEquals(item, cache(file).get(item.uid))
            }
        }
    }

    @Test
    fun simultaneousWritesKeepAllUidsOnDisk() {
        runBlocking {
            withTimeout(5_000) {
                val file = File(temp.root, "tasks.json")
                val repo = CachedTodoRepository(cache(file), FakeBackend()) {}
                val items = (1..12).map { task("Дело $it") }
                items.map { async(Dispatchers.Default) { repo.save(it) } }.awaitAll()
                assertEquals(items.toSet(), repo.observeTodos().first().toSet())
                assertEquals(items.toSet(), cache(file).readAll().toSet())
            }
        }
    }

    @Test
    fun lateFetchCannotResurrectDeletedTask() {
        runBlocking {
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
                val repo = CachedTodoRepository(cache(File(temp.root, "tasks.json")), backend) {}
                repo.save(item)
                val fetch = launch { repo.refreshFromBackend() }
                started.await()
                repo.delete(item.uid)
                reply.complete(listOf(item))
                fetch.join()
                assertEquals(emptyList<TodoItem>(), repo.observeTodos().first())
            }
        }
    }

    @Test
    fun thirdStubUploadFailsWithoutRollingBackLocalChanges() {
        runBlocking {
            withTimeout(5_000) {
                val trace = mutableListOf<String>()
                val repo = CachedTodoRepository(
                    cache(File(temp.root, "tasks.json")), LoggingTodoBackend(1, 3, trace::add)
                ) {}
                val item = task("Демонстрация")
                repo.refreshFromBackend()
                repo.save(item)
                repo.setDone(item.uid, true)
                val edited = item.copy(text = "Демонстрация: сохранено офлайн", isDone = true)
                repo.save(edited)
                assertEquals(SyncFailure.UPLOAD, repo.events.first())
                assertEquals(listOf(edited), repo.observeTodos().first())
                repo.delete(item.uid)
                assertEquals(emptyList<TodoItem>(), repo.observeTodos().first())
                assertTrue(trace.first().startsWith("fetch("))
                assertEquals(3, trace.count { it.startsWith("upload(") })
                assertTrue(trace.last().startsWith("delete("))
            }
        }
    }

    private open class FakeBackend : TodoBackend {
        override suspend fun fetch(): List<TodoItem> = emptyList()
        override suspend fun upload(items: List<TodoItem>) = Unit
        override suspend fun delete(uid: UUID) = Unit
    }
}
