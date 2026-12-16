package ru.potanina.todos

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import ru.potanina.todos.architecture.TodoAction
import ru.potanina.todos.architecture.TodoStore
import ru.potanina.todos.architecture.reduceTodo
import ru.potanina.todos.data.JsonTodoStorage
import ru.potanina.todos.data.StorageTodoService
import timber.log.Timber
import todo.model.Importance
import todo.model.TodoItem
import todo.storage.FileStorage
import java.io.File
import java.time.Clock

internal class TodoGraph(filesDir: File) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val storage = JsonTodoStorage(
        FileStorage(Clock.systemUTC()),
        File(filesDir, "tasks.json"),
        listOf(
            TodoItem(text = "Изучить Android SDK", importance = Importance.HIGH),
            TodoItem(text = "Проверить приложение", importance = Importance.NORMAL)
        )
    )
    private val service = StorageTodoService(storage, Dispatchers.IO) { error ->
        Timber.e(error, "Ошибка операции с задачами")
    }

    val store = TodoStore(service, scope, ::reduceTodo)

    init {
        store.dispatch(TodoAction.Load)
    }
}
