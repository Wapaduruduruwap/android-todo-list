package ru.potanina.todos.data

import kotlinx.coroutines.delay
import todo.model.TodoItem
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

internal interface TodoBackend {
    suspend fun fetch(): List<TodoItem>
    suspend fun upload(items: List<TodoItem>)
    suspend fun delete(uid: UUID)
}

internal class LoggingTodoBackend(
    private val latencyMillis: Long,
    private val failEveryUpload: Int,
    private val log: (String) -> Unit
) : TodoBackend {
    private val uploads = AtomicInteger()

    init {
        require(latencyMillis >= 0 && failEveryUpload > 0)
    }

    override suspend fun fetch(): List<TodoItem> {
        log("fetch() — имитация загрузки")
        delay(latencyMillis)
        return emptyList()
    }

    override suspend fun upload(items: List<TodoItem>) {
        val attempt = uploads.incrementAndGet()
        // Не пишем в лог тексты личных задач: для диагностики достаточно идентификаторов.
        log("upload(uids=${items.map { it.uid }}, attempt=$attempt)")
        delay(latencyMillis)
        if (attempt % failEveryUpload == 0) throw IOException("Имитация ошибки отправки")
    }

    override suspend fun delete(uid: UUID) {
        log("delete(uid=$uid)")
        delay(latencyMillis)
    }
}
