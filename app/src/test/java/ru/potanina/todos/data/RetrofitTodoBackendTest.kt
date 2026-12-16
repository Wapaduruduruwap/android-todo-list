package ru.potanina.todos.data

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import todo.model.Importance
import todo.model.TodoItem
import todo.serialization.json
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit

class RetrofitTodoBackendTest {
    @get:Rule val server = MockWebServer()
    private val clock = Clock.fixed(Instant.ofEpochSecond(1_750_000_000), ZoneOffset.UTC)
    private val item = TodoItem(text = "Тестовое дело", importance = Importance.HIGH)
    private fun backend() = RetrofitTodoBackend(todoApi(server.url("/todo/").toString(), "mock-token"), "test-device", clock)

    @Test fun loadsAndSendsCrudWithBearerAndUpdatedRevision() = runBlocking {
        response("""{"revision":7,"objects":[]}""")
        response(one(8, item))
        response(one(9, item.copy(isDone = true)))
        response(one(10, item.copy(isDone = true)))
        val backend = backend()

        assertEquals(emptyList<TodoItem>(), backend.fetch())
        backend.save(item)
        backend.save(item.copy(isDone = true))
        backend.delete(item.uid)

        val get = request("GET", "/todo/objects", null)
        assertNull(get.getHeader("X-Last-Known-Revision"))
        val post = request("POST", "/todo/objects", "7")
        assertTrue(post.getHeader("Content-Type")!!.startsWith("application/json"))
        val body = JSONObject(post.body.readUtf8())
        assertEquals(item.uid.toString(), body.getString("id"))
        assertEquals(item.text, body.getJSONObject("payload").getString("text"))
        assertEquals(1_750_000_000L, body.getLong("created_at"))
        assertEquals("test-device", body.getString("last_updated_by"))
        val put = request("PUT", "/todo/objects/${item.uid}", "8")
        assertTrue(JSONObject(put.body.readUtf8()).getJSONObject("payload").getBoolean("isDone"))
        request("DELETE", "/todo/objects/${item.uid}", "9")
        Unit
    }

    @Test fun refreshesRevisionAndReevaluatesMethodAfterConflict() = runBlocking {
        response("""{"revision":3,"objects":[]}""")
        response("""{"errors":["unsynchronizedData"]}""", 400)
        response("""{"revision":4,"objects":[${wire(item)}]}""")
        response(one(5, item.copy(isDone = true)))

        backend().save(item.copy(isDone = true))
        request("GET", "/todo/objects", null)
        request("POST", "/todo/objects", "3")
        request("GET", "/todo/objects", null)
        request("PUT", "/todo/objects/${item.uid}", "4")
        Unit
    }

    @Test fun parsesRemoteTaskAndIgnoresUnrelatedPayload() = runBlocking {
        response("""{"revision":9,"objects":[${wire(item)},{"id":"other","payload":null}]}""")
        assertEquals(listOf(item), backend().fetch())
    }

    @Test fun translatesUnauthorizedWithoutLoggingTheTokenOrRetrying() = runBlocking {
        response("""{"errors":["Unauthorized"]}""", 401)
        val error = runCatching { backend().fetch() }.exceptionOrNull()
        assertTrue(error is IOException)
        assertEquals("Ошибка API: HTTP 401", error?.message)
        assertEquals(1, server.requestCount)
    }

    private fun wire(task: TodoItem) = """{"id":"${task.uid}","payload":${task.json},"created_at":1,"changed_at":2,"last_updated_by":"test-device"}"""
    private fun one(revision: Long, task: TodoItem) = """{"revision":$revision,"object":${wire(task)}}"""
    private fun response(body: String, status: Int = 200) =
        server.enqueue(MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody(body))
    private fun request(method: String, path: String, revision: String?) =
        checkNotNull(server.takeRequest(3, TimeUnit.SECONDS)).also {
            assertEquals(method, it.method)
            assertEquals(path, it.path)
            assertEquals("Bearer mock-token", it.getHeader("Authorization"))
            assertEquals(revision, it.getHeader("X-Last-Known-Revision"))
        }
}
