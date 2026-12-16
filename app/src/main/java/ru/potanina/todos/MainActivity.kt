package ru.potanina.todos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import ru.potanina.todos.ui.ColorPickerScreen
import ru.potanina.todos.ui.ScreenTopBar
import ru.potanina.todos.ui.TodoEditorDraft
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
        if (firstLaunch) storage.save(file)
        StoredTasks(storage.items)
    } catch (e: IOException) {
        Timber.e(e, "Не удалось сохранить задачи")
        StoredTasks(storage.items, "Не удалось сохранить задачи")
    }
}

private fun updateTasks(file: File, change: (FileStorage) -> Unit): StoredTasks {
    val storage = FileStorage()
    if (storage.load(file) is LoadResult.Failure) {
        return StoredTasks(emptyList(), "Не удалось прочитать файл задач")
    }
    return try {
        change(storage)
        storage.save(file)
        StoredTasks(storage.items)
    } catch (e: IOException) {
        Timber.e(e, "Не удалось сохранить изменения")
        StoredTasks(emptyList(), "Не удалось сохранить изменения")
    }
}

private const val LIST = "list"
private const val EDIT = "edit?todoId={todoId}"
private const val COLOR_PICKER = "colorPicker/{initialColor}"
private const val COLOR_RESULT = "chosenColor"

@Composable
private fun ToDosApp(file: File) {
    val loaded = remember(file) { loadTasks(file) }
    var items by remember { mutableStateOf(loaded.items) }
    var error by rememberSaveable { mutableStateOf(loaded.error) }
    val navController = rememberNavController()

    fun applyChange(change: (FileStorage) -> Unit): Boolean {
        val result = updateTasks(file, change)
        error = result.error
        if (result.error == null) {
            items = result.items
            return true
        }
        return false
    }

    fun openEditor(itemId: String?) {
        // Не добавляем второй редактор при повторном быстром нажатии.
        if (navController.currentDestination?.route != LIST) return
        error = null
        val route = itemId?.let { "edit?todoId=$it" } ?: "edit"
        navController.navigate(route) { launchSingleTop = true }
    }

    NavHost(navController = navController, startDestination = LIST) {
        composable(LIST) {
            TodoListScreen(
                items = items,
                error = error,
                onAdd = { openEditor(null) },
                onEdit = { openEditor(it.uid.toString()) },
                onToggle = { item, done -> applyChange { it.add(item.copy(isDone = done)) } },
                onDelete = { item -> applyChange { it.remove(item.uid) } }
            )
        }
        composable(
            route = EDIT,
            arguments = listOf(navArgument("todoId") {
                type = NavType.StringType
                nullable = true
                defaultValue = null
            })
        ) { entry ->
            val id = entry.arguments?.getString("todoId")
            val existing = items.firstOrNull { it.uid.toString() == id }

            if (id != null && existing == null) {
                Scaffold(topBar = {
                    ScreenTopBar(title = "Дело не найдено", onBack = { navController.popBackStack() })
                }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                        Text("Это дело больше не доступно", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                // Черновик принадлежит записи back stack, а не экрану ColorPicker.
                var draft by rememberSaveable(stateSaver = TodoEditorDraft.Saver) {
                    mutableStateOf(TodoEditorDraft.from(existing))
                }
                val chosenColor by entry.savedStateHandle
                    .getStateFlow<Int?>(COLOR_RESULT, null).collectAsState()

                LaunchedEffect(chosenColor) {
                    chosenColor?.let { color ->
                        draft = draft.copy(colorArgb = color, customColor = color, customSelected = true)
                        entry.savedStateHandle[COLOR_RESULT] = null as Int?
                    }
                }

                TodoEditorScreen(
                    draft = draft,
                    onChange = { draft = it },
                    onBack = { navController.popBackStack(); error = null },
                    onSave = {
                        if (draft.text.isNotBlank() && applyChange { it.add(draft.toItem()) }) {
                            navController.popBackStack()
                        }
                    },
                    onOpenColorPicker = { initialColor ->
                        if (navController.currentDestination?.route == EDIT) {
                            navController.navigate("colorPicker/$initialColor") {
                                launchSingleTop = true
                            }
                        }
                    },
                    error = error
                )
            }
        }
        composable(
            route = COLOR_PICKER,
            arguments = listOf(navArgument("initialColor") { type = NavType.IntType }),
            enterTransition = {
                slideInVertically(animationSpec = tween(360), initialOffsetY = { it }) +
                    fadeIn(animationSpec = tween(220))
            },
            exitTransition = {
                slideOutVertically(animationSpec = tween(280), targetOffsetY = { it }) +
                    fadeOut(animationSpec = tween(180))
            },
            popEnterTransition = {
                slideInVertically(animationSpec = tween(360), initialOffsetY = { it })
            },
            popExitTransition = {
                slideOutVertically(animationSpec = tween(300), targetOffsetY = { it }) +
                    fadeOut(animationSpec = tween(180))
            }
        ) { entry ->
            val initialColor = entry.arguments?.getInt("initialColor") ?: 0xFFFFFFFF.toInt()
            ColorPickerScreen(
                initialColor = initialColor,
                onCancel = { navController.popBackStack() },
                onConfirm = { selectedColor ->
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.set(COLOR_RESULT, selectedColor)
                    navController.popBackStack()
                }
            )
        }
    }
}
