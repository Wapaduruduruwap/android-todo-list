package ru.potanina.todos

import kotlinx.coroutines.Dispatchers
import ru.potanina.todos.data.CachedTodoRepository
import ru.potanina.todos.data.FileTodoCache
import ru.potanina.todos.data.LoggingTodoBackend
import ru.potanina.todos.data.RepositoryTodoService
import timber.log.Timber
import todo.model.Importance
import todo.model.TodoItem
import todo.storage.FileStorage
import java.io.File
import java.time.Clock

internal class TodoGraph(filesDir: File) {
    private val cache = FileTodoCache(
        FileStorage(Clock.systemUTC()),
        File(filesDir, "tasks.json"),
        Dispatchers.IO,
        listOf(
            TodoItem(text = "Изучить Android SDK", importance = Importance.HIGH),
            TodoItem(text = "Проверить приложение", importance = Importance.NORMAL)
        )
    )
    private val backend = LoggingTodoBackend(latencyMillis = 650, failEveryUpload = 3) {
        Timber.tag("TodoBackendStub").d(it)
    }
    private val repo = CachedTodoRepository(cache, backend) {
        Timber.tag("TodoBackendStub").w(it, "Не удалось синхронизировать дела")
    }
    private val logLocalError: (Exception) -> Unit = { Timber.e(it, "Ошибка файлового кэша задач") }
    private val service = RepositoryTodoService(repo, logLocalError)

    val viewModelFactory = TodoViewModel.Factory(repo, service, logLocalError)
}
