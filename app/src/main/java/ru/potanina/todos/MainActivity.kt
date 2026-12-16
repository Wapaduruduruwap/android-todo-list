package ru.potanina.todos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import ru.potanina.todos.ui.TodoEditorScreen
import ru.potanina.todos.ui.TodoListScreen
import ru.potanina.todos.ui.ToDosTheme
import timber.log.Timber
import todo.model.Importance
import todo.model.TodoItem
import todo.storage.FileStorage
import todo.storage.LoadResult
import java.io.File
import java.io.IOException

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val file = File(filesDir, "tasks.json")
        setContent {
            ToDosTheme {
                ToDosApp(file)
            }
        }
    }
}

private data class StoredTasks(val items: List<TodoItem>, val error: String? = null)

private fun loadTasks(file: File): StoredTasks {
    val storage = FileStorage()
    val firstLaunch = !file.exists()
    if (storage.load(file) is LoadResult.Failure) {
        return StoredTasks(emptyList(), "Не удалось загрузить задачи")
    }
    if (firstLaunch) {
        storage.add(TodoItem(text = "Изучить Android SDK", importance = Importance.HIGH))
        storage.add(TodoItem(text = "Проверить приложение", importance = Importance.NORMAL))
    }
    return try {
        // Сохраняем изначальные задачи только при первом запуске.
        if (firstLaunch) storage.save(file)
        StoredTasks(storage.items)
    } catch (e: IOException) {
        Timber.e(e, "Не удалось сохранить задачи")
        StoredTasks(storage.items, "Не удалось сохранить задачи")
    }
}

private fun saveTask(file: File, item: TodoItem): StoredTasks {
    val storage = FileStorage()
    if (storage.load(file) is LoadResult.Failure) {
        return StoredTasks(emptyList(), "Не удалось прочитать файл задач")
    }
    return try {
        storage.add(item)
        storage.save(file)
        StoredTasks(storage.items)
    } catch (e: IOException) {
        Timber.e(e, "Не удалось сохранить дело")
        StoredTasks(emptyList(), "Не удалось сохранить дело")
    }
}

private const val NEW_TASK = "new"

@Composable
private fun ToDosApp(file: File) {
    val loaded = remember(file) { loadTasks(file) }
    var items by remember { mutableStateOf(loaded.items) }
    var editorId by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf(loaded.error) }

    val openId = editorId
    if (openId != null) {
        val item = items.firstOrNull { it.uid.toString() == openId }
        key(openId) {
            TodoEditorScreen(
                initialItem = item,
                onBack = { editorId = null; error = loaded.error },
                onSave = { edited ->
                    val result = saveTask(file, edited)
                    if (result.error == null) {
                        items = result.items
                        editorId = null
                        error = null
                    } else {
                        error = result.error
                    }
                },
                error = error
            )
        }
    } else {
        TodoListScreen(
            items = items,
            error = error,
            onAdd = { editorId = NEW_TASK; error = null },
            onEdit = { editorId = it.uid.toString(); error = null }
        )
    }
}

