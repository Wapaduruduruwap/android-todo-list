package ru.potanina.todos

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import ru.potanina.todos.data.CachedTodoRepository
import ru.potanina.todos.data.FileTodoCache
import ru.potanina.todos.data.RepositoryTodoService
import ru.potanina.todos.data.RetrofitTodoBackend
import ru.potanina.todos.data.todoApi
import timber.log.Timber
import todo.storage.FileStorage
import java.io.File
import java.time.Clock
import java.util.UUID

internal class TodoGraph(context: Context) {
    private val preferences = context.getSharedPreferences("todo-network", Context.MODE_PRIVATE)
    private val clock = Clock.systemUTC()
    private val cache = FileTodoCache(
        FileStorage(clock), File(context.filesDir, "tasks.json"), Dispatchers.IO, emptyList()
    )
    private val backend = BuildConfig.TODO_API_TOKEN.takeIf { it.isNotBlank() }?.let { token ->
        val deviceId = preferences.getString("device-id", null) ?: UUID.randomUUID().toString().also {
            preferences.edit().putString("device-id", it).apply()
        }
        RetrofitTodoBackend(todoApi("https://hive.mrdekk.ru/todo/", token), deviceId, clock)
    }
    private val repo = CachedTodoRepository(
        cache, backend, CoroutineScope(SupervisorJob() + Dispatchers.IO),
        initialDirty = preferences.getStringSet("dirty-ids", emptySet()).orEmpty()
            .mapNotNull { runCatching { UUID.fromString(it) }.getOrNull() }.toSet(),
        saveDirtyIds = { ids ->
            preferences.edit().putStringSet("dirty-ids", ids.mapTo(mutableSetOf()) { it.toString() }).apply()
        }
    ) { Timber.tag("TodoNetwork").w(it, "Не удалось выполнить сетевую операцию") }
    private val logLocalError: (Exception) -> Unit = { Timber.e(it, "Ошибка файлового кэша задач") }
    private val service = RepositoryTodoService(repo, logLocalError)

    val viewModelFactory = TodoViewModel.Factory(repo, service, logLocalError)
}
